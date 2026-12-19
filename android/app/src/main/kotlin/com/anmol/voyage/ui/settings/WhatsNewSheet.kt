package com.anmol.voyage.ui.settings

import android.graphics.BitmapFactory
import android.media.MediaPlayer
import android.view.SurfaceHolder
import android.view.SurfaceView
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Route
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.anmol.voyage.R
import com.anmol.voyage.WhatsNew
import com.anmol.voyage.ui.theme.VoyagePalette
import com.anmol.voyage.ui.theme.rememberReduceMotion
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun WhatsNewSheet(news: WhatsNew, dark: Boolean, dismiss: () -> Unit) {
    val context = LocalContext.current
    val colors = MaterialTheme.colorScheme
    val accent = if (dark) VoyagePalette.buttonColor else VoyagePalette.postcardAccent
    ModalBottomSheet(
        onDismissRequest = dismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = VoyagePalette.pageBackground(dark),
        contentColor = colors.onSurface,
    ) {
        LaunchedEffect(news) { news.markSeen(context) }
        Column(
            Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 23.dp).padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp),
        ) {
            Column {
                NewsHeading(stringResource(R.string.whats_new), 36)
                Text(stringResource(R.string.news_version, news.version), color = colors.onSurfaceVariant, style = MaterialTheme.typography.labelLarge)
            }
            if (news.features.firstOrNull()?.applies == true) news.media?.let { NewsMedia(it) }
            news.features.forEachIndexed { index, item ->
                if (item.applies) {
                    Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                        if (index != 0) {
                            val icon = when (item.icon) {
                                "route" -> Icons.Rounded.Route
                                "reveal" -> Icons.Rounded.Visibility
                                else -> Icons.Rounded.AutoAwesome
                            }
                            Icon(icon, null, Modifier.size(42.dp).background(colors.surface, RoundedCornerShape(14.dp)).padding(9.dp), tint = accent)
                        }
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            NewsHeading(item.title.orEmpty(), if (index == 0) 27 else 22)
                            Text(item.body, color = colors.onSurfaceVariant, fontSize = 15.sp, lineHeight = 21.sp)
                        }
                    }
                }
            }
            val fixes = news.fixes.filter { it.applies }
            if (fixes.isNotEmpty()) {
                HorizontalDivider()
                Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    val label = if (news.features.any { it.applies }) R.string.news_also else R.string.news_fixes
                    Text(stringResource(label), color = accent, style = MaterialTheme.typography.labelLarge)
                    Text(fixes.joinToString(" ") { it.body }, color = colors.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
                }
            }
        }
    }
}

@Composable
private fun NewsHeading(text: String, size: Int) {
    Text(text, Modifier.semantics { heading() }, style = MaterialTheme.typography.headlineMedium,
        fontSize = size.sp, lineHeight = (size + 4).sp)
}

@Composable
private fun NewsMedia(media: WhatsNew.Media) {
    val assets = LocalContext.current.assets
    val poster by produceState<androidx.compose.ui.graphics.ImageBitmap?>(null, media) {
        value = withContext(Dispatchers.IO) {
            runCatching {
                assets.open("whats-new/${media.poster}").use { BitmapFactory.decodeStream(it)?.asImageBitmap() }
            }.getOrNull()
        }
    }
    val image = poster ?: return
    Box(Modifier.fillMaxWidth().aspectRatio(image.width.toFloat() / image.height).clip(RoundedCornerShape(20.dp))) {
        Image(image, media.alt, Modifier.fillMaxSize())
        if (media.video != null && !rememberReduceMotion()) {
            var active by remember { mutableStateOf(false) }
            LifecycleResumeEffect(Unit) {
                active = true
                onPauseOrDispose { active = false }
            }
            if (active) AndroidView(
                modifier = Modifier.fillMaxSize(),
                factory = { context ->
                    SurfaceView(context).apply {
                        holder.addCallback(object : SurfaceHolder.Callback {
                            private var player: MediaPlayer? = null
                            override fun surfaceCreated(holder: SurfaceHolder) {
                                player = MediaPlayer()
                                runCatching {
                                    player?.apply {
                                        assets.openFd("whats-new/${media.video}").use { setDataSource(it) }
                                        setDisplay(holder)
                                        setVolume(0f, 0f)
                                        setOnPreparedListener { it.start() }
                                        setOnCompletionListener { active = false }
                                        setOnErrorListener { _, _, _ -> active = false; true }
                                        prepareAsync()
                                    }
                                }.onFailure { active = false }
                            }
                            override fun surfaceChanged(holder: SurfaceHolder, format: Int, width: Int, height: Int) = Unit
                            override fun surfaceDestroyed(holder: SurfaceHolder) {
                                player?.release()
                                player = null
                            }
                        })
                    }
                },
            )
        }
    }
}
