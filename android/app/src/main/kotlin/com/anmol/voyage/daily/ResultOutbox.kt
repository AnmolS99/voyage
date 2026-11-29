package com.anmol.voyage.daily

import com.anmol.voyage.account.BackendError
import com.anmol.voyage.account.DailyBackend
import com.anmol.voyage.account.UserAccount
import java.io.File
import java.time.Clock
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.serialization.json.Json

/**
 * Finished daily games waiting to reach the server — iOS's `ResultOutbox`. Kept on
 * disk and retried, so a result made offline still counts, and never in the way
 * of the result screen.
 *
 * Call it from one thread (the main one), as the app does.
 */
class ResultOutbox(
    private val account: UserAccount,
    private val backend: DailyBackend,
    private val file: File,
    private val clock: Clock = Clock.systemUTC(),
) {
    var pending: List<DailyResult> = runCatching { Json.decodeFromString<List<DailyResult>>(file.readText()) }
        .getOrDefault(emptyList())
        private set

    private var isFlushing = false

    suspend fun enqueue(result: DailyResult) {
        if (pending.any { it.day == result.day && it.game == result.game }) return
        pending = pending + result
        save()
        flush()
    }

    /**
     * Sends what it can: a result the server takes or refuses leaves the queue, and
     * one that couldn't be sent waits for the next flush.
     */
    suspend fun flush() {
        if (!account.hasAccount.value || isFlushing) return
        isFlushing = true
        try {
            pending = pending.filter { DailyDate.isWithinServerWindow(it.day, clock.instant()) }
            if (pending.isEmpty()) return
            try {
                account.ensureSignedIn()
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                return
            }
            while (pending.isNotEmpty()) {
                try {
                    backend.submitResult(pending.first())
                } catch (error: BackendError.Refused) {
                } catch (error: CancellationException) {
                    throw error
                } catch (error: Exception) {
                    return
                }
                pending = pending.drop(1)
            }
        } finally {
            isFlushing = false
            save()
        }
    }

    fun clear() {
        pending = emptyList()
        file.delete()
    }

    private fun save() {
        if (pending.isEmpty()) {
            file.delete()
            return
        }
        file.parentFile?.mkdirs()
        file.writeText(Json.encodeToString(pending))
    }
}
