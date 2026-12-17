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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import com.anmol.voyage.R
import com.anmol.voyage.daily.DailyHub
import com.anmol.voyage.daily.DailyPostcard
import com.anmol.voyage.data.CountryDataCache
import com.anmol.voyage.ui.country.JourneyArt
import com.anmol.voyage.ui.country.rememberJourneyArt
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
    val art = rememberJourneyArt(code, false) ?: rememberJourneyArt(code, true)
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
        PostcardSheet(DailyPostcard(day, country, place, rows), art) { showing = false }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PostcardSheet(card: DailyPostcard, art: ImageBitmap?, dismiss: () -> Unit) {
    val context = LocalContext.current
    var square by rememberSaveable { mutableStateOf(false) }
    var copied by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val filename = "voyage-${card.day}-${if (square) "square" else "portrait"}.png"
    var bitmap by remember(card, square, art) { mutableStateOf<Bitmap?>(null) }
    var preparing by remember(card, square, art) { mutableStateOf(art != null) }
    LaunchedEffect(card, square, art) {
        if (art != null) {
            bitmap = withContext(Dispatchers.Default) {
                runCatching { drawPostcard(context.assets, card, art.asAndroidBitmap(), square) }.getOrNull()
            }
            preparing = false
        }
    }
    fun failure() = Toast.makeText(context, R.string.postcard_failed, Toast.LENGTH_SHORT).show()
    val save = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("image/png")) { uri ->
        val image = bitmap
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
            Modifier.align(Alignment.CenterHorizontally).widthIn(max = 480.dp).fillMaxWidth()
                .verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(stringResource(R.string.postcard_title), style = MaterialTheme.typography.headlineSmall)
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                FilterChip(!square, { square = false }, { Text(stringResource(R.string.postcard_portrait)) })
                FilterChip(square, { square = true }, { Text(stringResource(R.string.postcard_square)) })
            }
            if (preparing) {
                CircularProgressIndicator()
                return@Column
            }
            val image = bitmap
            if (image != null) {
                Image(image.asImageBitmap(), card.text, Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)))
            } else {
                Text(card.text)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Button(onClick = {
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
                }) { Text(stringResource(R.string.daily_share)) }
                if (image != null) {
                    Button(onClick = { save.launch(filename) }) { Text(stringResource(R.string.postcard_save)) }
                }
            }
            TextButton(onClick = {
                context.getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText("Voyage Daily", card.text))
                copied = true
            }) { Text(stringResource(if (copied) R.string.postcard_copied else R.string.postcard_copy)) }
            Text(stringResource(R.string.postcard_privacy), style = MaterialTheme.typography.bodySmall, textAlign = TextAlign.Center)
        }
    }
}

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
