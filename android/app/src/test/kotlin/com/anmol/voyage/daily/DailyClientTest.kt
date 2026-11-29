package com.anmol.voyage.daily

import com.anmol.voyage.account.BackendError
import com.anmol.voyage.account.FakeBackend
import com.anmol.voyage.account.InMemoryCredentialStore
import com.anmol.voyage.account.MemoryNameCache
import com.anmol.voyage.account.UserAccount
import java.io.File
import java.nio.file.Files
import java.time.Clock
import java.time.Instant
import java.time.ZoneId
import java.time.ZoneOffset
import java.util.Locale
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

// 2026-11-28 12:00 UTC
private val NOON: Instant = Instant.ofEpochSecond(1_795_867_200)

/** The same cases as iOS's `DailyDateTests`. */
class DailyDateTest {
    private val defaultLocale = Locale.getDefault()

    @After
    fun restoreLocale() = Locale.setDefault(defaultLocale)

    @Test
    fun `writes Gregorian days whatever the device locale`() {
        Locale.setDefault(Locale.forLanguageTag("th-TH-u-ca-buddhist-nu-thai"))
        assertEquals("2026-11-28", DailyDate.today(Clock.fixed(NOON, ZoneOffset.UTC)))
    }

    @Test
    fun `uses the device's local day`() {
        assertEquals("2026-11-29", DailyDate.today(Clock.fixed(NOON, ZoneId.of("Pacific/Kiritimati"))))
        assertEquals("2026-11-28", DailyDate.today(Clock.fixed(NOON, ZoneId.of("Pacific/Pago_Pago"))))
    }

    @Test
    fun `the server window is a day either side of UTC today`() {
        listOf("2026-11-27", "2026-11-28", "2026-11-29").forEach {
            assertTrue(it, DailyDate.isWithinServerWindow(it, NOON))
        }
        listOf("2026-11-26", "2026-11-30", "not a day").forEach {
            assertFalse(it, DailyDate.isWithinServerWindow(it, NOON))
        }
    }
}

/** The same cases as iOS's `ResultOutboxTests`. */
class ResultOutboxTest {
    private val backend = FakeBackend()
    private val store = InMemoryCredentialStore()
    private val account = UserAccount(store, backend, MemoryNameCache())
    private val file = File(Files.createTempDirectory("outbox").toFile(), "outbox.json")

    private fun outbox() = ResultOutbox(account, backend, file, Clock.fixed(NOON, ZoneOffset.UTC))

    private fun result(day: String = "2026-11-28", game: DailyGame = DailyGame.Trivia) =
        DailyResult(day = day, game = game, guesses = listOf("FR"))

    @Test
    fun `sends nothing without an account`() = runTest {
        val outbox = outbox()
        outbox.enqueue(result())

        assertTrue(backend.submitted.isEmpty())
        assertEquals("kept in case the player sets up an account today", listOf(result()), outbox.pending)
    }

    @Test
    fun `sends and forgets a result the server takes`() = runTest {
        account.create("Anna")
        val outbox = outbox()

        outbox.enqueue(result())

        assertEquals(listOf(result()), backend.submitted)
        assertTrue(outbox.pending.isEmpty())
        assertFalse(file.exists())
    }

    @Test
    fun `drops a result the server refuses`() = runTest {
        account.create("Anna")
        backend.submitErrors += BackendError.Refused("hot_or_cold is not playable yet")
        val outbox = outbox()

        outbox.enqueue(result())

        assertTrue(outbox.pending.isEmpty())
    }

    @Test
    fun `keeps a result that could not be sent across launches`() = runTest {
        account.create("Anna")
        backend.submitErrors += BackendError.Unavailable
        outbox().enqueue(result())

        val relaunched = outbox()
        assertEquals(listOf(result()), relaunched.pending)

        relaunched.flush()
        assertEquals(listOf(result()), backend.submitted)
        assertTrue(relaunched.pending.isEmpty())
    }

    @Test
    fun `stops at the first result that could not be sent`() = runTest {
        account.create("Anna")
        val outbox = outbox()
        backend.submitErrors += BackendError.Unavailable
        outbox.enqueue(result(game = DailyGame.Trivia))
        backend.submitErrors += BackendError.Unavailable
        outbox.enqueue(result(game = DailyGame.HotOrCold))

        assertEquals(2, outbox.pending.size)
        assertTrue(backend.submitted.isEmpty())
    }

    @Test
    fun `drops results the server would no longer take`() = runTest {
        account.create("Anna")
        backend.submitErrors += BackendError.Unavailable
        val outbox = outbox()
        outbox.enqueue(result(day = "2026-11-26"))

        outbox.flush()

        assertTrue(outbox.pending.isEmpty())
        assertTrue(backend.submitted.isEmpty())
    }

    @Test
    fun `queues one result per day and game`() = runTest {
        val outbox = outbox()
        outbox.enqueue(result())
        outbox.enqueue(result())

        assertEquals(1, outbox.pending.size)
    }

    @Test
    fun `deleting the account empties it`() = runTest {
        account.create("Anna")
        backend.submitErrors += BackendError.Unavailable
        val outbox = outbox()
        account.addLocalDataClearer(outbox::clear)
        outbox.enqueue(result())

        account.deleteOnlineData()

        assertTrue(outbox.pending.isEmpty())
        assertTrue(outbox().pending.isEmpty())
    }
}

/** The same cases as iOS's `DailyPuzzlesTests`. */
class DailyPuzzlesTest {
    private val backend = FakeBackend()
    private val cache = File(Files.createTempDirectory("puzzles").toFile(), "puzzles.json")

    @Test
    fun `serves the cached puzzles when offline`() = runTest {
        val clock = Clock.fixed(NOON, ZoneOffset.UTC)
        val day = DailyDate.today(clock)
        val puzzle = DailyPuzzle(day, DailyGame.HotOrCold, JsonObject(mapOf("answer" to JsonPrimitive("PE"))))
        backend.puzzles[day] = listOf(puzzle)
        val puzzles = DailyPuzzles(backend, cache, clock)

        val online = puzzles.today()
        backend.nextError = BackendError.Unavailable
        val offline = puzzles.today()

        assertEquals(listOf(puzzle), online)
        assertEquals(listOf(puzzle), offline)
    }

    @Test
    fun `ignores another day's cache`() = runTest {
        val yesterday = Clock.fixed(NOON.minusSeconds(86_400), ZoneOffset.UTC)
        val day = DailyDate.today(yesterday)
        backend.puzzles[day] = listOf(DailyPuzzle(day, DailyGame.Trivia, JsonObject(emptyMap())))
        DailyPuzzles(backend, cache, yesterday).today()

        backend.nextError = BackendError.Unavailable
        val today = DailyPuzzles(backend, cache, Clock.fixed(NOON, ZoneOffset.UTC)).today()

        assertTrue(today.isEmpty())
    }
}
