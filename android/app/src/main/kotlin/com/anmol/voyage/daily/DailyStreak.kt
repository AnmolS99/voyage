package com.anmol.voyage.daily

/**
 * One game's streak — iOS's `DailyStreak`, pinned by
 * `shared/fixtures/daily/streaks.json`: only solved days count.
 */
data class DailyStreak(val current: Int, val best: Int) {
    companion object {
        val None = DailyStreak(0, 0)

        /**
         * [days] maps each day the game was finished to whether it was solved. The
         * current streak ends today, or yesterday while today is still unplayed, so a
         * puzzle failed today ends it. Days after today are ignored.
         */
        fun of(days: Map<String, Boolean>, today: String): DailyStreak {
            val todayNumber = DailyDate.dayNumber(today) ?: return None
            val numbers = days.filterValues { it }.keys.mapNotNull(DailyDate::dayNumber).filter { it <= todayNumber }.toSet()

            var best = 0
            for (day in numbers) {
                if (day - 1 in numbers) continue
                var length = 1
                while (day + length in numbers) length++
                best = maxOf(best, length)
            }

            var end = if (today in days) todayNumber else todayNumber - 1
            var current = 0
            while (end in numbers) {
                current++
                end--
            }
            return DailyStreak(current, best)
        }
    }
}
