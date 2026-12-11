import java.time.LocalDate
import java.time.LocalTime

import net.nmoncho.sbt.osv.SuppressionRule
import net.nmoncho.sbt.osv.settings.SuppressionSettings

// Suppression scenarios, referenced from `test` through `set`.
// Fixed far-past / far-future dates so the scenarios never rot.
object Suppressions {

  private val Id = "GHSA-p66x-2cv9-qq3v"

  private val past   = LocalDate.of(2000, 1, 1).atTime(LocalTime.MAX)
  private val future = LocalDate.of(2999, 1, 1).atTime(LocalTime.MAX)

  val active: SuppressionSettings =
    SuppressionSettings(suppressions = Set(SuppressionRule(Id, "still valid", "build", Some(future))))

  val expired: SuppressionSettings =
    SuppressionSettings(suppressions = Set(SuppressionRule(Id, "past its until", "build", Some(past))))
}
