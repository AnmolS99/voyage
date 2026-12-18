package com.anmol.voyage.ui.daily

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.GpsFixed
import androidx.compose.material.icons.rounded.Map
import androidx.compose.material.icons.rounded.TextFields
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.anmol.voyage.R
import com.anmol.voyage.daily.DailyGame
import com.anmol.voyage.daily.DailyGameSession
import com.anmol.voyage.daily.DailyGamesStore
import com.anmol.voyage.daily.DailyOutcome
import com.anmol.voyage.daily.DailyPuzzle
import com.anmol.voyage.daily.DailyStats
import com.anmol.voyage.daily.PlayableDailyGame
import com.anmol.voyage.daily.ResultLine
import com.anmol.voyage.daily.ShortestRouteGame
import com.anmol.voyage.daily.ShortestRouteGame.Entry
import com.anmol.voyage.daily.ShortestRouteGame.Hint
import com.anmol.voyage.daily.ShortestRouteGame.Rejection
import com.anmol.voyage.data.CountryDataCache
import com.anmol.voyage.data.CountryFocus
import com.anmol.voyage.data.CountrySearchIndex
import com.anmol.voyage.data.FlagEmoji
import com.anmol.voyage.ui.ScreenCloseButton
import com.anmol.voyage.ui.challenges.ChallengeWorldScene
import com.anmol.voyage.ui.challenges.FeedbackBanner
import com.anmol.voyage.ui.challenges.GuessField
import com.anmol.voyage.ui.challenges.HudPill
import com.anmol.voyage.ui.challenges.dismissKeyboardOnTap
import com.anmol.voyage.ui.theme.LocalVoyageFonts
import com.anmol.voyage.ui.theme.VoyagePalette
import com.anmol.voyage.ui.theme.rememberReduceMotion
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Shortest Route on the daily hub — iOS's `ShortestRouteDailyGame`. */
object ShortestRouteDailyGame : PlayableDailyGame {
    override val game = DailyGame.ShortestRoute
    override val answerIsLong = true

    private val graph get() = CountryDataCache.shared.countryGraph

    @Composable
    override fun scoreText(outcome: DailyOutcome): String = when {
        ShortestRouteGame.gaveUp(outcome) -> stringResource(R.string.daily_gave_up)
        !outcome.solved -> stringResource(R.string.daily_out_of_guesses)
        outcome.score == ShortestRouteGame.PERFECT -> stringResource(R.string.daily_shortest_route_perfect)
        else -> stringResource(R.string.daily_shortest_route_over, ShortestRouteGame.extraGuesses(outcome.score))
    }

    /** Every solved score has a bar of its own: Perfect, +0, …, +5. */
    @Composable
    override fun bucketLabels(floors: List<Int>): List<String> =
        floors.map { scoreText(DailyOutcome(it, solved = true)) } + DailyStats.FAILURE_LABEL

    @Composable
    override fun shareSummary(outcome: DailyOutcome, puzzle: DailyPuzzle, progress: DailyGamesStore.Progress): String {
        val score = scoreText(outcome)
        val route = ShortestRouteGame.Puzzle.of(puzzle) ?: return score
        return ShortestRouteGame.shareSummary(score, route, progress.guesses, progress.hintsUsed, graph)
    }

    /**
     * The player's route, start to end: "Portugal → Spain → France → Germany → Poland".
     * Without one, a shortest route through the most of their guesses.
     */
    override fun answer(puzzle: DailyPuzzle, progress: DailyGamesStore.Progress): String? {
        val route = ShortestRouteGame.Puzzle.of(puzzle) ?: return null
        val game = ShortestRouteGame(route, graph, progress.guesses)
        val cache = CountryDataCache.shared
        return game.revealRoute
            .joinToString(" → ") { cache.countryWithIsoCode(it)?.name ?: it }
    }

    @Composable
    override fun resultLine(outcome: DailyOutcome, progress: DailyGamesStore.Progress): String {
        val hints = if (progress.guesses.isEmpty()) null else ShortestRouteGame.hintCount(progress.hintsUsed)
        return when (val line = ShortestRouteGame.resultLine(outcome, hints)) {
            ResultLine.Perfect -> stringResource(R.string.daily_shortest_route_result_perfect)
            ResultLine.OutOfGuesses -> stringResource(R.string.daily_out_of_guesses)
            ResultLine.GaveUp -> stringResource(R.string.daily_gave_up)
            is ResultLine.Extra -> {
                val hintsUsed = line.hints?.let { pluralStringResource(R.plurals.daily_shortest_route_hints_used, it, it) }
                val extraGuesses = pluralStringResource(R.plurals.daily_shortest_route_extra_guesses, line.guesses, line.guesses)
                when {
                    line.guesses == 0 -> stringResource(
                        R.string.daily_shortest_route_no_extra_guesses,
                        hintsUsed ?: stringResource(R.string.daily_shortest_route_some_hints_used),
                    )
                    hintsUsed == null -> extraGuesses
                    else -> stringResource(R.string.daily_shortest_route_extra_guesses_and_hints, extraGuesses, hintsUsed)
                }
            }
        }
    }

    @Composable
    override fun Play(puzzle: DailyPuzzle, session: DailyGameSession) {
        val route = ShortestRouteGame.Puzzle.of(puzzle) ?: return
        ShortestRouteGameScreen(route, session)
    }
}

/**
 * One game of Shortest Route: its rules, and its world on Home's globe — a
 * [ChallengeWorldScene] that draws only the start, the end and the guesses'
 * borders, each guess filled by how far it is from a shortest route.
 */
private class ShortestRoutePlay(
    puzzle: ShortestRouteGame.Puzzle,
    private val session: DailyGameSession,
    private val cache: CountryDataCache,
    private val scope: CoroutineScope,
    private val reduceMotion: Boolean,
) {
    sealed interface Banner {
        data class Refused(val why: Rejection, val country: String) : Banner
        data class Ended(val outcome: DailyOutcome) : Banner
    }

    val game = ShortestRouteGame(
        puzzle,
        cache.countryGraph,
        session.progress.guesses,
        session.progress.hintsUsed,
        session.progress.revealed,
    )
    val scene = ChallengeWorldScene(onTap = {})
    val suggestions = CountrySearchIndex.ofCountryNames(cache)
    var stopLabel: String? by mutableStateOf(null)
    var banner: Banner? by mutableStateOf(null)
    var onEntry: (Entry) -> Unit = {}

    init {
        scene.hidesEarth = true
        paint()
    }

    fun name(code: String): String = cache.countryWithIsoCode(code)?.name ?: code

    fun submit(typed: String) {
        val code = cache.countryNamed(typed)?.isoCode
        val entry = if (code == null) Entry.Rejected(Rejection.Unknown) else game.guess(code)
        onEntry(entry)
        when (entry) {
            is Entry.Rejected -> if (entry.why != Rejection.GameOver) banner = Banner.Refused(entry.why, typed.trim())
            is Entry.Guessed -> {
                banner = null
                paint()
                code?.let(::follow)
                save()
            }
            Entry.Solved, Entry.OutOfGuesses -> {
                game.outcome?.let(::end)
            }
        }
    }

    fun use(hint: Hint) {
        if (!game.use(hint)) return
        paint()
        if (hint == Hint.NextCountry) game.revealed?.let(::follow)
        save()
    }

    fun giveUp() {
        game.giveUp()?.let(::end)
    }

    fun frameStartAndEnd() = frame(listOf(game.puzzle.start, game.puzzle.end))

    /** Records a game that ended while the screen went away mid-reveal. */
    fun finishNow() {
        game.outcome?.let(::finish)
    }

    private fun save() = session.save(game.guesses, game.hintsUsed, game.revealed)

    private fun end(outcome: DailyOutcome) {
        val stops = game.revealRoute
        banner = null
        scene.reset()
        if (!game.hasUsed(Hint.AllOutlines)) scene.outlinedCountries = emptySet()
        frame(stops)
        scope.launch {
            if (!reduceMotion) delay(650)
            stops.forEachIndexed { index, code ->
                if (!reduceMotion) {
                    stopLabel = "${index + 1} / ${stops.size} · ${name(code)}"
                    show(code, VoyagePalette.route[1])
                    delay(minOf(460L, 4500L / stops.size))
                }
                val endpoint = code == game.puzzle.start || code == game.puzzle.end
                show(code, if (endpoint) VoyagePalette.routeEnds else VoyagePalette.route[0])
            }
            stopLabel = null
            banner = Banner.Ended(outcome)
            delay(1200)
            finish(outcome)
        }
    }

    private fun show(code: String, color: Color) {
        scene.highlight(name(code), color)
        scene.outlinedCountries = scene.outlinedCountries?.plus(name(code))
    }

    private fun finish(outcome: DailyOutcome) =
        session.finish(game.guesses, game.hintsUsed, game.revealed, cache.countryGraph.version, outcome)

    private fun paint() {
        val hinted = game.hinted
        val colors = mapOf(game.puzzle.start to VoyagePalette.routeEnds, game.puzzle.end to VoyagePalette.routeEnds) +
            game.guesses.associateWith { VoyagePalette.route[game.detour(it)] } +
            listOfNotNull(hinted).associateWith { VoyagePalette.routeEnds }
        colors.forEach { (code, color) -> scene.highlight(name(code), color) }
        if (hinted != null) scene.select(name(hinted)) else scene.deselect()
        scene.outlinedCountries = if (game.hasUsed(Hint.AllOutlines)) null else colors.keys.map(::name).toSet()
    }

    /** Fits the camera to all of [codes]. */
    private fun frame(codes: List<String>) {
        val foci = codes.mapNotNull { cache.hitTester.focus(name(it)) }
        if (foci.isNotEmpty()) scene.frameRoute(foci.reduce { all, next -> CountryFocus.enclosing(all, next) })
    }

    /** Follows the guesses at the current zoom. */
    private fun follow(code: String) {
        cache.hitTester.center(name(code))?.let { scene.flyTo(it, distance = null) }
    }

}

/**
 * The suggestion list's cap, lower than other games' so the keyboard, list and
 * top bar leave some globe in view — iOS `ShortestRouteGameView.suggestionsMaxHeight`.
 */
private val SUGGESTIONS_MAX_HEIGHT = 140.dp

/**
 * Get from the start to the end on Home's globe by naming the countries in
 * between — iOS's `ShortestRouteGameView`. Only the controls are drawn here.
 * While the keyboard is up the hints step aside, and a tap off the controls
 * puts the keyboard away.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ShortestRouteGameScreen(puzzle: ShortestRouteGame.Puzzle, session: DailyGameSession) {
    val scope = rememberCoroutineScope()
    val reduceMotion = rememberReduceMotion()
    val play = remember(session) { ShortestRoutePlay(puzzle, session, CountryDataCache.shared, scope, reduceMotion) }
    val haptics = LocalHapticFeedback.current
    play.onEntry = { entry ->
        when (entry) {
            is Entry.Guessed -> HapticFeedbackType.ContextClick
            Entry.Solved -> HapticFeedbackType.Confirm
            Entry.OutOfGuesses, is Entry.Rejected -> HapticFeedbackType.Reject
        }.let(haptics::performHapticFeedback)
    }
    DisposableEffect(play) {
        session.scene = play.scene
        play.frameStartAndEnd()
        onDispose {
            play.finishNow()
            session.scene = null
        }
    }
    val game = play.game
    val typing = WindowInsets.isImeVisible

    Box(modifier = Modifier.fillMaxSize()) {
        // Under the controls, so only taps that miss them land here. The globe
        // is not a child, so it takes a layer of its own, there only while typing.
        if (typing) Box(modifier = Modifier.fillMaxSize().dismissKeyboardOnTap(LocalFocusManager.current))

        Column(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .imePadding()
                .padding(horizontal = 20.dp, vertical = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                ScreenCloseButton(onClick = session::close)
                Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.CenterEnd) {
                    HudPill {
                        Column(
                            modifier = Modifier
                                .animateContentSize(
                                    animationSpec = if (reduceMotion) snap() else spring(stiffness = Spring.StiffnessMediumLow),
                                    alignment = Alignment.Center,
                                )
                                .then(if (typing) Modifier else Modifier.fillMaxWidth())
                                .padding(horizontal = 18.dp, vertical = 8.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            val prompt = stringResource(R.string.daily_shortest_route_prompt, play.name(game.puzzle.start), play.name(game.puzzle.end))
                            val flags = stringResource(
                                R.string.daily_shortest_route_flag_prompt,
                                FlagEmoji.of(game.puzzle.start),
                                FlagEmoji.of(game.puzzle.end),
                            )
                            val titleStyle = MaterialTheme.typography.titleMedium.copy(fontFamily = LocalVoyageFonts.current.display)
                            AnimatedContent(
                                targetState = typing,
                                modifier = Modifier.clearAndSetSemantics { contentDescription = prompt },
                                // The pill animates its own size, so this one only fades.
                                transitionSpec = {
                                    fadeIn(tween(200)) togetherWith fadeOut(tween(120)) using
                                        SizeTransform(clip = false) { _, _ -> snap() }
                                },
                                contentAlignment = Alignment.Center,
                                label = "prompt",
                            ) { showsFlags ->
                                Text(
                                    if (showsFlags) flags else prompt,
                                    style = if (showsFlags) titleStyle.copy(fontSize = 20.sp) else titleStyle,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            Text(
                                play.stopLabel ?: game.outcome?.let { ShortestRouteDailyGame.scoreText(it) }
                                    ?: pluralStringResource(R.plurals.daily_guesses_left, game.guessesLeft, game.guessesLeft),
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold,
                                color = VoyagePalette.buttonColor,
                            )
                        }
                    }
                }
            }

            if (game.outcome == null && game.hasUsed(Hint.Initials)) {
                HudPill {
                    Text(
                        game.route.joinToString(" · ") { ShortestRouteGame.initials(play.name(it)) },
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                    )
                }
            }

            Spacer(modifier = Modifier.weight(1f))

            AnimatedContent(
                targetState = play.banner,
                transitionSpec = {
                    (slideInVertically { it / 2 } + fadeIn()) togetherWith (slideOutVertically { it / 2 } + fadeOut())
                },
                label = "shortestRouteBanner",
            ) { shown ->
                when (shown) {
                    is ShortestRoutePlay.Banner.Refused ->
                        FeedbackBanner(refusal(shown), VoyagePalette.challengeWrong) { play.banner = null }
                    is ShortestRoutePlay.Banner.Ended -> FeedbackBanner(
                        ShortestRouteDailyGame.scoreText(shown.outcome),
                        if (shown.outcome.solved) VoyagePalette.route[0] else VoyagePalette.challengeWrong,
                    ) { play.banner = null }
                    null -> Unit
                }
            }

            if (game.outcome == null && (game.guesses.isNotEmpty() || (game.canGiveUp && !typing))) GuessCard(play, typing)

            if (game.outcome == null) {
                // Hidden while typing, to give the globe back the room.
                AnimatedVisibility(visible = !typing) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        HintButton(play, Hint.NextCountry, Icons.Rounded.GpsFixed, R.string.daily_shortest_route_next_country)
                        HintButton(play, Hint.AllOutlines, Icons.Rounded.Map, R.string.daily_shortest_route_all_outlines)
                        HintButton(play, Hint.Initials, Icons.Rounded.TextFields, R.string.daily_shortest_route_initials)
                    }
                }
                GuessField(
                    index = play.suggestions,
                    onSubmit = play::submit,
                    placeholder = stringResource(R.string.daily_shortest_route_placeholder),
                    autofocus = false,
                    finished = game.outcome != null,
                    suggestionsMaxHeight = SUGGESTIONS_MAX_HEIGHT,
                )
            }
        }
    }
}

@Composable
private fun refusal(banner: ShortestRoutePlay.Banner.Refused): String = when (banner.why) {
    Rejection.AlreadyGuessed -> stringResource(R.string.daily_already_guessed, banner.country)
    Rejection.StartOrEnd -> stringResource(R.string.daily_shortest_route_start_or_end, banner.country)
    Rejection.Unknown, Rejection.GameOver -> stringResource(R.string.daily_unknown_country, banner.country)
}

/** The guesses, and Reveal answer, which like the hints hides while [typing]. */
@Composable
private fun GuessCard(play: ShortestRoutePlay, typing: Boolean) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.92f),
        // Translucent, so contentColorFor can't match it: name the text color.
        contentColor = MaterialTheme.colorScheme.onSurface,
        shadowElevation = 2.dp,
    ) {
        Column {
            if (play.game.guesses.isNotEmpty()) GuessStrip(play)
            AnimatedVisibility(visible = play.game.canGiveUp && !typing) {
                RevealAnswerButton(onReveal = play::giveUp)
            }
        }
    }
}

/** Every guess so far, oldest first, scrolled to the newest. */
@Composable
private fun GuessStrip(play: ShortestRoutePlay) {
    val guesses = play.game.guesses
    val listState = rememberLazyListState()
    LaunchedEffect(guesses.size) { listState.animateScrollToItem(guesses.lastIndex) }
    LazyRow(
        modifier = Modifier.fillMaxWidth(),
        state = listState,
        contentPadding = PaddingValues(6.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        items(guesses, key = { it }) { code ->
            Row(
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(10.dp)
                        .background(VoyagePalette.route[play.game.detour(code)], CircleShape),
                )
                Text(
                    play.name(code),
                    style = MaterialTheme.typography.bodyLarge.copy(fontFamily = LocalVoyageFonts.current.display),
                    maxLines = 1,
                )
            }
        }
    }
}

@Composable
private fun RowScope.HintButton(
    play: ShortestRoutePlay,
    hint: Hint,
    icon: ImageVector,
    label: Int,
) {
    val used = play.game.hasUsed(hint)
    HudPill(modifier = Modifier.weight(1f).alpha(if (used) 0.5f else 1f)) {
        Row(
            modifier = Modifier
                .clickable(enabled = !used) { play.use(hint) }
                .padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp, Alignment.CenterHorizontally),
        ) {
            Icon(
                if (used) Icons.Rounded.Check else icon,
                contentDescription = null,
                tint = VoyagePalette.buttonColor,
                modifier = Modifier.size(14.dp),
            )
            Text(
                stringResource(label),
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center,
                color = if (used) MaterialTheme.colorScheme.onSurfaceVariant else Color.Unspecified,
            )
        }
    }
}
