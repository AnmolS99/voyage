package com.anmol.voyage.ui.daily

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconToggleButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import androidx.core.content.FileProvider
import com.anmol.voyage.R
import com.anmol.voyage.daily.DailyHub
import com.anmol.voyage.daily.DailyPostcard
import com.anmol.voyage.data.CountryDataCache
import com.anmol.voyage.ui.country.JourneyArt
import com.anmol.voyage.ui.theme.VoyagePalette
import java.io.File
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
internal fun DailyPostcardButton(hub: DailyHub, day: String) {
    val results = DailyPostcard.earned(day, hub.store) ?: return
    val assets = LocalContext.current.assets
    val code = remember(day, assets) { DailyPostcard.destination(day, JourneyArt.codes(assets)) } ?: return
    val country = CountryDataCache.shared.countryWithIsoCode(code)?.name ?: return
    val place = JourneyArt.place(assets, code) ?: return
    val art = remember(assets, code) { JourneyArt.loadEither(assets, code, isDark = false) }
    var showing by rememberSaveable(day) { mutableStateOf(false) }
    Surface(
        onClick = { showing = true },
        color = VoyagePalette.backgroundLightBottom,
        contentColor = VoyagePalette.textPrimaryLight,
        shape = RoundedCornerShape(18.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            if (art != null) {
                Image(art, null, Modifier.rotate(-6f).size(58.dp, 44.dp).border(3.dp, Color.White), contentScale = ContentScale.Crop)
            }
            Column(Modifier.weight(1f)) {
                Text(stringResource(R.string.postcard_earned), color = VoyagePalette.postcardAccent, style = MaterialTheme.typography.labelMedium)
                Text(stringResource(R.string.postcard_preview), style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold)
            }
            Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null)
        }
    }
    if (showing) {
        val rows = results.map { result ->
            val game = hub.playable(result.game) ?: return
            DailyPostcard.Row(
                stringResource(result.game.nameRes), game.scoreText(result.outcome),
                if (result.streak > 0) stringResource(R.string.postcard_streak, result.streak) else stringResource(R.string.postcard_no_streak),
            )
        }
        PostcardSheet(DailyPostcard(day, country, place, rows), code) { showing = false }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PostcardSheet(card: DailyPostcard, code: String, dismiss: () -> Unit) {
    val context = LocalContext.current
    var copied by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val isDarkTheme = MaterialTheme.colorScheme.surface.luminance() < 0.5f
    var isDarkCard by rememberSaveable { mutableStateOf(isDarkTheme) }
    var render by remember(card) { mutableStateOf<PostcardRender?>(null) }
    var preparing by remember(card) { mutableStateOf(true) }
    LaunchedEffect(card, isDarkCard) {
        val next = withContext(Dispatchers.Default) {
            runCatching {
                JourneyArt.loadEither(context.assets, code, isDarkCard)?.let {
                    PostcardRender(drawPostcard(context.assets, card, it.asAndroidBitmap(), isDarkCard), isDarkCard)
                }
            }.getOrNull()
        }
        render = next ?: render
        preparing = false
    }
    val filename = "voyage-${card.day}-portrait${if (render?.isDark == true) "-dark" else ""}.png"
    fun failure() = Toast.makeText(context, R.string.postcard_failed, Toast.LENGTH_SHORT).show()
    val save = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("image/png")) { uri ->
        val image = render?.image
        if (uri != null && image != null) scope.launch {
            val saved = withContext(Dispatchers.IO) {
                runCatching {
                    context.contentResolver.openOutputStream(uri)?.use { image.compress(Bitmap.CompressFormat.PNG, 100, it) }
                }.getOrNull()
            }
            if (saved != true) failure()
        }
    }
    ModalBottomSheet(onDismissRequest = dismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(
            Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).wrapContentWidth().widthIn(max = 480.dp).fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(stringResource(R.string.postcard_title), style = MaterialTheme.typography.headlineSmall)
            if (preparing) {
                CircularProgressIndicator()
                return@Column
            }
            val image = render?.image
            if (image != null) {
                val page = with(LocalDensity.current) { LocalWindowInfo.current.containerSize.height.toDp() }
                FloatingPostcard(image, card.imageDescription, Modifier.zIndex(1f).padding(vertical = 8.dp).heightIn(max = page * 0.55f))
            } else {
                Text(card.text)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                if (image != null) {
                    FilledTonalIconToggleButton(checked = isDarkCard, onCheckedChange = { isDarkCard = it }) {
                        Icon(
                            if (isDarkCard) Icons.Rounded.LightMode else Icons.Rounded.DarkMode,
                            stringResource(R.string.postcard_dark),
                        )
                    }
                }
                FilledIconButton(onClick = {
                    scope.launch {
                        try {
                            val intent = if (image != null) imageIntent(context, image, filename)
                            else Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, card.text)
                            context.startActivity(Intent.createChooser(intent, null))
                        } catch (cancelled: CancellationException) {
                            throw cancelled
                        } catch (_: Exception) {
                            failure()
                        }
                    }
                }) { Icon(Icons.Rounded.Share, stringResource(R.string.daily_share)) }
                if (image != null) {
                    FilledIconButton(onClick = { save.launch(filename) }) {
                        Icon(Icons.Rounded.Download, stringResource(R.string.postcard_save))
                    }
                }
                FilledTonalButton(onClick = {
                    context.getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText("Voyage Daily", card.text))
                    copied = true
                }) { Text(stringResource(if (copied) R.string.postcard_copied else R.string.postcard_copy)) }
            }
        }
    }
}

private class PostcardRender(val image: Bitmap, val isDark: Boolean)

private suspend fun imageIntent(context: Context, image: Bitmap, filename: String): Intent = withContext(Dispatchers.IO) {
    val directory = File(context.cacheDir, "postcards").apply { mkdirs() }
    val file = File(directory, filename)
    file.outputStream().use { check(image.compress(Bitmap.CompressFormat.PNG, 100, it)) }
    val uri = FileProvider.getUriForFile(context, "${context.packageName}.postcards", file)
    Intent(Intent.ACTION_SEND).apply {
        type = "image/png"
        putExtra(Intent.EXTRA_STREAM, uri)
        clipData = ClipData.newUri(context.contentResolver, filename, uri)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
}
