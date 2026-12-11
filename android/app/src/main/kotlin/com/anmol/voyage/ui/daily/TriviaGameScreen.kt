package com.anmol.voyage.ui.daily

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Cancel
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Lightbulb
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.anmol.voyage.R
import com.anmol.voyage.daily.DailyGame
import com.anmol.voyage.daily.DailyGameSession
import com.anmol.voyage.daily.DailyGamesStore
import com.anmol.voyage.daily.DailyOutcome
import com.anmol.voyage.daily.DailyPuzzle
import com.anmol.voyage.daily.PlayableDailyGame
import com.anmol.voyage.daily.TriviaGame
import com.anmol.voyage.daily.TriviaGame.AnswerType
import com.anmol.voyage.daily.TriviaGame.Entry
import com.anmol.voyage.data.CountryDataCache
import com.anmol.voyage.data.CountrySearchIndex
import com.anmol.voyage.data.FlagEmoji
import com.anmol.voyage.ui.ScreenCloseButton
import com.anmol.voyage.ui.challenges.GuessField
import com.anmol.voyage.ui.challenges.dismissKeyboardOnTap
import com.anmol.voyage.ui.theme.LocalVoyageFonts
import com.anmol.voyage.ui.theme.VoyagePalette
import com.anmol.voyage.ui.theme.readableWidth
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Trivia on the daily hub — iOS's `TriviaDailyGame`. */
object TriviaDailyGame : PlayableDailyGame {
    override val game = DailyGame.Trivia

    @Composable
    override fun scoreText(outcome: DailyOutcome): String =
        when {
            outcome.solved -> pluralStringResource(R.plurals.daily_trivia_solved, outcome.score, outcome.score)
            TriviaGame.gaveUp(outcome) -> gaveUpText(outcome.score)
            else -> stringResource(R.string.daily_out_of_guesses)
        }

    @Composable
    override fun shareSummary(outcome: DailyOutcome, puzzle: DailyPuzzle, progress: DailyGamesStore.Progress): String {
        val score = scoreText(outcome)
        val trivia = TriviaGame.Puzzle.of(puzzle) ?: return score
        return TriviaGame.shareSummary(score, trivia.answer, progress.guesses, progress.hintsUsed)
    }

    /** "France 🇫🇷", or for a capital "La Paz, Bolivia 🇧🇴". */
    override fun answer(puzzle: DailyPuzzle, progress: DailyGamesStore.Progress): String? {
        val trivia = TriviaGame.Puzzle.of(puzzle) ?: return null
        val country = CountryDataCache.shared.countryWithIsoCode(trivia.country)?.name ?: return null
        val flag = FlagEmoji.of(trivia.country)
        return if (trivia.answerType == AnswerType.Capital) "${trivia.answer}, $country $flag" else "$country $flag"
    }

    override fun headline(puzzle: DailyPuzzle): String? = TriviaGame.Puzzle.of(puzzle)?.question

    @Composable
    override fun detail(progress: DailyGamesStore.Progress): String? =
        if (progress.hintsUsed > 0) stringResource(R.string.daily_trivia_hint_used) else null

    override fun readMore(puzzle: DailyPuzzle): String? = TriviaGame.Puzzle.of(puzzle)?.source

    @Composable
    override fun Play(puzzle: DailyPuzzle, session: DailyGameSession) {
        val trivia = TriviaGame.Puzzle.of(puzzle) ?: return
        TriviaGameScreen(trivia, session)
    }
}

/** One game of Trivia: its rules, and what the page says about the last guess. */
private class TriviaPlay(
    puzzle: TriviaGame.Puzzle,
    private val session: DailyGameSession,
    private val cache: CountryDataCache,
    private val scope: CoroutineScope,
) {
    sealed interface Rejection {
        data class AlreadyGuessed(val guess: String) : Rejection
        data class Unknown(val typed: String) : Rejection
    }

    val game = TriviaGame(puzzle, session.progress.guesses, session.progress.hintsUsed)
    val isCapital = puzzle.answerType == AnswerType.Capital
    private val capitals: Set<String> = cache.countries.flatMap { it.capitalNames }.toSet()
    val suggestions: CountrySearchIndex<String> =
        if (isCapital) CountrySearchIndex(capitals.toList(), name = { it }) else CountrySearchIndex.ofCountryNames(cache)
    var rejection: Rejection? by mutableStateOf(null)
    var onEntry: (Entry?) -> Unit = {}

    fun submit(typed: String) {
        val guess = if (isCapital) typed.takeIf { it in capitals } else cache.countryNamed(typed)?.isoCode
        if (guess == null) {
            onEntry(null)
            rejection = Rejection.Unknown(typed.trim())
            return
        }
        val entry = game.guess(guess)
        onEntry(entry)
        when (entry) {
            Entry.AlreadyGuessed -> rejection = Rejection.AlreadyGuessed(label(guess))
            Entry.GameOver -> Unit
            Entry.Wrong -> {
                rejection = null
                save()
            }
            Entry.Solved, Entry.OutOfGuesses -> {
                rejection = null
                game.outcome?.let(::end)
            }
        }
    }

    fun useHint() {
        if (game.useHint()) save()
    }

    /** Straight to the result, which shows the answer. */
    fun reveal() {
        game.giveUp()?.let(::finish)
    }

    /** Records a game that ended while the screen went away before the result. */
    fun finishNow() {
        game.outcome?.let(::finish)
    }

    /** How a guess reads: a country's name, or the capital itself. */
    fun label(guess: String): String = if (isCapital) guess else cache.countryWithIsoCode(guess)?.name ?: guess

    private fun save() = session.save(game.guesses, game.hintsUsed)

    /** Lets the last guess show, then hands over to the result. */
    private fun end(outcome: DailyOutcome) {
        scope.launch {
            delay(END_MILLIS)
            finish(outcome)
        }
    }

    private fun finish(outcome: DailyOutcome) = session.finish(game.guesses, game.hintsUsed, outcome = outcome)

    private companion object {
        /** How long the last guess shows before the result — iOS `endSeconds`. */
        const val END_MILLIS = 1_200L
    }
}

/**
 * Answer the day's question by typing a country or a capital, on a page: the
 * question, a dot per guess, the hint, and the guesses so far — iOS's
 * `TriviaGameView`.
 */
@Composable
private fun TriviaGameScreen(puzzle: TriviaGame.Puzzle, session: DailyGameSession) {
    val scope = rememberCoroutineScope()
    val play = remember(session) { TriviaPlay(puzzle, session, CountryDataCache.shared, scope) }
    val haptics = LocalHapticFeedback.current
    play.onEntry = { entry ->
        when (entry) {
            Entry.Wrong -> HapticFeedbackType.ContextClick
            Entry.Solved -> HapticFeedbackType.Confirm
            Entry.GameOver -> null
            Entry.OutOfGuesses, Entry.AlreadyGuessed, null -> HapticFeedbackType.Reject
        }?.let(haptics::performHapticFeedback)
    }
    DisposableEffect(play) { onDispose(play::finishNow) }
    val game = play.game

    Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .safeDrawingPadding()
                .imePadding(),
        ) {
            ScreenCloseButton(onClick = session::close, modifier = Modifier.padding(horizontal = 20.dp, vertical = 12.dp))
            Column(
                modifier = Modifier
                    .weight(1f)
                    .readableWidth()
                    // The question area, not the field and its suggestions.
                    .dismissKeyboardOnTap(LocalFocusManager.current)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp, vertical = 8.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(24.dp),
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    DailyGameBadge(DailyGame.Trivia, size = 48.dp)
                    Text(stringResource(DailyGame.Trivia.nameRes), style = MaterialTheme.typography.headlineSmall)
                }
                QuestionCard(game.puzzle.question)
                AttemptDots(game)
                play.rejection?.let {
                    Text(
                        rejectionText(play, it),
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = VoyagePalette.challengeWrong,
                    )
                }
                Hint(play)
                if (game.canGiveUp) RevealAnswerButton(onReveal = play::reveal)
                game.guesses.forEach { GuessRow(play.label(it), right = it == game.puzzle.answer) }
            }
            if (game.outcome == null) {
                GuessField(
                    index = play.suggestions,
                    onSubmit = play::submit,
                    modifier = Modifier.readableWidth().padding(horizontal = 20.dp, vertical = 12.dp),
                    placeholder = stringResource(
                        if (play.isCapital) R.string.daily_trivia_capital_placeholder else R.string.daily_trivia_country_placeholder,
                    ),
                )
            }
        }
    }
}

@Composable
private fun rejectionText(play: TriviaPlay, rejection: TriviaPlay.Rejection): String = when (rejection) {
    is TriviaPlay.Rejection.AlreadyGuessed -> stringResource(R.string.daily_already_guessed, rejection.guess)
    is TriviaPlay.Rejection.Unknown -> stringResource(
        if (play.isCapital) R.string.daily_trivia_unknown_capital else R.string.daily_unknown_country,
        rejection.typed,
    )
}

@Composable
private fun QuestionCard(question: String) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surface,
        shadowElevation = 4.dp,
    ) {
        Text(
            question,
            style = MaterialTheme.typography.headlineSmall.copy(fontFamily = LocalVoyageFonts.current.display),
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(horizontal = 20.dp, vertical = 28.dp),
        )
    }
}

/** A dot per guess allowed: red for a wrong one, green for the answer. */
@Composable
private fun AttemptDots(game: TriviaGame) {
    val isDark = MaterialTheme.colorScheme.surface.luminance() < 0.5f
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        repeat(TriviaGame.MAX_GUESSES) { index ->
            val guess = game.guesses.getOrNull(index)
            val color = when (guess) {
                null -> VoyagePalette.track(isDark)
                game.puzzle.answer -> VoyagePalette.challengeCorrect
                else -> VoyagePalette.challengeWrong
            }
            Box(Modifier.size(16.dp).background(color, CircleShape))
        }
    }
}

/**
 * The hint once shown; before that its button, open after
 * [TriviaGame.HINT_AFTER_WRONG_GUESSES] wrong guesses.
 */
@Composable
private fun Hint(play: TriviaPlay) {
    val game = play.game
    AnimatedVisibility(visible = game.hintShown, enter = fadeIn(), exit = fadeOut()) {
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(12.dp),
            color = MaterialTheme.colorScheme.surface,
        ) {
            Row(modifier = Modifier.padding(16.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Icon(Icons.Rounded.Lightbulb, contentDescription = null, tint = VoyagePalette.buttonColor, modifier = Modifier.size(20.dp))
                Text(game.puzzle.hint, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
    if (!game.hintShown && game.outcome == null) {
        val open = game.canUseHint
        OutlinedButton(
            onClick = play::useHint,
            enabled = open,
            border = BorderStroke(1.5.dp, if (open) VoyagePalette.buttonColor else MaterialTheme.colorScheme.outlineVariant),
        ) {
            Icon(
                if (open) Icons.Rounded.Lightbulb else Icons.Rounded.Lock,
                contentDescription = null,
                tint = if (open) VoyagePalette.buttonColor else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(16.dp),
            )
            Text(
                stringResource(if (open) R.string.daily_trivia_show_hint else R.string.daily_trivia_hint_locked),
                fontWeight = FontWeight.SemiBold,
                color = if (open) VoyagePalette.buttonColor else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(start = 8.dp),
            )
        }
    }
}

@Composable
private fun GuessRow(label: String, right: Boolean) {
    Surface(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(10.dp), color = MaterialTheme.colorScheme.surface) {
        Row(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Icon(
                if (right) Icons.Rounded.CheckCircle else Icons.Rounded.Cancel,
                contentDescription = null,
                tint = if (right) VoyagePalette.challengeCorrect else VoyagePalette.challengeWrong,
            )
            Text(label, style = MaterialTheme.typography.bodyLarge.copy(fontFamily = LocalVoyageFonts.current.display))
        }
    }
}
