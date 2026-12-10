package com.anmol.voyage.daily

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import java.io.File
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/**
 * What the daily games remember on this device — iOS's `DailyGamesStore`: each
 * finished result (for the cards and the streaks), the game in progress, and
 * whether the new daily has started. Results are refreshed from the server on a
 * new device ([DailyHub]); a game in progress stays on its device.
 */
class DailyGamesStore(private val file: File) {

    /** A game started today and not finished: the guesses so far, so it can resume. */
    @Serializable
    data class Progress(
        val day: String,
        val guesses: List<String> = emptyList(),
        val hintsUsed: Int = 0,
        /** A country a hint showed, so a resumed game shows the same one. */
        val revealed: String? = null,
    )

    @Serializable
    private data class Saved(
        /** Keyed `game|day`, as on iOS. */
        val results: Map<String, DailyOutcome> = emptyMap(),
        val progress: Map<DailyGame, Progress> = emptyMap(),
        val isLive: Boolean = false,
        val toastDay: String? = null,
        val visitedDay: String? = null,
    )

    private var saved by mutableStateOf(
        runCatching { json.decodeFromString<Saved>(file.readText()) }.getOrDefault(Saved()),
    )

    val results: Map<String, DailyOutcome> get() = saved.results
    val progress: Map<DailyGame, Progress> get() = saved.progress

    /** Set once today's puzzles have come from the new daily: the cutover, which never goes back. */
    val isLive: Boolean get() = saved.isLive

    /** The last day the Daily tab was opened, which clears that day's badge. */
    val visitedDay: String? get() = saved.visitedDay

    fun outcome(game: DailyGame, day: String): DailyOutcome? = saved.results[key(game, day)]

    fun streak(game: DailyGame, today: String): DailyStreak {
        val prefix = "${game.serialName}|"
        val days = saved.results.filterKeys { it.startsWith(prefix) }.mapKeys { it.key.removePrefix(prefix) }
        return DailyStreak.of(days.mapValues { it.value.solved }, today)
    }

    /**
     * A finished game. The first result for a day stands; the day's moves stay
     * until midnight, so the result can still be shared.
     */
    fun record(outcome: DailyOutcome, game: DailyGame, day: String) = update {
        if (key(game, day) in it.results) it else it.copy(results = it.results + (key(game, day) to outcome))
    }

    fun setProgress(value: Progress, game: DailyGame) = update { it.copy(progress = it.progress + (game to value)) }

    /** Closes, without a result, any game left in progress from an earlier day. */
    fun dropProgress(before: String) = update { saved ->
        saved.copy(progress = saved.progress.filterValues { it.day == before })
    }

    /** Adds the server's results this device doesn't have, as on a new device. */
    fun merge(recorded: List<DailyRecordedResult>) = update { saved ->
        saved.copy(results = recorded.associate { key(it.game, it.date) to it.outcome } + saved.results)
    }

    fun markLive() = update { it.copy(isLive = true) }

    /** True the first time it is asked on [today]: the "puzzles are ready" toast shows once a day. */
    fun claimToast(today: String): Boolean {
        if (saved.toastDay == today) return false
        update { it.copy(toastDay = today) }
        return true
    }

    fun markVisited(today: String) = update { it.copy(visitedDay = today) }

    /** Forgets every result and game in progress, as when the online data is deleted. */
    fun clear() = update { it.copy(results = emptyMap(), progress = emptyMap()) }

    private fun update(transform: (Saved) -> Saved) {
        val updated = transform(saved)
        if (updated == saved) return
        saved = updated
        file.parentFile?.mkdirs()
        runCatching { file.writeText(json.encodeToString(updated)) }
    }

    private companion object {
        val json = Json { ignoreUnknownKeys = true }

        fun key(game: DailyGame, day: String) = "${game.serialName}|$day"
    }
}
