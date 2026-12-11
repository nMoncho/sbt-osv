/*
 * Copyright 2026 the original author or authors
 *
 * SPDX-License-Identifier: MIT
 */

package net.nmoncho.sbt.osv

import java.time.Clock
import java.time.LocalDateTime
import java.time.LocalTime

/** Suppression rule
  *
  * @param name id, or alias, of vulnerability to suppress
  * @param comments any comments associated with this suppression
  * @param source where is the suppression coming from
  * @param until last moment (inclusive) the suppression is valid.
  *              A date-only `@until` (e.g. `2026-12-10`) lasts through the end of that day.
  */
case class SuppressionRule(
    name: String,
    comments: String,
    source: String,
    until: Option[LocalDateTime] = None
) {

  /** Whether this rule still applies, i.e. `until` is absent or not yet passed. */
  def isActive(implicit clock: Clock): Boolean = {
    val now = LocalDateTime.ofInstant(clock.instant(), clock.getZone)

    until.forall(u => !now.isAfter(u))
  }

  /** `until` as written by users, so a date-only rule reads as such.
    *
    * e.g. `2026-12-10T23:59:59.999999999` → `2026-12-10`
    */
  private[osv] def untilLabel: Option[String] =
    until.map { u =>
      if (u.toLocalTime == LocalTime.MAX) {
        u.toLocalDate.toString
      } else {
        u.toString
      }
    }

}
