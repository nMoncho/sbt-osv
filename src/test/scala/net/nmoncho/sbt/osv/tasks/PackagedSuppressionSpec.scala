/*
 * Copyright 2026 the original author or authors
 *
 * SPDX-License-Identifier: MIT
 */

package net.nmoncho.sbt.osv
package tasks

import java.io.File
import java.io.FileOutputStream
import java.nio.charset.StandardCharsets.UTF_8
import java.time.Clock
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneOffset
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

import scala.collection.mutable.ListBuffer

import net.nmoncho.sbt.osv.settings.SuppressionSettings
import net.nmoncho.sbt.osv.settings.SuppressionSettings.PackagedFilter
import sbt.Logger
import sbt.internal.util.Attributed
import sbt.util.Level

class PackagedSuppressionSpec extends munit.FunSuite {

  implicit val log: Logger = Logger.Null

  // Fixed clock so `@until` expiry checks don't depend on wall time
  private val Now                   = Instant.parse("2026-01-01T00:00:00Z")
  private val NowLocal              = LocalDateTime.ofInstant(Now, ZoneOffset.UTC)
  private implicit val clock: Clock = Clock.fixed(Now, ZoneOffset.UTC)

  /** Captures debug messages so export logging can be asserted. */
  private class RecordingLogger extends sbt.util.Logger {
    val debugs: ListBuffer[String] = ListBuffer.empty[String]

    override def log(level: Level.Value, message: => String): Unit = {
      if (level == Level.Debug) {
        debugs += message
      }
      ()
    }
    override def success(message: => String): Unit = ()
    override def trace(t: => Throwable): Unit      = ()
  }

  private def tempFile(suffix: String): File = {
    val f = File.createTempFile("osv-test", suffix)
    f.deleteOnExit()
    f
  }

  /** Builds a JAR (zip) containing a single entry, e.g. a packaged `.osvignore`. */
  private def jarWith(entryName: String, content: String): File = {
    val jar = tempFile(".jar")
    val zos = new ZipOutputStream(new FileOutputStream(jar))
    try {
      zos.putNextEntry(new ZipEntry(entryName))
      zos.write(content.getBytes(UTF_8))
      zos.closeEntry()
    } finally zos.close()
    jar
  }

  private val missingFile = new File("target/does-not-exist.osvignore")

  test("writeExportSuppressions writes rules that parse back, stamping a blank source") {
    val out      = tempFile(".osvignore")
    val settings = SuppressionSettings(
      file            = missingFile,
      suppressions    = Set(SuppressionRule("CVE-2021-1234", "not applicable", "")),
      packagedEnabled = true,
      packagedFilter  = PackagedFilter.WhitelistAll
    )

    assert(GenerateSuppressions.writeExportSuppressions(out, settings, "my-lib"))

    val parsed = SuppressionParser.parse(out)
    assertEquals(parsed.map(_.name), Set("CVE-2021-1234"))
    assert(parsed.exists(_.source == "my-lib"), s"blank source should be stamped: $parsed")
  }

  test("collectImportedPackagedSuppressions reads rules from a dependency JAR") {
    val jar      = jarWith(".osvignore", "# packaged\nCVE-2020-9999\n")
    val settings = SuppressionSettings(
      file            = missingFile,
      suppressions    = Set.empty,
      packagedEnabled = true,
      packagedFilter  = PackagedFilter.WhitelistAll
    )

    val rules = GenerateSuppressions.collectImportedPackagedSuppressions(
      settings,
      Set(Attributed.blank(jar))
    )

    assertEquals(rules.map(_.name).toSet, Set("CVE-2020-9999"))
  }

  test("collectImportedPackagedSuppressions returns nothing when packaging is disabled") {
    val jar      = jarWith(".osvignore", "CVE-2020-9999\n")
    val settings = SuppressionSettings(
      file            = missingFile,
      suppressions    = Set.empty,
      packagedEnabled = false,
      packagedFilter  = PackagedFilter.WhitelistAll
    )

    val rules =
      GenerateSuppressions.collectImportedPackagedSuppressions(settings, Set(Attributed.blank(jar)))

    assert(rules.isEmpty)
  }

  test("round-trip: export rules, package them into a JAR, then read them back") {
    val exported       = tempFile(".osvignore")
    val exportSettings = SuppressionSettings(
      file            = missingFile,
      suppressions    = Set(SuppressionRule("GHSA-aaaa-bbbb-cccc", "reviewed", "")),
      packagedEnabled = true,
      packagedFilter  = PackagedFilter.WhitelistAll
    )
    assert(GenerateSuppressions.writeExportSuppressions(exported, exportSettings, "producer-lib"))

    val jar            = jarWith(".osvignore", sbt.IO.read(exported))
    val importSettings = SuppressionSettings(
      file            = missingFile,
      suppressions    = Set.empty,
      packagedEnabled = true,
      packagedFilter  = PackagedFilter.WhitelistAll
    )

    val rules =
      GenerateSuppressions.collectImportedPackagedSuppressions(
        importSettings,
        Set(Attributed.blank(jar))
      )

    assertEquals(rules.map(_.name).toSet, Set("GHSA-aaaa-bbbb-cccc"))
    assert(
      rules.exists(_.source == "producer-lib"),
      s"source should survive the round-trip: $rules"
    )
  }

  test("writeExportSuppressions keeps an expired rule and logs it at debug") {
    implicit val log: RecordingLogger = new RecordingLogger
    val out                           = tempFile(".osvignore")
    val expired                       = NowLocal.minusDays(1)
    val settings                      = SuppressionSettings(
      file            = missingFile,
      suppressions    = Set(SuppressionRule("CVE-2021-1234", "old", "", Some(expired))),
      packagedEnabled = true,
      packagedFilter  = PackagedFilter.WhitelistAll
    )

    assert(GenerateSuppressions.writeExportSuppressions(out, settings, "my-lib"))

    assertEquals(SuppressionParser.parse(out).map(_.name), Set("CVE-2021-1234"))
    assert(
      log.debugs.exists(m => m.contains("CVE-2021-1234") && m.contains("expired")),
      s"expired export should be logged at debug: ${log.debugs}"
    )
  }

  test("round-trip: exported rule keeps its until through write and re-import") {
    val exported       = tempFile(".osvignore")
    val until          = NowLocal.plusDays(30).withNano(0)
    val exportSettings = SuppressionSettings(
      file            = missingFile,
      suppressions    = Set(SuppressionRule("GHSA-aaaa-bbbb-cccc", "reviewed", "", Some(until))),
      packagedEnabled = true,
      packagedFilter  = PackagedFilter.WhitelistAll
    )
    assert(GenerateSuppressions.writeExportSuppressions(exported, exportSettings, "producer-lib"))

    val jar            = jarWith(".osvignore", sbt.IO.read(exported))
    val importSettings = exportSettings.copy(suppressions = Set.empty)

    val rules =
      GenerateSuppressions.collectImportedPackagedSuppressions(
        importSettings,
        Set(Attributed.blank(jar))
      )

    assertEquals(rules.map(_.until), Seq(Some(until)))
  }
}
