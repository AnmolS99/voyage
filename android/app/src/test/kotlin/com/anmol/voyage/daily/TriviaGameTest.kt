package com.anmol.voyage.daily

import com.anmol.voyage.data.SharedFiles
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.BeforeClass
import org.junit.Test

/**
 * `shared/fixtures/daily/trivia.json`, which iOS's `TriviaGameTests` and the
 * server's pgTAP read too.
 */
class TriviaGameTest {
    @Serializable
    private data class Fixture(
        val maxGuesses: Int,
        val hintAfterWrongGuesses: Int,
        val shareMarks: Marks,
        val share: List<Share>,
        val cases: List<Case>,
    )

    @Serializable
    private data class Marks(val right: String, val wrong: String, val hint: String)

    @Serializable
    private data class Share(
        val name: String,
        val answer: String,
        val guesses: List<String>,
        @SerialName("hints_used") val hintsUsed: Int,
        val solved: Boolean,
        val summary: String,
    )

    @Serializable
    private data class Case(
        val name: String,
        val puzzle: Map<String, String>,
        val moves: List<String>? = null,
        val app: App? = null,
    )

    @Serializable
    private data class App(
        val guesses: List<String>,
        @SerialName("hints_used") val hintsUsed: Int,
        val outcome: DailyOutcome?,
    )

    private fun parse(payload: Map<String, String>): TriviaGame.Puzzle? =
        TriviaGame.Puzzle.of(DailyPuzzle("2026-12-06", DailyGame.Trivia, JsonObject(payload.mapValues { JsonPrimitive(it.value) })))

    private fun puzzle(payload: Map<String, String>) = requireNotNull(parse(payload))

    @Test
    fun `rules match the fixture`() {
        assertEquals(fixture.maxGuesses, TriviaGame.MAX_GUESSES)
        assertEquals(fixture.hintAfterWrongGuesses, TriviaGame.HINT_AFTER_WRONG_GUESSES)
        assertEquals(fixture.shareMarks.right, TriviaGame.RIGHT_MARK)
        assertEquals(fixture.shareMarks.wrong, TriviaGame.WRONG_MARK)
        assertEquals(fixture.shareMarks.hint, TriviaGame.HINT_MARK)
    }

    @Test
    fun cases() {
        fixture.cases.forEach { case ->
            val moves = case.moves ?: return@forEach
            val expected = case.app ?: return@forEach
            val game = TriviaGame(puzzle(case.puzzle))
            moves.forEach {
                when (it) {
                    "hint" -> game.useHint()
                    "reveal" -> game.giveUp()
                    else -> game.guess(it)
                }
            }
            assertEquals(case.name, expected.guesses, game.guesses)
            assertEquals(case.name, expected.hintsUsed, game.hintsUsed)
            assertEquals(case.name, expected.outcome, game.outcome)
        }
    }

    @Test
    fun `resumes where it was left`() {
        fixture.cases.forEach { case ->
            val expected = case.app ?: return@forEach
            if (expected.outcome?.let(TriviaGame::gaveUp) == true) return@forEach
            val game = TriviaGame(puzzle(case.puzzle), expected.guesses, expected.hintsUsed)
            assertEquals(case.name, expected.guesses, game.guesses)
            assertEquals(case.name, expected.hintsUsed, game.hintsUsed)
            assertEquals(case.name, expected.outcome, game.outcome)
        }
    }

    @Test
    fun `a capital needs its country`() {
        assertNull(parse(mapOf("question" to "?", "answer_type" to "capital", "answer" to "La Paz", "hint" to "…")))
    }

    @Test
    fun `reads more at an https source only`() {
        val payload = fixture.cases.first().puzzle
        assertEquals(payload["source"], puzzle(payload).source)
        assertNull(puzzle(payload + ("source" to "http://example.com")).source)
    }

    @Test
    fun `share summaries`() {
        fixture.share.forEach {
            val score = it.summary.lines().first()
            assertEquals(it.name, score.startsWith("Gave up"), TriviaGame.gaveUp(DailyOutcome(it.guesses.size, it.solved)))
            assertEquals(it.name, it.summary, TriviaGame.shareSummary(score, it.answer, it.guesses, it.hintsUsed))
        }
    }

    companion object {
        private lateinit var fixture: Fixture

        @BeforeClass
        @JvmStatic
        fun load() {
            fixture = Json { ignoreUnknownKeys = true }
                .decodeFromString(SharedFiles.file("shared/fixtures/daily/trivia.json").readText())
        }
    }
}
