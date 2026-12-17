package com.anmol.voyage.ui.daily

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Cancel
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.PlayCircle
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.anmol.voyage.R
import com.anmol.voyage.account.AccountSetupScreen
import com.anmol.voyage.account.UserAccount
import com.anmol.voyage.daily.DailyCardMark
import com.anmol.voyage.daily.DailyCardState
import com.anmol.voyage.daily.DailyCountdown
import com.anmol.voyage.daily.DailyGame
import com.anmol.voyage.daily.DailyHub
import com.anmol.voyage.daily.DailyOutcome
import com.anmol.voyage.daily.DailyStreak
import com.anmol.voyage.ui.theme.VoyagePalette
import com.anmol.voyage.ui.theme.readableWidth
import com.anmol.voyage.ui.theme.voyageCardColors
import com.anmol.voyage.ui.theme.voyageCardElevation
import kotlinx.coroutines.delay

/**
 * The Daily tab — iOS's `DailyHubView`. Until the new daily starts it shows
 * [beforeCutover]; then today's three games, behind the account setup screen
 * until the player has an account.
 */
@Composable
fun DailyScreen(hub: DailyHub, account: UserAccount, beforeCutover: @Composable () -> Unit) {
    val hasAccount by account.hasAccount.collectAsState()
    var setupDismissed by rememberSaveable { mutableStateOf(false) }

    LaunchedEffect(hub, hub.requestedGame, hasAccount) {
        if (hub.requestedGame != null && hasAccount) {
            hub.openRequestedGame()
        } else if (hub.presented == null) {
            hub.refresh()
        }
    }
    LaunchedEffect(hub) {
        while (true) {
            delay(60_000 - System.currentTimeMillis() % 60_000)
            hub.tick()
        }
    }

    when {
        !hub.isLive -> beforeCutover()
        !hasAccount && !setupDismissed -> AccountSetupScreen(account, onNotNow = { setupDismissed = true })
        else -> DailyCards(hub, locked = !hasAccount, onSetUp = { setupDismissed = false })
    }
}

@Composable
private fun DailyCards(hub: DailyHub, locked: Boolean, onSetUp: () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(20.dp)
            .readableWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        if (locked) LockedBanner(onSetUp) else DailyPostcardButton(hub, hub.today)
        DailyGame.entries.forEach { game ->
            val state = hub.cardState(game)
            DailyGameCard(
                game = game,
                state = state,
                scoreText = { hub.playable(game)?.scoreText(it).orEmpty() },
                streak = hub.streak(game),
                enabled = !locked && state != DailyCardState.Unavailable,
                onClick = { hub.open(game) },
                modifier = Modifier.alpha(if (locked) 0.5f else 1f),
            )
        }
        Countdown(hub, Modifier.padding(top = 8.dp))
    }
}

@Composable
private fun Countdown(hub: DailyHub, modifier: Modifier = Modifier) {
    var minute by remember { mutableLongStateOf(0L) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(60_000 - System.currentTimeMillis() % 60_000)
            minute++
        }
    }
    val seconds = remember(minute, hub.today) { hub.secondsUntilNewPuzzles() }
    val resources = LocalResources.current
    Row(modifier, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Icon(Icons.Rounded.Schedule, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(16.dp))
        Text(
            text = DailyCountdown.text(
                seconds,
                hoursAndMinutes = { h, m -> resources.getString(R.string.daily_countdown, h, m) },
                minutesOnly = { resources.getString(R.string.daily_countdown_minutes, it) },
            ),
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun LockedBanner(onSetUp: () -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = voyageCardColors(),
        elevation = voyageCardElevation(),
    ) {
        Column(
            modifier = Modifier.padding(16.dp).fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = stringResource(R.string.daily_locked),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
            Button(
                onClick = onSetUp,
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(containerColor = VoyagePalette.buttonColor, contentColor = Color.White),
                modifier = Modifier.fillMaxWidth(),
            ) { Text(stringResource(R.string.account_set_up)) }
        }
    }
}

/**
 * One of today's games on the hub — iOS's `DailyGameCard`: where it stands, the score
 * once done, and its current streak. Started, solved and failed games are outlined
 * ([DailyCardMark]).
 */
@Composable
private fun DailyGameCard(
    game: DailyGame,
    state: DailyCardState,
    scoreText: @Composable (DailyOutcome) -> String,
    streak: DailyStreak,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val isDark = MaterialTheme.colorScheme.surface.luminance() < 0.5f
    val accent = when (state.mark) {
        DailyCardMark.Unmarked -> null
        DailyCardMark.InProgress -> VoyagePalette.dailyInProgress
        DailyCardMark.Solved -> VoyagePalette.dailySolved(isDark)
        DailyCardMark.Failed -> VoyagePalette.dailyFailed
    }
    Card(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier.fillMaxWidth().semantics(mergeDescendants = true) {},
        shape = RoundedCornerShape(16.dp),
        colors = voyageCardColors().copy(disabledContainerColor = MaterialTheme.colorScheme.surface, disabledContentColor = MaterialTheme.colorScheme.onSurface),
        elevation = voyageCardElevation(),
        border = accent?.let { BorderStroke(2.dp, it) },
    ) {
        Row(modifier = Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            DailyGameBadge(game, size = 52.dp)
            Spacer(Modifier.width(16.dp))
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(stringResource(game.nameRes), style = MaterialTheme.typography.titleLarge)
                Text(
                    text = when (state) {
                        DailyCardState.Unavailable -> stringResource(R.string.daily_unavailable)
                        DailyCardState.NotStarted -> stringResource(R.string.daily_not_started)
                        DailyCardState.InProgress -> stringResource(R.string.daily_in_progress)
                        is DailyCardState.Done -> scoreText(state.outcome)
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = accent ?: MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    text = pluralStringResource(R.plurals.daily_streak, streak.current, streak.current),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            val markIcon = when (state.mark) {
                DailyCardMark.Unmarked -> null
                DailyCardMark.InProgress -> Icons.Rounded.PlayCircle
                DailyCardMark.Solved -> Icons.Rounded.CheckCircle
                DailyCardMark.Failed -> Icons.Rounded.Cancel
            }
            when {
                markIcon != null && accent != null -> Icon(markIcon, contentDescription = null, tint = accent)
                state == DailyCardState.Unavailable -> Unit
                else -> Icon(
                    Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}
