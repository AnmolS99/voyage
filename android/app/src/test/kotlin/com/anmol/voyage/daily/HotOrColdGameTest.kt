package com.anmol.voyage.daily

import com.anmol.voyage.data.CountryDataCache
import com.anmol.voyage.data.SharedFiles
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.BeforeClass
import org.junit.Test

/**
 * `shared/fixtures/daily/hot_or_cold.json`, which iOS's `HotOrColdGameTests` and
 * the server's pgTAP read too.
 */
class HotOrColdGameTest {
    @Serializable
    private data class Fixture(
        val heatCeilingsKm: List<Int>,
        val steps: List<Step>,
        val heat: List<Heat>,
        val share: List<Share>,
        val listLimit: Int,
        val listed: List<Listed>,
        val cases: List<Case>,
    )

    @Serializable
    private data class Listed(val name: String, val answer: String, val guesses: List<String>, val listed: List<String>)

    @Serializable
    private data class Step(val km: Int, val step: Int)

    @Serializable
    private data class Heat(val name: String, val guess: String, val answer: String, val km: Int, val step: Int)

    @Serializable
    private data class Share(val name: String, val answer: String, val guesses: List<String>, val solved: Boolean, val summary: String)

    @Serializable
    private data class Case(
        val name: String,
        val puzzle: Map<String, String>,
        val taps: List<String>? = null,
        val giveUp: Boolean = false,
        val app: App? = null,
    )

    @Serializable
    private data class App(val guesses: List<String>, val outcome: DailyOutcome?)

    private val distanceKm: (String, String) -> Int? = cache::borderDistanceKm

    @Test
    fun `heat steps`() {
        assertEquals(fixture.heatCeilingsKm, HotOrColdGame.HEAT_CEILINGS_KM)
        fixture.steps.forEach { assertEquals("${it.km} km", it.step, HotOrColdGame.step(it.km)) }
    }

    @Test
    fun `heat through the country graph`() {
        fixture.heat.forEach {
            val game = HotOrColdGame(it.answer, distanceKm = distanceKm)
            game.tap(it.guess)
            assertEquals(it.name, HotOrColdGame.Tap.Guessed(HotOrColdGame.Guess(it.guess, it.km, it.step)), game.tap(it.guess))
        }
    }

    @Test
    fun cases() {
        fixture.cases.forEach { case ->
            val taps = case.taps ?: return@forEach
            val expected = case.app ?: return@forEach
            val game = HotOrColdGame(case.puzzle.getValue("answer"), distanceKm = distanceKm)
            taps.forEach(game::tap)
            if (case.giveUp) game.giveUp()
            assertEquals(case.name, expected.guesses, game.codes)
            assertEquals(case.name, expected.outcome, game.outcome)
        }
    }

    @Test
    fun `share summaries`() {
        fixture.share.forEach {
            val score = it.summary.lines().first()
            assertEquals(it.name, it.summary, HotOrColdGame.shareSummary(score, it.answer, it.guesses, distanceKm))
        }
    }

    @Test
    fun `lists the closest and the newest`() {
        assertEquals(fixture.listLimit, HotOrColdGame.LIST_LIMIT)
        fixture.listed.forEach {
            val game = HotOrColdGame(it.answer, it.guesses, distanceKm)
            assertEquals(it.name, it.listed, game.listed.map { guess -> guess.code })
        }
    }

    @Test
    fun `resumes from saved guesses`() {
        val game = HotOrColdGame("PE", listOf("FR", "BR"), distanceKm)
        assertEquals(listOf(6, 0), game.guesses.map { it.step })
        assertNull(game.outcome)
        assertEquals("already guessed", HotOrColdGame.Tap.Ignored, game.tap("BR"))
        assertEquals(HotOrColdGame.Tap.Marked, game.tap("PE"))
        assertEquals(HotOrColdGame.Tap.Solved(HotOrColdGame.Guess("PE", 0, 0)), game.tap("PE"))
        assertEquals(DailyOutcome(3, solved = true), game.outcome)
    }

    @Test
    fun `every answer is on the globe`() {
        cache.countries.filter { it.isoCode != "AQ" }.forEach {
            assertNotNull(it.name, cache.countryWithIsoCode(it.isoCode!!))
            assertNotNull(it.name, cache.hitTester.center(it.name))
        }
    }

    companion object {
        private lateinit var cache: CountryDataCache
        private lateinit var fixture: Fixture

        @BeforeClass
        @JvmStatic
        fun load() {
            cache = SharedFiles.countryDataCache()
            fixture = Json { ignoreUnknownKeys = true }
                .decodeFromString(SharedFiles.file("shared/fixtures/daily/hot_or_cold.json").readText())
        }
    }
}
