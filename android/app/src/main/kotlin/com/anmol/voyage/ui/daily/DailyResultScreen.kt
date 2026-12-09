package com.anmol.voyage.ui.daily

import android.content.Intent
import androidx.activity.compose.BackHandler
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.EaseInOut
import androidx.compose.animation.core.EaseOut
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.anmol.voyage.R
import com.anmol.voyage.daily.DailyGameSession
import com.anmol.voyage.daily.DailyHub
import com.anmol.voyage.daily.DailyOutcome
import com.anmol.voyage.daily.DailyStats
import com.anmol.voyage.daily.DailyWorldStats
import com.anmol.voyage.ui.theme.LocalVoyageFonts
import com.anmol.voyage.ui.theme.VoyagePalette
import com.anmol.voyage.ui.theme.readableWidth
import com.anmol.voyage.ui.theme.rememberReduceMotion
import com.anmol.voyage.ui.theme.voyageCardColors
import com.anmol.voyage.ui.theme.voyageCardElevation
import java.text.NumberFormat
import kotlinx.coroutines.delay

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
                val headline = session.game.headline(session.puzzle)
                if (headline != null) {
                    Text(
                        text = headline,
                        style = MaterialTheme.typography.titleLarge,
                        fontSize = 19.sp,
                        fontWeight = FontWeight.Medium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                    )
                } else {
                    Text(stringResource(session.id.nameRes), style = MaterialTheme.typography.headlineMedium)
                }
                val score = session.game.scoreText(outcome)
                val detail = session.game.detail(session.progress)
                val answer = session.game.answer(session.puzzle)
                if (session.game.leadsWithAnswer && answer != null) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                        modifier = Modifier.padding(top = 18.dp),
                    ) {
                        Text(
                            text = answer,
                            style = MaterialTheme.typography.displaySmall,
                            fontSize = 34.sp,
                            fontWeight = FontWeight.SemiBold,
                            textAlign = TextAlign.Center,
                        )
                        ReadMore(session.game.readMore(session.puzzle))
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        val style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold)
                        Text(text = score, style = style, color = VoyagePalette.buttonColor)
                        detail?.let {
                            Text(text = "·\u00A0$it", style = style, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                } else {
                    Text(
                        text = score,
                        style = MaterialTheme.typography.headlineSmall.copy(fontFamily = LocalVoyageFonts.current.text),
                        fontWeight = FontWeight.Bold,
                        color = VoyagePalette.buttonColor,
                    )
                    detail?.let { ResultDetail(it) }
                    answer?.let {
                        Text(text = it, style = MaterialTheme.typography.headlineSmall, textAlign = TextAlign.Center)
                    }
                    ReadMore(session.game.readMore(session.puzzle))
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

@Composable
private fun ResultDetail(text: String) {
    Text(text = text, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

@Composable
private fun ReadMore(source: String?) {
    source ?: return
    val uriHandler = LocalUriHandler.current
    Text(
        text = stringResource(R.string.daily_read_more),
        style = MaterialTheme.typography.bodySmall,
        textDecoration = TextDecoration.Underline,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.clickable(role = Role.Button) { uriHandler.openUri(source) },
    )
}

/**
 * The day's histogram, the player's rank, and players with the solve rate. The
 * bars grow in, then the player's turns the accent colour ([DailyStats.HistogramMotion]).
 */
@Composable
private fun WorldStats(stats: DailyWorldStats, outcome: DailyOutcome, labels: List<String>) {
    val bucket = DailyStats.bucket(outcome, stats.bucketFloors)
    val largest = maxOf(stats.histogram.maxOrNull() ?: 0, 1)
    val isDark = MaterialTheme.colorScheme.surface.luminance() < 0.5f
    val numbers = NumberFormat.getIntegerInstance()
    val reduceMotion = rememberReduceMotion()
    var grown by remember { mutableStateOf(reduceMotion) }
    var highlighted by remember { mutableStateOf(reduceMotion) }
    LaunchedEffect(Unit) {
        grown = true
        if (!reduceMotion) delay(DailyStats.HistogramMotion.highlightDelayMillis(stats.histogram.size).toLong())
        highlighted = true
    }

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
                    val growth by animateFloatAsState(
                        targetValue = if (grown) 1f else 0f,
                        animationSpec = tween(
                            durationMillis = DailyStats.HistogramMotion.GROW_MILLIS,
                            delayMillis = DailyStats.HistogramMotion.STAGGER_MILLIS * index,
                            easing = EaseOut,
                        ),
                        label = "bar growth",
                    )
                    val barColor by animateColorAsState(
                        targetValue = if (isMine && highlighted) VoyagePalette.buttonColor else VoyagePalette.track(isDark),
                        animationSpec = tween(DailyStats.HistogramMotion.HIGHLIGHT_MILLIS, easing = EaseInOut),
                        label = "bar colour",
                    )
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
                                    .width(maxOf(maxWidth * (count.toFloat() / largest), 4.dp) * growth)
                                    .height(18.dp)
                                    .background(barColor, RoundedCornerShape(4.dp)),
                            )
                        }
                        Text(
                            text = numbers.format(count),
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = if (isMine && highlighted) FontWeight.Bold else FontWeight.Normal,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.End,
                            modifier = Modifier.widthIn(min = 36.dp),
                        )
                    }
                }
            }
            DailyStats.betterThan(stats.histogram, bucket)?.let {
                Text(stringResource(R.string.daily_better_than, it), style = MaterialTheme.typography.titleMedium)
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
