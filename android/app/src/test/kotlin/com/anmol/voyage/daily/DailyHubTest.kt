package com.anmol.voyage.daily

import com.anmol.voyage.account.FakeBackend
import com.anmol.voyage.account.FakeDailyGame
import com.anmol.voyage.account.InMemoryCredentialStore
import com.anmol.voyage.account.MemoryNameCache
import com.anmol.voyage.account.UserAccount
import com.anmol.voyage.data.SharedFiles
import com.anmol.voyage.ui.country.JourneyArt
import java.io.File
import java.nio.file.Files
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.time.ZoneId
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.JsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** A clock the test moves on. */
private class MovingClock(var now: Instant, private val zone: ZoneId = ZoneId.of("Europe/Oslo")) : Clock() {
    override fun getZone(): ZoneId = zone
    override fun withZone(zone: ZoneId): Clock = MovingClock(now, zone)
    override fun instant(): Instant = now
}

/** The Daily tab's logic — the same cases as iOS's `DailyHubTests`. */
@OptIn(ExperimentalCoroutinesApi::class)
class DailyHubTest {
    // 2026-11-28 12:00 UTC
    private val clock = MovingClock(Instant.ofEpochSecond(1_795_867_200))
    private val backend = FakeBackend()
    private val account = UserAccount(InMemoryCredentialStore(), backend, MemoryNameCache())
    private val directory: File = Files.createTempDirectory("daily").toFile()
    private val store = DailyGamesStore(File(directory, "daily_games.json"))

    private val today: String get() = DailyDate.today(clock)

    private fun hub(scope: CoroutineScope, games: List<DailyGame> = DailyGame.entries) = DailyHub(
        account = account,
        source = DailyPuzzles(backend, File(directory, "puzzles.json"), clock),
        outbox = ResultOutbox(account, backend, File(directory, "outbox.json"), clock),
        backend = backend,
        store = store,
        scope = scope,
        games = games.map(::FakeDailyGame),
        clock = clock,
    )

    private fun publish(games: List<DailyGame> = DailyGame.entries, day: String = today) {
        backend.puzzles[day] = games.map { DailyPuzzle(day, it, JsonObject(emptyMap())) }
    }

    private fun test(body: suspend TestScope.() -> Unit) = runTest(testBody = body)

    @Test
    fun `a daily postcard includes every finish once and no private moves`() {
        val day = "2026-12-17"
        val win = DailyOutcome(1, true)
        store.record(win, DailyGame.Trivia, "2026-12-16")
        store.record(win, DailyGame.Trivia, day)
        store.record(win, DailyGame.ShortestRoute, day)
        store.setProgress(DailyGamesStore.Progress(day, listOf("SECRET")), DailyGame.HotOrCold)
        assertNull(DailyPostcard.earned(day, store))
        store.record(DailyOutcome(207, false), DailyGame.HotOrCold, day)
        val results = requireNotNull(DailyPostcard.earned(day, store))
        assertEquals(listOf(DailyGame.ShortestRoute, DailyGame.Trivia, DailyGame.HotOrCold), results.map { it.game })
        assertEquals(listOf(1, 2, 0), results.map { it.streak })
        assertFalse(results.last().outcome.solved)
        store.record(win, DailyGame.HotOrCold, day)
        assertEquals(results, DailyPostcard.earned(day, store))
        assertNull(DailyPostcard.earned("2026-12-18", store))
        val places = JourneyArt.parsePlaces(SharedFiles.open("shared/data/journey/places.json"))
        assertEquals("PA", DailyPostcard.destination(day, places.keys.sorted()))
        assertNull(DailyPostcard.destination(day, emptyList()))
        val card = DailyPostcard(day, "Panama", places.getValue("PA"), results.map {
            DailyPostcard.Row(it.game.name, it.outcome.score.toString(), it.streak.toString())
        })
        assertEquals("17 December 2026", card.date)
        assertFalse(card.text.contains("SECRET"))
        assertFalse(card.text.contains(card.country))
        assertFalse(card.text.contains(card.place))
        assertFalse(card.text.contains("/daily/"))
        assertTrue(card.text.endsWith("https://myvoyage.app/daily"))
    }

    @Test
    fun `stays on the old daily until the first puzzle`() = test {
        val hub = hub(this)
        hub.refresh()
        assertFalse(hub.isLive)

        publish()
        hub.refresh()
        assertTrue(hub.isLive)

        backend.puzzles.clear()
        hub.refresh()
        assertTrue("the cutover never goes back", hub.isLive)
    }

    @Test
    fun `shared games wait for setup and resume today`() = test {
        publish()
        val hub = hub(this)
        hub.request(DailyGame.Trivia)
        hub.openRequestedGame()
        assertNull(hub.presented)
        account.create("Anna")
        store.setProgress(DailyGamesStore.Progress(today, listOf("FR")), DailyGame.Trivia)
        hub.openRequestedGame()
        assertEquals(listOf("FR"), hub.presented?.progress?.guesses)
        DailyGame.entries.forEach { game ->
            hub.request(game)
            hub.openRequestedGame()
            assertEquals(game, hub.presented?.id)
            assertNull(hub.requestedGame)
        }
        store.record(DailyOutcome(2, true), DailyGame.Trivia, today)
        hub.request(DailyGame.Trivia)
        hub.openRequestedGame()
        assertEquals(DailyOutcome(2, true), hub.presented?.outcome)
        hub.request(null)
        assertNull(hub.presented)
        clock.now = clock.now.plusSeconds(86400)
        publish(listOf(DailyGame.Trivia))
        hub.request(DailyGame.HotOrCold)
        hub.openRequestedGame()
        assertNull(hub.presented)
        hub.request(DailyGame.Trivia)
        hub.openRequestedGame()
        assertEquals(today, hub.presented?.day)
        assertEquals(emptyList<String>(), hub.presented?.progress?.guesses)
    }

    @Test
    fun `card states`() = test {
        publish()
        val hub = hub(this, games = listOf(DailyGame.Trivia, DailyGame.HotOrCold))
        store.record(DailyOutcome(2, true), DailyGame.Trivia, today)
        store.setProgress(DailyGamesStore.Progress(today, listOf("FR")), DailyGame.HotOrCold)
        hub.refresh()

        assertEquals(DailyCardState.Done(DailyOutcome(2, true)), hub.cardState(DailyGame.Trivia))
        assertEquals(DailyCardState.InProgress, hub.cardState(DailyGame.HotOrCold))
        assertEquals("no game to play it with yet", DailyCardState.Unavailable, hub.cardState(DailyGame.ShortestRoute))

        store.clear()
        assertEquals(DailyCardState.NotStarted, hub.cardState(DailyGame.Trivia))
        assertEquals(DailyCardState.NotStarted, hub.cardState(DailyGame.HotOrCold))
    }

    @Test
    fun `the hub lists Trivia first`() {
        assertEquals(listOf(DailyGame.Trivia, DailyGame.ShortestRoute, DailyGame.HotOrCold), DailyGame.entries)
    }

    @Test
    fun `card marks`() {
        assertEquals(DailyCardMark.Unmarked, DailyCardState.Unavailable.mark)
        assertEquals(DailyCardMark.Unmarked, DailyCardState.NotStarted.mark)
        assertEquals(DailyCardMark.InProgress, DailyCardState.InProgress.mark)
        assertEquals(DailyCardMark.Solved, DailyCardState.Done(DailyOutcome(3, true)).mark)
        assertEquals(DailyCardMark.Failed, DailyCardState.Done(DailyOutcome(8, false)).mark)
    }

    @Test
    fun `a game without today's puzzle is unavailable`() = test {
        publish(listOf(DailyGame.Trivia))
        val hub = hub(this)
        hub.refresh()

        assertEquals(DailyCardState.NotStarted, hub.cardState(DailyGame.Trivia))
        assertEquals(DailyCardState.Unavailable, hub.cardState(DailyGame.HotOrCold))
    }

    @Test
    fun `badges only when today's puzzles came and one is unplayed`() = test {
        val hub = hub(this)
        account.create("Anna")
        hub.refresh()
        assertFalse("no puzzles fetched, whatever the date", hub.hasUnplayedGame)

        publish(listOf(DailyGame.Trivia))
        hub.refresh()
        assertTrue(hub.hasUnplayedGame)

        store.record(DailyOutcome(1, true), DailyGame.Trivia, today)
        assertFalse(hub.hasUnplayedGame)
    }

    @Test
    fun `opening the tab clears the badge until the next day`() = test {
        account.create("Anna")
        publish()
        val hub = hub(this)
        hub.refresh()
        assertTrue(hub.showsBadge)

        hub.markVisited()
        assertFalse("games are left, but the tab was opened", hub.showsBadge)
        assertEquals("remembered across launches", today, DailyGamesStore(File(directory, "daily_games.json")).visitedDay)

        clock.now += Duration.ofDays(1)
        publish()
        hub.tick()
        assertTrue("new puzzles badge again", hub.showsBadge)
    }

    @Test
    fun `is locked without an account`() = test {
        publish()
        val hub = hub(this)
        hub.refresh()
        assertTrue(hub.isLocked)
        assertFalse("a locked game doesn't nag", hub.hasUnplayedGame)

        account.create("Anna")
        assertFalse(hub.isLocked)
    }

    @Test
    fun `midnight closes yesterday's game without a result`() = test {
        val yesterday = today
        publish()
        val hub = hub(this)
        hub.refresh()
        hub.open(DailyGame.Trivia)
        hub.presented?.save(listOf("FR"))
        assertEquals(DailyCardState.InProgress, hub.cardState(DailyGame.Trivia))

        clock.now += Duration.ofDays(1)
        publish()
        hub.tick()

        assertNotEquals(yesterday, hub.today)
        assertNull("the open game closes", hub.presented)
        assertNull(store.progress[DailyGame.Trivia])
        assertNull("closed without a result", store.outcome(DailyGame.Trivia, yesterday))
        assertEquals(DailyCardState.NotStarted, hub.cardState(DailyGame.Trivia))
        assertEquals(today, hub.puzzles[DailyGame.Trivia]?.date)
    }

    @Test
    fun `a tick before midnight changes nothing`() = test {
        publish()
        val hub = hub(this)
        hub.refresh()
        hub.open(DailyGame.Trivia)
        val day = hub.today

        clock.now += Duration.ofMinutes(1)
        hub.tick()

        assertNotNull(hub.presented)
        assertEquals(day, hub.today)
    }

    @Test
    fun `finishing records, sends and shows the world`() = test {
        account.create("Anna")
        publish()
        val world = DailyWorldStats(10, 7, listOf(2, 3, 2, 0, 0, 3), listOf(1, 2, 3, 4, 5))
        backend.stats["trivia|$today"] = world
        val hub = hub(this)
        hub.refresh()

        hub.open(DailyGame.Trivia)
        val session = hub.presented!!
        session.finish(listOf("DE", "FR"), outcome = DailyOutcome(2, true))
        advanceUntilIdle()

        assertEquals(DailyOutcome(2, true), store.outcome(DailyGame.Trivia, today))
        assertEquals(DailyStreak(1, 1), hub.streak(DailyGame.Trivia))
        assertEquals(listOf(DailyResult(today, DailyGame.Trivia, listOf("DE", "FR"))), backend.submitted)
        assertEquals(DailyGameSession.StatsState.Loaded(world), session.stats)

        hub.close()
        hub.open(DailyGame.Trivia)
        assertEquals("the day's moves stay for sharing", listOf("DE", "FR"), hub.presented?.progress?.guesses)
    }

    @Test
    fun `the result stands alone when the world is out of reach`() = test {
        account.create("Anna")
        publish()
        val hub = hub(this)
        hub.refresh()

        hub.open(DailyGame.Trivia)
        val session = hub.presented!!
        session.finish(listOf("FR"), outcome = DailyOutcome(1, true))
        advanceUntilIdle()

        assertEquals(DailyGameSession.StatsState.Unavailable, session.stats)
    }

    @Test
    fun `only a new win celebrates once`() = test {
        publish()
        val hub = hub(this)
        hub.refresh()
        hub.open(DailyGame.Trivia)
        val session = hub.presented!!
        assertFalse(session.takeCelebration())
        session.finish(listOf("FR"), outcome = DailyOutcome(1, true))
        assertTrue(session.takeCelebration())
        assertFalse(session.takeCelebration())
        hub.close()
        hub.open(DailyGame.Trivia)
        assertFalse(hub.presented!!.takeCelebration())

        hub.close()
        hub.open(DailyGame.HotOrCold)
        val loss = hub.presented!!
        loss.finish(emptyList(), outcome = DailyOutcome(0, false))
        assertFalse(loss.takeCelebration())
    }

    @Test
    fun `reopening a finished game shows its result`() = test {
        publish()
        store.record(DailyOutcome(3, false), DailyGame.Trivia, today)
        val hub = hub(this)
        hub.refresh()

        hub.open(DailyGame.Trivia)
        val session = hub.presented!!
        advanceUntilIdle()
        assertEquals(DailyOutcome(3, false), session.outcome)
        assertEquals("no account, no world stats", DailyGameSession.StatsState.Unavailable, session.stats)
        assertEquals(0, backend.statsRequests)
    }

    @Test
    fun `resumes today's game in progress`() = test {
        publish()
        store.setProgress(DailyGamesStore.Progress(today, listOf("FR", "DE"), hintsUsed = 1), DailyGame.Trivia)
        val hub = hub(this)
        hub.refresh()

        hub.open(DailyGame.Trivia)
        assertEquals(listOf("FR", "DE"), hub.presented?.progress?.guesses)
        assertEquals(1, hub.presented?.progress?.hintsUsed)
    }

    @Test
    fun `merges the server's results once a launch`() = test {
        account.create("Anna")
        backend.recorded = listOf(
            DailyRecordedResult("2026-11-26", DailyGame.Trivia, 1, true),
            DailyRecordedResult("2026-11-27", DailyGame.Trivia, 5, false),
        )
        store.record(DailyOutcome(2, true), DailyGame.Trivia, "2026-11-27")
        val hub = hub(this)
        hub.refresh()
        hub.refresh()

        assertEquals(1, backend.resultFetches)
        assertEquals(DailyOutcome(1, true), store.outcome(DailyGame.Trivia, "2026-11-26"))
        assertEquals("this device's own result stands", DailyOutcome(2, true), store.outcome(DailyGame.Trivia, "2026-11-27"))
    }

    @Test
    fun `the store keeps results and progress across launches`() {
        store.record(DailyOutcome(4, true), DailyGame.HotOrCold, "2026-11-28")
        store.setProgress(DailyGamesStore.Progress("2026-11-28", listOf("NO")), DailyGame.Trivia)
        store.markLive()

        val reloaded = DailyGamesStore(File(directory, "daily_games.json"))
        assertEquals(DailyOutcome(4, true), reloaded.outcome(DailyGame.HotOrCold, "2026-11-28"))
        assertEquals(listOf("NO"), reloaded.progress[DailyGame.Trivia]?.guesses)
        assertTrue(reloaded.isLive)
    }

    @Test
    fun `only solved games count toward the streak`() {
        store.record(DailyOutcome(1, true), DailyGame.Trivia, "2026-11-27")
        store.record(DailyOutcome(5, false), DailyGame.Trivia, "2026-11-28")
        store.record(DailyOutcome(2, true), DailyGame.HotOrCold, "2026-11-28")

        assertEquals(DailyStreak(0, 1), store.streak(DailyGame.Trivia, "2026-11-28"))
        assertEquals(DailyStreak(1, 1), store.streak(DailyGame.HotOrCold, "2026-11-28"))
    }

    @Test
    fun `the toast shows once a day`() {
        assertTrue(store.claimToast("2026-11-28"))
        assertFalse(store.claimToast("2026-11-28"))
        assertTrue(store.claimToast("2026-11-29"))
    }
}
