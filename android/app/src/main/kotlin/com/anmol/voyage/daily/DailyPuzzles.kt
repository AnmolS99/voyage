package com.anmol.voyage.daily

import com.anmol.voyage.account.DailyBackend
import java.io.File
import java.time.Clock
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/**
 * Today's puzzles — iOS's `DailyPuzzles`. Reading them needs no account, and the
 * last fetch is kept on disk so a game started online can finish offline.
 */
class DailyPuzzles(
    private val backend: DailyBackend,
    private val cacheFile: File,
    private val clock: Clock = Clock.systemDefaultZone(),
) {
    @Serializable
    private data class Cache(val date: String, val puzzles: List<DailyPuzzle>)

    /** Today's puzzles (the device's local date), or the cached ones when offline. */
    suspend fun today(): List<DailyPuzzle> {
        val day = DailyDate.today(clock)
        return try {
            backend.fetchPuzzles(day).also { puzzles ->
                withContext(Dispatchers.IO) {
                    runCatching { cacheFile.writeText(Json.encodeToString(Cache(day, puzzles))) }
                }
            }
        } catch (error: CancellationException) {
            throw error
        } catch (error: Exception) {
            withContext(Dispatchers.IO) {
                runCatching { Json.decodeFromString<Cache>(cacheFile.readText()) }.getOrNull()
            }?.takeIf { it.date == day }?.puzzles.orEmpty()
        }
    }
}
