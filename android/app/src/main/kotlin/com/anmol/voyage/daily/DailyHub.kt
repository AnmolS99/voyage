package com.anmol.voyage.daily

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.anmol.voyage.account.DailyBackend
import com.anmol.voyage.account.UserAccount
import java.time.Clock
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/** Where one of today's games stands, as its card on the hub shows it — iOS's `DailyCardState`. */
sealed interface DailyCardState {
    /** No puzzle today, or the app can't play this game yet. */
    data object Unavailable : DailyCardState
    data object NotStarted : DailyCardState
    data object InProgress : DailyCardState
    data class Done(val outcome: DailyOutcome) : DailyCardState

    /** How the card is marked: its outline, status color and trailing icon. */
    val mark: DailyCardMark
        get() = when (this) {
            Unavailable, NotStarted -> DailyCardMark.Unmarked
            InProgress -> DailyCardMark.InProgress
            is Done -> if (outcome.solved) DailyCardMark.Solved else DailyCardMark.Failed
        }
}

/**
 * A card's mark on the hub — iOS's `DailyCardMark`: started games in terracotta,
 * solved in green, failed in red, the rest unmarked.
 */
enum class DailyCardMark { Unmarked, InProgress, Solved, Failed }

/**
 * The Daily tab — iOS's `DailyHub`: today's three games, their streaks, and the
 * game being played. Only today can be played. At local midnight [tick] moves the
 * hub to the new day and closes, without a result, any game left in progress.
 */
class DailyHub(
    private val account: UserAccount,
    private val source: DailyPuzzles,
    private val outbox: ResultOutbox,
    private val backend: DailyBackend,
    val store: DailyGamesStore,
    private val scope: CoroutineScope,
    games: List<PlayableDailyGame> = DailyGames.playable,
    private val clock: Clock = Clock.systemDefaultZone(),
) {
    private val games = games.associateBy { it.game }
    private var hasMergedServerResults = false

    var today by mutableStateOf(DailyDate.today(clock))
        private set
    var puzzles by mutableStateOf<Map<DailyGame, DailyPuzzle>>(emptyMap())
        private set
    var requestedGame by mutableStateOf<DailyGame?>(null)
    var presented by mutableStateOf<DailyGameSession?>(null)
        private set

    /** Before the first new puzzle the tab keeps the old daily (on Android, its placeholder). */
    val isLive: Boolean get() = store.isLive

    val isLocked: Boolean get() = !account.hasAccount.value

    /** Today's puzzles are here and there's still one to play. */
    val hasUnplayedGame: Boolean
        get() = !isLocked && DailyGame.entries.any {
            cardState(it).let { state -> state == DailyCardState.NotStarted || state == DailyCardState.InProgress }
        }

    /** The tab's badge: a game left to play, until the tab is opened that day. */
    val showsBadge: Boolean get() = hasUnplayedGame && store.visitedDay != today

    fun markVisited() = store.markVisited(today)

    fun cardState(game: DailyGame): DailyCardState {
        if (game !in puzzles || game !in games) return DailyCardState.Unavailable
        store.outcome(game, today)?.let { return DailyCardState.Done(it) }
        return if (store.progress[game]?.day == today) DailyCardState.InProgress else DailyCardState.NotStarted
    }

    fun streak(game: DailyGame): DailyStreak = store.streak(game, today)

    fun playable(game: DailyGame): PlayableDailyGame? = games[game]

    fun secondsUntilNewPuzzles(): Double = DailyDate.secondsUntilMidnight(clock.instant(), clock.zone)

    /** Fetches today's puzzles and, once a launch, the player's results from the server. */
    suspend fun refresh() {
        moveToToday()
        val day = today
        val fetched = source.today()
        if (day != today) return
        puzzles = fetched.filter { it.date == day }.associateBy { it.game }
        if (puzzles.isNotEmpty()) store.markLive()
        mergeServerResults()
    }

    /** Called every minute: past midnight, the hub turns to the new day. */
    suspend fun tick() {
        if (DailyDate.today(clock) == today) return
        puzzles = emptyMap()
        refresh()
    }

    fun request(game: DailyGame?) {
        if (presented?.let { it.id == game && it.day == DailyDate.today(clock) } == true) return
        presented = null
        requestedGame = game
    }

    suspend fun openRequestedGame() {
        val game = requestedGame ?: return
        if (isLocked) return
        refresh()
        if (requestedGame != game || isLocked) return
        requestedGame = null
        if (presented == null) open(game)
    }

    fun open(game: DailyGame) {
        requestedGame = null
        val puzzle = puzzles[game] ?: return
        val playable = games[game] ?: return
        val outcome = store.outcome(game, today)
        val session = DailyGameSession(
            game = playable,
            puzzle = puzzle,
            progress = store.progress[game]?.takeIf { it.day == today } ?: DailyGamesStore.Progress(today),
            outcome = outcome,
            onSave = { store.setProgress(it, game) },
            onFinish = ::finished,
            onClose = ::close,
        )
        presented = session
        if (outcome != null) scope.launch { loadStats(session) }
    }

    fun close() {
        presented = null
    }

    private fun finished(session: DailyGameSession, result: DailyResult, outcome: DailyOutcome) {
        store.record(outcome, result.game, result.day)
        scope.launch {
            outbox.enqueue(result)
            loadStats(session)
        }
    }

    private suspend fun loadStats(session: DailyGameSession) {
        if (isLocked) return session.show(DailyGameSession.StatsState.Unavailable)
        session.show(
            try {
                account.ensureSignedIn()
                DailyGameSession.StatsState.Loaded(backend.fetchStats(session.day, session.id))
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                DailyGameSession.StatsState.Unavailable
            },
        )
    }

    private fun moveToToday() {
        today = DailyDate.today(clock)
        store.dropProgress(before = today)
        presented?.let { if (it.day != today && it.outcome == null) presented = null }
    }

    /** The player's results on the server, which a new device doesn't have yet. */
    private suspend fun mergeServerResults() {
        if (hasMergedServerResults || isLocked) return
        try {
            account.ensureSignedIn()
            store.merge(backend.fetchMyResults())
            hasMergedServerResults = true
        } catch (error: CancellationException) {
            throw error
        } catch (error: Exception) {
        }
    }
}
