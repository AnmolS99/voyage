package com.anmol.voyage.ui.daily

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.anmol.voyage.R
import com.anmol.voyage.daily.DailyGame
import com.anmol.voyage.daily.DailyGameSession
import com.anmol.voyage.daily.DailyGamesStore
import com.anmol.voyage.daily.DailyOutcome
import com.anmol.voyage.daily.DailyPuzzle
import com.anmol.voyage.daily.HotOrColdGame
import com.anmol.voyage.daily.PlayableDailyGame
import com.anmol.voyage.data.CountryDataCache
import com.anmol.voyage.data.FlagEmoji
import com.anmol.voyage.ui.challenges.ChallengeWorldScene
import com.anmol.voyage.ui.challenges.ConfirmDialog
import com.anmol.voyage.ui.challenges.ConfirmHintPill
import com.anmol.voyage.ui.challenges.FeedbackBanner
import com.anmol.voyage.ui.challenges.HudPill
import com.anmol.voyage.ui.theme.LocalVoyageFonts
import com.anmol.voyage.ui.theme.VoyagePalette
import java.text.NumberFormat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Hot or Cold on the daily hub — iOS's `HotOrColdDailyGame`. */
object HotOrColdDailyGame : PlayableDailyGame {
    override val game = DailyGame.HotOrCold

    @Composable
    override fun scoreText(outcome: DailyOutcome): String = pluralStringResource(
        if (outcome.solved) R.plurals.daily_hot_or_cold_found else R.plurals.daily_hot_or_cold_gave_up,
        outcome.score,
        outcome.score,
    )

    @Composable
    override fun shareSummary(outcome: DailyOutcome, puzzle: DailyPuzzle, progress: DailyGamesStore.Progress): String {
        val score = scoreText(outcome)
        val answer = HotOrColdGame.answer(puzzle) ?: return score
        return HotOrColdGame.shareSummary(score, answer, progress.guesses, CountryDataCache.shared::borderDistanceKm)
    }

    override fun answer(puzzle: DailyPuzzle, progress: DailyGamesStore.Progress): String? {
        val code = HotOrColdGame.answer(puzzle) ?: return null
        val name = CountryDataCache.shared.countryWithIsoCode(code)?.name ?: return null
        return "$name ${FlagEmoji.of(code)}"
    }

    @Composable
    override fun Play(puzzle: DailyPuzzle, session: DailyGameSession) = HotOrColdGameScreen(puzzle, session)
}

/**
 * One game of Hot or Cold: its rules, and its world on Home's globe — a
 * [ChallengeWorldScene] that the session hands to Home while it is played.
 */
private class HotOrColdPlay(
    answer: String,
    private val session: DailyGameSession,
    private val cache: CountryDataCache,
    private val scope: CoroutineScope,
) {
    sealed interface Banner {
        data class Found(val outcome: DailyOutcome) : Banner
        data class ItWas(val country: String) : Banner
    }

    val game = HotOrColdGame(answer, session.progress.guesses, cache::borderDistanceKm)
    val scene = ChallengeWorldScene(::tap)
    var banner: Banner? by mutableStateOf(null)
    var onTap: (HotOrColdGame.Tap) -> Unit = {}

    init {
        game.guesses.forEach { scene.highlight(name(it.code), VoyagePalette.heat[it.step]) }
    }

    fun name(code: String): String = cache.countryWithIsoCode(code)?.name ?: code

    fun giveUp() {
        game.giveUp()?.let(::reveal)
    }

    /** Records a game that ended while the screen went away mid-reveal. */
    fun finishNow() {
        game.outcome?.let { session.finish(game.codes, outcome = it) }
    }

    private fun tap(country: String) {
        val code = cache.countryNamed(country)?.isoCode ?: return
        val result = game.tap(code)
        onTap(result)
        when (result) {
            // Only outline it: flying to the tap would move the country out from
            // under the finger before the confirming tap.
            HotOrColdGame.Tap.Marked -> scene.select(country)
            is HotOrColdGame.Tap.Guessed -> {
                scene.deselect()
                scene.highlight(country, VoyagePalette.heat[result.guess.step])
                session.save(game.codes)
            }
            is HotOrColdGame.Tap.Solved -> game.outcome?.let(::reveal)
            HotOrColdGame.Tap.Ignored -> Unit
        }
    }

    /** Shows the answer, flies to it, and hands over to the result. */
    private fun reveal(outcome: DailyOutcome) {
        val answer = name(game.answer)
        scene.highlight(answer, VoyagePalette.hotOrColdAnswer)
        scene.select(answer, cache.hitTester.focus(answer))
        banner = if (outcome.solved) Banner.Found(outcome) else Banner.ItWas(answer)
        scope.launch {
            delay(FLIGHT_MILLIS)
            scene.deselect()
            delay(REVEAL_MILLIS)
            session.finish(game.codes, outcome = outcome)
        }
    }

    private companion object {
        /** Long enough for the flight to the answer to land — iOS `flightSeconds`. */
        const val FLIGHT_MILLIS = 900L

        /** How long the found answer stays on the globe before the result — iOS `revealSeconds`. */
        const val REVEAL_MILLIS = 1_800L
    }
}

/**
 * Find today's country on Home's globe: each guess is filled by how close it is,
 * and listed with its distance — iOS's `HotOrColdGameView`. Only the controls are
 * drawn here; taps elsewhere fall through to the globe.
 */
@Composable
private fun HotOrColdGameScreen(puzzle: DailyPuzzle, session: DailyGameSession) {
    val scope = rememberCoroutineScope()
    val play = remember(session) {
        HotOrColdPlay(HotOrColdGame.answer(puzzle).orEmpty(), session, CountryDataCache.shared, scope)
    }
    val haptics = LocalHapticFeedback.current
    play.onTap = { tap ->
        when (tap) {
            HotOrColdGame.Tap.Marked -> HapticFeedbackType.SegmentTick
            is HotOrColdGame.Tap.Guessed -> HapticFeedbackType.ContextClick
            is HotOrColdGame.Tap.Solved -> HapticFeedbackType.Confirm
            HotOrColdGame.Tap.Ignored -> null
        }?.let(haptics::performHapticFeedback)
    }
    DisposableEffect(play) {
        session.scene = play.scene
        onDispose {
            play.finishNow()
            session.scene = null
        }
    }
    var confirmingGiveUp by remember { mutableStateOf(false) }
    val game = play.game

    Column(
        modifier = Modifier
            .fillMaxSize()
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .padding(horizontal = 20.dp, vertical = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            FilledTonalIconButton(onClick = session::close) {
                Icon(Icons.Rounded.Close, contentDescription = stringResource(R.string.daily_done))
            }
            Spacer(modifier = Modifier.weight(1f))
            HudPill {
                Row(
                    modifier = Modifier.padding(horizontal = 18.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Text(
                        stringResource(R.string.daily_hot_or_cold_prompt),
                        style = MaterialTheme.typography.titleMedium.copy(fontFamily = LocalVoyageFonts.current.display),
                    )
                    if (game.guesses.isNotEmpty()) {
                        Text(
                            "${game.guesses.size}",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = VoyagePalette.buttonColor,
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.weight(1f))

        AnimatedContent(
            targetState = play.banner ?: game.pendingGuess?.let { ConfirmHint },
            transitionSpec = {
                (slideInVertically { it / 2 } + fadeIn()) togetherWith (slideOutVertically { it / 2 } + fadeOut())
            },
            label = "hotOrColdBanner",
        ) { shown ->
            when (shown) {
                is HotOrColdPlay.Banner.Found ->
                    FeedbackBanner(HotOrColdDailyGame.scoreText(shown.outcome), VoyagePalette.hotOrColdAnswer) { play.banner = null }
                is HotOrColdPlay.Banner.ItWas ->
                    FeedbackBanner(stringResource(R.string.daily_it_was, shown.country), VoyagePalette.challengeWrong) {
                        play.banner = null
                    }
                ConfirmHint -> ConfirmHintPill()
                else -> Unit
            }
        }

        GuessCard(play, onGiveUp = { confirmingGiveUp = true })
    }

    if (confirmingGiveUp) {
        ConfirmDialog(
            title = R.string.daily_hot_or_cold_give_up_title,
            message = R.string.daily_hot_or_cold_give_up_message,
            confirm = R.string.daily_hot_or_cold_give_up,
            onConfirm = {
                confirmingGiveUp = false
                play.giveUp()
            },
            onDismiss = { confirmingGiveUp = false },
            dismiss = R.string.daily_hot_or_cold_keep_playing,
        )
    }
}

private data object ConfirmHint

/**
 * The closest guesses and the newest ([HotOrColdGame.listed]), and Give up: only
 * as tall as what it shows, so the globe keeps the screen.
 */
@Composable
private fun GuessCard(play: HotOrColdPlay, onGiveUp: () -> Unit) {
    val game = play.game
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.92f),
        // Translucent, so contentColorFor can't match it: name the text color.
        contentColor = MaterialTheme.colorScheme.onSurface,
        shadowElevation = 2.dp,
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (game.guesses.isEmpty()) {
                Text(
                    stringResource(R.string.daily_hot_or_cold_start),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.fillMaxWidth(),
                    textAlign = TextAlign.Center,
                )
                return@Column
            }
            val newest = game.guesses.last().code
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                game.listed.forEach { GuessRow(play, it, isNewest = it.code == newest) }
            }
            if (game.outcome == null) {
                TextButton(onClick = onGiveUp, modifier = Modifier.fillMaxWidth()) {
                    Text(stringResource(R.string.daily_hot_or_cold_give_up), color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}

@Composable
private fun GuessRow(play: HotOrColdPlay, guess: HotOrColdGame.Guess, isNewest: Boolean) {
    val isAnswer = guess.code == play.game.answer
    val distance = if (guess.km == 0) {
        stringResource(R.string.daily_hot_or_cold_neighbour)
    } else {
        stringResource(R.string.daily_hot_or_cold_km, NumberFormat.getIntegerInstance().format(guess.km))
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(
                if (isNewest) VoyagePalette.buttonColor.copy(alpha = 0.12f) else Color.Transparent,
                RoundedCornerShape(10.dp),
            )
            .padding(horizontal = 10.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Box(
            modifier = Modifier
                .size(12.dp)
                .background(if (isAnswer) VoyagePalette.hotOrColdAnswer else VoyagePalette.heat[guess.step], CircleShape),
        )
        Text(
            play.name(guess.code),
            style = MaterialTheme.typography.bodyLarge.copy(fontFamily = LocalVoyageFonts.current.display),
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        Text(
            distance,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = if (isNewest) FontWeight.SemiBold else FontWeight.Normal,
            color = if (isNewest) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}
