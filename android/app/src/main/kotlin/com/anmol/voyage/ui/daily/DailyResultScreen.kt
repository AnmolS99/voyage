package com.anmol.voyage.ui.daily

import android.content.Intent
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.anmol.voyage.R
import com.anmol.voyage.daily.DailyGameSession
import com.anmol.voyage.daily.DailyHub
import com.anmol.voyage.daily.DailyOutcome
import com.anmol.voyage.daily.DailyStats
import com.anmol.voyage.daily.DailyWorldStats
import com.anmol.voyage.ui.theme.LocalVoyageFonts
import com.anmol.voyage.ui.theme.VoyagePalette
import com.anmol.voyage.ui.theme.readableWidth
import com.anmol.voyage.ui.theme.voyageCardColors
import com.anmol.voyage.ui.theme.voyageCardElevation
import java.text.NumberFormat

/** A game opened from the hub, full screen: the game itself, then its result — iOS's `DailyGameScreen`. */
@Composable
fun DailyGameScreen(hub: DailyHub, session: DailyGameSession) {
    BackHandler(onBack = hub::close)
    val outcome = session.outcome
    if (outcome == null) {
        session.game.Play(session.puzzle, session)
    } else {
        DailyResultScreen(session, outcome, onDone = hub::close)
    }
}

/**
 * Every daily game ends here — iOS's `DailyResultView`: the player's result, then
 * how the world did, shown only once the stats arrive (never an error), and a
 * spoiler-free share.
 */
@Composable
private fun DailyResultScreen(session: DailyGameSession, outcome: DailyOutcome, onDone: () -> Unit) {
    val context = LocalContext.current
    val shareText = stringResource(
        R.string.daily_share_text,
        stringResource(session.id.nameRes),
        session.day,
        session.game.shareSummary(outcome, session.puzzle, session.progress),
    )
    Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .safeDrawingPadding()
                .verticalScroll(rememberScrollState())
                .padding(24.dp)
                .readableWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(24.dp),
        ) {
            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.CenterEnd) {
                TextButton(onClick = onDone) {
                    Text(stringResource(R.string.daily_done), fontWeight = FontWeight.SemiBold, color = VoyagePalette.buttonColor)
                }
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                DailyGameBadge(session.id)
                Text(stringResource(session.id.nameRes), style = MaterialTheme.typography.headlineMedium)
                Text(
                    text = session.game.scoreText(outcome),
                    style = MaterialTheme.typography.headlineSmall.copy(fontFamily = LocalVoyageFonts.current.text),
                    fontWeight = FontWeight.Bold,
                    color = VoyagePalette.buttonColor,
                )
                session.game.detail(session.progress)?.let {
                    Text(text = it, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                session.game.answer(session.puzzle)?.let {
                    Text(text = it, style = MaterialTheme.typography.headlineSmall, textAlign = TextAlign.Center)
                }
                session.game.readMore(session.puzzle)?.let { source ->
                    val uriHandler = LocalUriHandler.current
                    TextButton(onClick = { uriHandler.openUri(source) }) {
                        Icon(Icons.AutoMirrored.Rounded.OpenInNew, contentDescription = null, tint = VoyagePalette.buttonColor, modifier = Modifier.size(18.dp))
                        Text(
                            stringResource(R.string.daily_read_more),
                            fontWeight = FontWeight.SemiBold,
                            color = VoyagePalette.buttonColor,
                            modifier = Modifier.padding(start = 6.dp),
                        )
                    }
                }
            }
            when (val stats = session.stats) {
                is DailyGameSession.StatsState.Loaded -> WorldStats(stats.stats, outcome, session.game.bucketLabels(stats.stats.bucketFloors))
                DailyGameSession.StatsState.Loading -> CircularProgressIndicator(color = VoyagePalette.buttonColor)
                DailyGameSession.StatsState.Unavailable -> Unit
            }
            Button(
                onClick = {
                    val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, shareText)
                    context.startActivity(Intent.createChooser(send, null))
                },
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(containerColor = VoyagePalette.buttonColor, contentColor = Color.White),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Icon(Icons.Rounded.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                Text(stringResource(R.string.daily_share), modifier = Modifier.padding(start = 8.dp, top = 6.dp, bottom = 6.dp))
            }
        }
    }
}

/** The day's histogram with the player's bar highlighted, the percentile line, and players with the solve rate. */
@Composable
private fun WorldStats(stats: DailyWorldStats, outcome: DailyOutcome, labels: List<String>) {
    val bucket = DailyStats.bucket(outcome, stats.bucketFloors)
    val largest = maxOf(stats.histogram.maxOrNull() ?: 0, 1)
    val isDark = MaterialTheme.colorScheme.surface.luminance() < 0.5f
    val numbers = NumberFormat.getIntegerInstance()

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = voyageCardColors(),
        elevation = voyageCardElevation(),
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                labels.zip(stats.histogram).forEachIndexed { index, (label, count) ->
                    val isMine = index == bucket
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.semantics(mergeDescendants = true) {},
                    ) {
                        Text(
                            text = label,
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.End,
                            modifier = Modifier.width(56.dp),
                        )
                        BoxWithConstraints(Modifier.weight(1f).height(18.dp)) {
                            Box(
                                Modifier
                                    .width(maxOf(maxWidth * (count.toFloat() / largest), 4.dp))
                                    .height(18.dp)
                                    .background(
                                        if (isMine) VoyagePalette.buttonColor else VoyagePalette.track(isDark),
                                        RoundedCornerShape(4.dp),
                                    ),
                            )
                        }
                        Text(
                            text = numbers.format(count),
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = if (isMine) FontWeight.Bold else FontWeight.Normal,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.End,
                            modifier = Modifier.widthIn(min = 36.dp),
                        )
                    }
                }
            }
            DailyStats.percentile(stats.histogram, bucket)?.let {
                Text(stringResource(R.string.daily_percentile, it), style = MaterialTheme.typography.titleMedium)
            }
            DailyStats.solveRate(stats.players, stats.solved)?.let {
                Text(
                    text = stringResource(R.string.daily_players, numbers.format(stats.players), it),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}
