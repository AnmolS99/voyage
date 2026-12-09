package com.anmol.voyage.daily

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.anmol.voyage.ui.daily.HotOrColdDailyGame
import com.anmol.voyage.ui.daily.ShortestRouteDailyGame
import com.anmol.voyage.ui.daily.TriviaDailyGame
import com.anmol.voyage.ui.map.WorldScene

/**
 * What the Daily tab needs from one game — iOS's `PlayableDailyGame`: how to show
 * its score, a spoiler-free summary to share, and the screen it is played on. Each
 * game (#204, #205, #206) adds one to [DailyGames.playable].
 */
interface PlayableDailyGame {
    val game: DailyGame

    /** "Perfect", "+2", "3 clicks", "Solved in 2". */
    @Composable
    fun scoreText(outcome: DailyOutcome): String

    /**
     * A summary that gives nothing of the answer away. [progress] holds the day's
     * moves on this device, none when the game was played on another one.
     */
    @Composable
    fun shareSummary(outcome: DailyOutcome, puzzle: DailyPuzzle, progress: DailyGamesStore.Progress): String

    /**
     * The day's answer for the result screen, once the game is over: "Peru 🇵🇪".
     * [progress] holds the day's moves on this device, none when played on another.
     */
    fun answer(puzzle: DailyPuzzle, progress: DailyGamesStore.Progress): String?

    /**
     * What the result screen shows under the badge in place of the game's name,
     * such as Trivia's question.
     */
    fun headline(puzzle: DailyPuzzle): String? = null

    /** Whether the result screen names the game under its badge when it has no headline. */
    val showsName: Boolean get() = true

    /** Whether the answer is long, such as a route, and set smaller. */
    val answerIsLong: Boolean get() = false

    /** The result screen's line under the answer: by default [scoreText]. */
    @Composable
    fun resultLine(outcome: DailyOutcome, progress: DailyGamesStore.Progress): String = scoreText(outcome)

    /** A muted note beside the result line, such as the hint used. */
    @Composable
    fun detail(progress: DailyGamesStore.Progress): String? = null

    /** A page about the answer, linked from the result screen. */
    fun readMore(puzzle: DailyPuzzle): String? = null

    /** The histogram's labels, a bar per floor of `daily_games.bucket_floors`, then the failures'. */
    @Composable
    fun bucketLabels(floors: List<Int>): List<String> = DailyStats.bucketLabels(floors)

    /**
     * The game, full screen. It resumes from [DailyGameSession.progress], saves each
     * move with [DailyGameSession.save], and ends with [DailyGameSession.finish]. A
     * game on the globe borrows Home's through [DailyGameSession.scene].
     */
    @Composable
    fun Play(puzzle: DailyPuzzle, session: DailyGameSession)
}

object DailyGames {
    val playable: List<PlayableDailyGame> = listOf(ShortestRouteDailyGame, TriviaDailyGame, HotOrColdDailyGame)
}

/** One game opened from the hub, for today: being played, then its result — iOS's `DailyGameSession`. */
class DailyGameSession(
    val game: PlayableDailyGame,
    val puzzle: DailyPuzzle,
    progress: DailyGamesStore.Progress,
    outcome: DailyOutcome? = null,
    private val onSave: (DailyGamesStore.Progress) -> Unit,
    private val onFinish: (DailyGameSession, DailyResult, DailyOutcome) -> Unit,
    private val onClose: () -> Unit = {},
) {
    sealed interface StatsState {
        data object Loading : StatsState
        data class Loaded(val stats: DailyWorldStats) : StatsState

        /** Offline, no account, or the server had nothing: the result shows alone. */
        data object Unavailable : StatsState
    }

    val id: DailyGame = game.game
    val day: String get() = puzzle.date

    var progress by mutableStateOf(progress)
        private set
    var outcome by mutableStateOf(outcome)
        private set
    var stats by mutableStateOf<StatsState>(StatsState.Loading)
        private set

    /** What the game shows on Home's globe while it is played, like a challenge's scene. */
    var scene: WorldScene? by mutableStateOf(null)

    fun save(guesses: List<String>, hintsUsed: Int = 0, revealed: String? = null) {
        if (outcome != null) return
        progress = progress.copy(guesses = guesses, hintsUsed = hintsUsed, revealed = revealed)
        onSave(progress)
    }

    /** The game is over: [outcome] is the game's own scoring, which the server repeats. */
    fun finish(
        guesses: List<String>,
        hintsUsed: Int = 0,
        revealed: String? = null,
        graphVersion: String? = null,
        outcome: DailyOutcome,
    ) {
        if (this.outcome != null) return
        save(guesses, hintsUsed, revealed)
        this.outcome = outcome
        onFinish(this, DailyResult(day, id, guesses, hintsUsed, graphVersion), outcome)
    }

    /** Back to the hub. A game in progress resumes from its saved moves. */
    fun close() = onClose()

    fun show(stats: StatsState) {
        this.stats = stats
    }
}
