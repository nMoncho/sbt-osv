/*
 * Copyright 2026 the original author or authors
 *
 * SPDX-License-Identifier: MIT
 */

package net.nmoncho.sbt.osv

import java.time.Clock
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneOffset

import munit.FunSuite

class SuppressionRuleSpec extends FunSuite {

  private val Now = LocalDateTime.of(2026, 12, 10, 15, 30)

  private implicit val clock: Clock = Clock.fixed(Now.toInstant(ZoneOffset.UTC), ZoneOffset.UTC)

  private def rule(until: Option[LocalDateTime]) = SuppressionRule("CVE-1234-5678", "", "", until)

  test("isActive – no until is active") {
    assert(rule(None).isActive)
  }

  test("isActive – future until is active") {
    assert(rule(Some(Now.plusDays(1))).isActive)
  }

  test("isActive – past until is inactive") {
    assert(!rule(Some(Now.minusDays(1))).isActive)
  }

  test("isActive – until exactly now is active (inclusive)") {
    assert(rule(Some(Now)).isActive)
  }

  test("isActive – date-only until today is active until end of day") {
    assert(rule(Some(Now.toLocalDate.atTime(LocalTime.MAX))).isActive)
  }

}
