version := "0.1"
lazy val root = project.in(file("."))
scalaVersion := "2.13.16"

// Affected by GHSA-p66x-2cv9-qq3v, among others
libraryDependencies += "commons-beanutils" % "commons-beanutils" % "1.9.1"

// JSON report at a fixed path: it lists only unsuppressed findings
osvReportFormats := Seq(net.nmoncho.sbt.osv.settings.ReportGenerator.JSON)
osvOutputDirectory := baseDirectory.value / "osv-out"

lazy val reportHas   = inputKey[Unit]("Fails unless the OSV report lists the id")
lazy val reportLacks = inputKey[Unit]("Fails if the OSV report lists the id")

def report(dir: File): String = IO.read(dir / "osv-report.json")

reportHas := {
  val id = Def.spaceDelimited("<id>").parsed.head

  if (!report(osvOutputDirectory.value).contains(id)) {
    sys.error(s"[$id] missing from OSV report")
  }
}

reportLacks := {
  val id = Def.spaceDelimited("<id>").parsed.head

  if (report(osvOutputDirectory.value).contains(id)) {
    sys.error(s"[$id] unexpectedly in OSV report")
  }
}
