package com.anmol.voyage.daily

import kotlin.math.ceil

/** "New puzzles in 5h 12m" — iOS's `DailyStrings.countdown`, rounding up to the minute. */
object DailyCountdown {
    fun text(secondsLeft: Double, hoursAndMinutes: (Int, Int) -> String, minutesOnly: (Int) -> String): String {
        val minutes = ceil(secondsLeft / 60).toInt()
        return if (minutes >= 60) hoursAndMinutes(minutes / 60, minutes % 60) else minutesOnly(minutes)
    }
}
