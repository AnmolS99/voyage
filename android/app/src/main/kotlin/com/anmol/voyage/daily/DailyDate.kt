package com.anmol.voyage.daily

import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import java.time.temporal.ChronoUnit
import kotlin.math.abs

/**
 * The one way the app writes a puzzle day — iOS's `DailyDate`: ISO `yyyy-MM-dd`
 * from [LocalDate], which ignores the device's calendar and locale.
 */
object DailyDate {

    /** Today on the device's clock and time zone. */
    fun today(clock: Clock = Clock.systemDefaultZone()): String = LocalDate.now(clock).toString()

    /** Whether the server still takes a result for this day: within a day of UTC today. */
    fun isWithinServerWindow(day: String, now: Instant = Instant.now()): Boolean {
        val date = runCatching { LocalDate.parse(day) }.getOrNull() ?: return false
        val utcToday = now.atZone(ZoneOffset.UTC).toLocalDate()
        return abs(ChronoUnit.DAYS.between(utcToday, date)) <= 1
    }
}
