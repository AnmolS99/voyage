package com.anmol.voyage.daily

import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

internal data class DailyPostcard(
    val day: String,
    val country: String,
    val place: String,
    val rows: List<Row>,
) {
    data class Row(val name: String, val score: String, val streak: String)
    data class Result(val game: DailyGame, val outcome: DailyOutcome, val streak: Int)

    val date: String = LocalDate.parse(day).format(DateTimeFormatter.ofPattern("d MMMM yyyy", Locale.UK))

    val text: String get() = buildString {
        appendLine("voyage Daily · $date")
        rows.forEach { appendLine("${it.name} · ${it.score} · ${it.streak}") }
        append("https://myvoyage.app/daily")
    }

    val imageDescription: String get() = "$place, $country\n$text"

    companion object {
        // Same ISO order and calendar stride as web/src/scripts/journey.ts.
        fun destination(day: String, codes: List<String>): String? {
            val number = DailyDate.dayNumber(day) ?: return null
            if (codes.isEmpty()) return null
            val step = if (codes.size % 79 == 0) 1 else 79
            return codes[Math.floorMod(number * step, codes.size.toLong()).toInt()]
        }

        fun earned(day: String, store: DailyGamesStore): List<Result>? =
            listOf(DailyGame.ShortestRoute, DailyGame.Trivia, DailyGame.HotOrCold).map { game ->
                val outcome = store.outcome(game, day) ?: return null
                Result(game, outcome, store.streak(game, day).current)
            }
    }
}
