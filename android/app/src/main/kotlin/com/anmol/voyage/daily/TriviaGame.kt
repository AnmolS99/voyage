package com.anmol.voyage.daily

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull

/**
 * Trivia's rules (#204) — iOS's `TriviaGame`: answer the day's question with a
 * country or one capital in up to [MAX_GUESSES] guesses. The hint is the player's
 * choice, open after [HINT_AFTER_WRONG_GUESSES] wrong guesses, and doesn't change
 * the score. Pinned by `shared/fixtures/daily/trivia.json`.
 *
 * [resumed] and [resumedHints] restore a game in progress.
 */
class TriviaGame(
    val puzzle: Puzzle,
    resumed: List<String> = emptyList(),
    resumedHints: Int = 0,
) {
    enum class AnswerType { Country, Capital }

    /**
     * [answer] is an ISO code, or a capital's name exactly as in the dataset;
     * [country] the ISO code of the country it is, or is the capital of; [source]
     * where the fact comes from, an https link for the player to read more.
     */
    data class Puzzle(
        val question: String,
        val answerType: AnswerType,
        val answer: String,
        val country: String,
        val hint: String,
        val source: String?,
    ) {
        companion object {
            fun of(puzzle: DailyPuzzle): Puzzle? {
                fun text(key: String) = (puzzle.payload[key] as? JsonPrimitive)?.contentOrNull
                val type = when (text("answer_type")) {
                    "country" -> AnswerType.Country
                    "capital" -> AnswerType.Capital
                    else -> return null
                }
                val answer = text("answer") ?: return null
                val country = if (type == AnswerType.Country) answer else text("country") ?: return null
                val source = text("source")?.takeIf { it.startsWith("https://") }
                return Puzzle(text("question") ?: return null, type, answer, country, text("hint") ?: return null, source)
            }
        }
    }

    enum class Entry {
        Wrong,
        Solved,
        OutOfGuesses,

        /** Refused without costing a guess. */
        AlreadyGuessed,
        GameOver,
    }

    /** ISO codes for a country question, capital names for a capital one. */
    var guesses: List<String> by mutableStateOf(emptyList())
        private set
    var hintsUsed: Int by mutableIntStateOf(0)
        private set
    var outcome: DailyOutcome? by mutableStateOf(null)
        private set

    val wrongGuesses: Int get() = guesses.count { it != puzzle.answer }
    val hintShown: Boolean get() = hintsUsed > 0
    val canUseHint: Boolean get() = outcome == null && !hintShown && wrongGuesses >= HINT_AFTER_WRONG_GUESSES

    init {
        resumed.forEach(::guess)
        hintsUsed = resumedHints
    }

    fun guess(answer: String): Entry {
        if (outcome != null) return Entry.GameOver
        if (answer in guesses) return Entry.AlreadyGuessed
        guesses = guesses + answer
        return when {
            answer == puzzle.answer -> Entry.Solved.also { outcome = DailyOutcome(guesses.size, solved = true) }
            guesses.size == MAX_GUESSES -> Entry.OutOfGuesses.also { outcome = DailyOutcome(guesses.size, solved = false) }
            else -> Entry.Wrong
        }
    }

    fun useHint(): Boolean {
        if (!canUseHint) return false
        hintsUsed = 1
        return true
    }

    val canGiveUp: Boolean get() = outcome == null

    /** Ends the game unsolved. */
    fun giveUp(): DailyOutcome? {
        if (!canGiveUp) return null
        return DailyOutcome(guesses.size, solved = false).also { outcome = it }
    }

    companion object {
        const val MAX_GUESSES = 5
        const val HINT_AFTER_WRONG_GUESSES = 2
        const val RIGHT_MARK = "🟩"
        const val WRONG_MARK = "🟥"
        const val HINT_MARK = "💡"

        /** Whether an unsolved game ended with guesses left. */
        fun gaveUp(outcome: DailyOutcome): Boolean = !outcome.solved && outcome.score < MAX_GUESSES

        /** [score], then a mark per guess, and a bulb when the hint was used. */
        fun shareSummary(score: String, answer: String, guesses: List<String>, hintsUsed: Int): String {
            val marks = guesses.joinToString("") { if (it == answer) RIGHT_MARK else WRONG_MARK }
            val line = listOf(marks, if (hintsUsed > 0) HINT_MARK else "").filter { it.isNotEmpty() }.joinToString(" ")
            return if (line.isEmpty()) score else "$score\n$line"
        }
    }
}
