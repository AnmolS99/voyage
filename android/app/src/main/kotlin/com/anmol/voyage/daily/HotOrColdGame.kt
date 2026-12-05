package com.anmol.voyage.daily

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull

/**
 * Hot or Cold's rules (#205) — iOS's `HotOrColdGame`: find the day's country by
 * tapping countries, each one scored by its border distance to the answer.
 * Pinned by `shared/fixtures/daily/hot_or_cold.json`.
 *
 * [resumed] are the guesses of a game in progress.
 */
class HotOrColdGame(
    val answer: String,
    resumed: List<String> = emptyList(),
    private val distanceKm: (String, String) -> Int?,
) {
    data class Guess(val code: String, val km: Int, val step: Int)

    sealed interface Tap {
        /** The first tap on a country: it is marked, not yet guessed. */
        data object Marked : Tap
        data class Guessed(val guess: Guess) : Tap
        data class Solved(val guess: Guess) : Tap

        /** A country already guessed, or the game is over. */
        data object Ignored : Tap
    }

    var guesses: List<Guess> by mutableStateOf(emptyList())
        private set
    var pendingGuess: String? by mutableStateOf(null)
        private set
    var outcome: DailyOutcome? by mutableStateOf(null)
        private set

    val codes: List<String> get() = guesses.map { it.code }

    /**
     * What the guess list shows: the closest guesses first (the newer of a tie
     * first), at most [LIST_LIMIT], always keeping the newest in view.
     */
    val listed: List<Guess>
        get() {
            val closest = guesses.withIndex().sortedWith(compareBy({ it.value.km }, { -it.index })).map { it.value }
            val shown = closest.take(LIST_LIMIT)
            val newest = guesses.lastOrNull() ?: return shown
            return if (newest in shown) shown else shown.take(LIST_LIMIT - 1) + newest
        }

    init {
        resumed.forEach(::guess)
    }

    fun tap(code: String): Tap {
        if (outcome != null || code in codes) return Tap.Ignored
        if (code != pendingGuess) {
            pendingGuess = code
            return Tap.Marked
        }
        pendingGuess = null
        val guess = guess(code)
        return if (outcome == null) Tap.Guessed(guess) else Tap.Solved(guess)
    }

    /** Ends the game unsolved. Null before the first guess: there's nothing to give up. */
    fun giveUp(): DailyOutcome? {
        if (outcome != null || guesses.isEmpty()) return null
        pendingGuess = null
        return DailyOutcome(guesses.size, solved = false).also { outcome = it }
    }

    private fun guess(code: String): Guess {
        val km = distanceKm(code, answer) ?: Int.MAX_VALUE
        val guess = Guess(code, km, step(km))
        guesses = guesses + guess
        if (code == answer) outcome = DailyOutcome(guesses.size, solved = true)
        return guess
    }

    companion object {
        /** The upper bounds of heat steps 1 to 5. Step 0 is a neighbour (0 km), step 6 the rest. */
        val HEAT_CEILINGS_KM = listOf(500, 1000, 2000, 4000, 8000)
        val SHARE_MARKS = listOf("🔥", "🟥", "🟧", "🟨", "🟩", "🟦", "⬜")
        const val SHARE_ANSWER_MARK = "✅"
        const val SHARE_LIMIT = 20
        const val LIST_LIMIT = 3

        fun step(km: Int): Int {
            if (km <= 0) return 0
            val index = HEAT_CEILINGS_KM.indexOfFirst { km < it }
            return (if (index < 0) HEAT_CEILINGS_KM.size else index) + 1
        }

        fun answer(puzzle: DailyPuzzle): String? = (puzzle.payload["answer"] as? JsonPrimitive)?.contentOrNull

        /** [score], then a mark per guess by its heat: how the search went, not where it ended. */
        fun shareSummary(score: String, answer: String, guesses: List<String>, distanceKm: (String, String) -> Int?): String {
            if (guesses.isEmpty()) return score
            val marks = guesses.map {
                if (it == answer) SHARE_ANSWER_MARK else SHARE_MARKS[step(distanceKm(it, answer) ?: Int.MAX_VALUE)]
            }
            val overflow = if (marks.size > SHARE_LIMIT) " +${marks.size - SHARE_LIMIT}" else ""
            return score + "\n" + marks.take(SHARE_LIMIT).joinToString("") + overflow
        }
    }
}
