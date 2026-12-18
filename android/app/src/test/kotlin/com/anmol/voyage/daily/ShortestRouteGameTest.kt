package com.anmol.voyage.daily

import com.anmol.voyage.data.CountryDataCache
import com.anmol.voyage.data.CountryFocus
import com.anmol.voyage.data.CountryGraph
import com.anmol.voyage.data.LatLon
import com.anmol.voyage.data.SharedFiles
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.BeforeClass
import org.junit.Test
import kotlin.math.acos
import kotlin.math.cos
import kotlin.math.sin

/**
 * `shared/fixtures/daily/shortest_route.json`, which iOS's `ShortestRouteGameTests`
 * and the server's pgTAP read too.
 */
class ShortestRouteGameTest {
    @Serializable
    private data class Fixture(
        val spareGuesses: Int,
        val detours: List<Detour>,
        val routes: List<Route>,
        val foundRoutes: List<FoundRoute>,
        val resultLines: List<ResultLineVector>,
        val initials: List<Initials>,
        val share: List<Share>,
        val cases: List<Case>,
    )

    @Serializable
    private data class Puzzle(val start: String, val end: String, val shortest: Int) {
        val game get() = ShortestRouteGame.Puzzle(start, end, shortest)
    }

    @Serializable
    private data class Detour(val name: String, val start: String, val end: String, val guess: String, val detour: Int)

    @Serializable
    private data class Route(val name: String, val start: String, val end: String, val found: List<String>, val route: List<String>, val next: String?)

    @Serializable
    private data class FoundRoute(val name: String, val start: String, val end: String, val guesses: List<String>, val route: List<String>?)

    @Serializable
    private data class Line(val kind: String, val extraGuesses: Int? = null, val hints: Int? = null)

    @Serializable
    private data class ResultLineVector(val name: String, val outcome: DailyOutcome, val hints: Int?, val line: Line)

    @Serializable
    private data class Initials(val name: String, val initials: String)

    @Serializable
    private data class Share(
        val name: String,
        val puzzle: Puzzle,
        val guesses: List<String>,
        @SerialName("hints_used") val hintsUsed: Int,
        val outcome: DailyOutcome,
        val summary: String,
    )

    @Serializable
    private data class Case(
        val name: String,
        val puzzle: Puzzle,
        val guesses: List<String>,
        @SerialName("hints_used") val hintsUsed: Int = 0,
        val app: App? = null,
    )

    @Serializable
    private data class App(val accepted: List<String>, val outcome: DailyOutcome?)

    private fun game(start: String, end: String, guesses: List<String> = emptyList()): ShortestRouteGame {
        val shortest = (graph.borderCrossings(start, end) ?: 1) - 1
        return ShortestRouteGame(ShortestRouteGame.Puzzle(start, end, shortest), graph, guesses)
    }

    @Test
    fun budget() {
        assertEquals(fixture.spareGuesses, ShortestRouteGame.SPARE_GUESSES)
        assertEquals(3 + fixture.spareGuesses, game("PT", "PL").budget)
    }

    @Test
    fun detours() {
        fixture.detours.forEach { assertEquals(it.name, it.detour, game(it.start, it.end).detour(it.guess)) }
    }

    @Test
    fun `routes and the next-country hint`() {
        fixture.routes.forEach {
            val game = game(it.start, it.end, it.found)
            assertEquals(it.name, it.route, game.route)
            assertEquals(it.name, it.next, game.nextCountry)
        }
    }

    @Test
    fun `found routes`() {
        fixture.foundRoutes.forEach {
            val game = game(it.start, it.end, it.guesses)
            assertEquals(it.name, it.route, game.foundRoute)
            assertEquals(it.name, listOf(it.start) + (it.route ?: game.route) + it.end, game.revealRoute)
        }
    }

    @Test
    fun `result lines`() {
        fixture.resultLines.forEach {
            val expected = when (it.line.kind) {
                "perfect" -> ResultLine.Perfect
                "outOfGuesses" -> ResultLine.OutOfGuesses
                "gaveUp" -> ResultLine.GaveUp
                else -> ResultLine.Extra(it.line.extraGuesses ?: -1, it.line.hints)
            }
            assertEquals(it.name, expected, ShortestRouteGame.resultLine(it.outcome, it.hints))
        }
    }

    @Test
    fun initials() {
        fixture.initials.forEach { assertEquals(it.name, it.initials, ShortestRouteGame.initials(it.name)) }
    }

    @Test
    fun cases() {
        fixture.cases.forEach { case ->
            val expected = case.app ?: return@forEach
            val game = ShortestRouteGame(case.puzzle.game, graph)
            ShortestRouteGame.Hint.entries.filter { case.hintsUsed and it.bit != 0 }.forEach {
                assertTrue(case.name, game.use(it))
            }
            case.guesses.forEach(game::guess)
            if (case.hintsUsed and ShortestRouteGame.REVEALED_ANSWER_BIT != 0) {
                assertNotNull(case.name, game.giveUp())
                assertEquals(case.name, case.hintsUsed, game.hintsUsed)
            }
            assertEquals(case.name, expected.accepted, game.guesses)
            assertEquals(case.name, expected.outcome, game.outcome)
        }
    }

    @Test
    fun `share summaries`() {
        fixture.share.forEach {
            val score = when {
                ShortestRouteGame.gaveUp(it.outcome) -> "Gave up"
                !it.outcome.solved -> "Out of guesses"
                it.outcome.score == ShortestRouteGame.PERFECT -> "Perfect"
                else -> "+${ShortestRouteGame.extraGuesses(it.outcome.score)}"
            }
            assertEquals(it.name, it.summary, ShortestRouteGame.shareSummary(score, it.puzzle.game, it.guesses, it.hintsUsed, graph))
        }
    }

    @Test
    fun `rejections say why`() {
        val game = game("PT", "PL")
        val rejected = ShortestRouteGame.Entry::Rejected
        assertEquals(rejected(ShortestRouteGame.Rejection.Unknown), game.guess("ZZ"))
        assertEquals(rejected(ShortestRouteGame.Rejection.StartOrEnd), game.guess("PL"))
        assertEquals(ShortestRouteGame.Entry.Guessed(2), game.guess("IT"))
        assertEquals(rejected(ShortestRouteGame.Rejection.AlreadyGuessed), game.guess("IT"))
        assertEquals(7, game.guessesLeft)
    }

    @Test
    fun `each hint once, and the revealed country stays`() {
        val game = game("FR", "HU")
        assertTrue(game.use(ShortestRouteGame.Hint.NextCountry))
        assertEquals("CH", game.revealed)
        assertEquals("CH", game.hinted)
        assertFalse(game.use(ShortestRouteGame.Hint.NextCountry))
        game.guess("IT")
        assertEquals("CH", game.revealed)
        assertTrue(game.use(ShortestRouteGame.Hint.Initials))
        assertEquals(5, game.hintsUsed)
        assertEquals(2, ShortestRouteGame.hintCount(game.hintsUsed))

        val resumed = ShortestRouteGame(game.puzzle, graph, game.guesses, game.hintsUsed, game.revealed)
        assertEquals("CH", resumed.revealed)
        assertTrue(resumed.hasUsed(ShortestRouteGame.Hint.Initials))
        assertFalse(resumed.hasUsed(ShortestRouteGame.Hint.AllOutlines))

        resumed.guess("CH")
        assertEquals("CH", resumed.revealed)
        assertNull(resumed.hinted)
    }

    @Test
    fun `gives up only while it is played`() {
        val game = game("PT", "PL")
        assertEquals(false, game.giveUp()?.solved)
        assertNull(game.giveUp())
        assertEquals(ShortestRouteGame.Entry.Rejected(ShortestRouteGame.Rejection.GameOver), game.guess("FR"))

        val solved = game("PT", "PL", listOf("ES", "FR", "DE"))
        assertNull(solved.giveUp())
        assertEquals(0, solved.hintsUsed)
    }

    @Test
    fun `puzzle from the payload`() {
        val puzzle = DailyPuzzle(
            "2027-01-01",
            DailyGame.ShortestRoute,
            JsonObject(mapOf("start" to JsonPrimitive("PT"), "end" to JsonPrimitive("PL"), "shortest" to JsonPrimitive(3))),
        )
        assertEquals(ShortestRouteGame.Puzzle("PT", "PL", 3), ShortestRouteGame.Puzzle.of(puzzle))
    }

    @Test
    fun `framing two countries holds both`() {
        val portugal = cache.hitTester.focus("Portugal")!!
        val poland = cache.hitTester.focus("Poland")!!
        val both = CountryFocus.enclosing(portugal, poland)
        listOf(portugal, poland).forEach {
            assertTrue(degreesApart(both.center, it.center) + it.radiusDegrees <= both.radiusDegrees + 1e-6)
        }
        assertEquals(portugal.radiusDegrees, CountryFocus.enclosing(portugal, portugal).radiusDegrees, 1e-9)
    }

    private fun degreesApart(a: LatLon, b: LatLon): Double {
        val la = Math.toRadians(a.lat)
        val lb = Math.toRadians(b.lat)
        val cosine = sin(la) * sin(lb) + cos(la) * cos(lb) * cos(Math.toRadians(a.lon - b.lon))
        return Math.toDegrees(acos(cosine.coerceIn(-1.0, 1.0)))
    }

    companion object {
        private lateinit var cache: CountryDataCache
        private lateinit var graph: CountryGraph
        private lateinit var fixture: Fixture

        @BeforeClass
        @JvmStatic
        fun load() {
            cache = SharedFiles.countryDataCache()
            graph = cache.countryGraph
            fixture = Json { ignoreUnknownKeys = true }
                .decodeFromString(SharedFiles.file("shared/fixtures/daily/shortest_route.json").readText())
        }
    }
}
