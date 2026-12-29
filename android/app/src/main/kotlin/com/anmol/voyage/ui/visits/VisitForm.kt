package com.anmol.voyage.ui.visits

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts.PickMultipleVisualMedia
import androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AddPhotoAlternate
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import com.anmol.voyage.R
import com.anmol.voyage.state.VisitDates.Step
import com.anmol.voyage.state.VisitDraft
import com.anmol.voyage.state.VisitPhotos
import com.anmol.voyage.ui.theme.Fold
import com.anmol.voyage.ui.theme.VoyagePalette
import com.anmol.voyage.ui.theme.isDarkSurface
import kotlinx.coroutines.launch

internal val FORM_INSET = 16.dp

private val TILE_SIZE = 76.dp

/**
 * Everything a visit is made of, in the dock's strip and in [VisitEditor] — iOS's
 * `VisitForm`.
 *
 * @param onEdit changes the draft as it is when the change lands, since photos
 *   arrive while the player may be typing.
 */
@Composable
internal fun VisitForm(draft: VisitDraft, onEdit: ((VisitDraft) -> VisitDraft) -> Unit, onSave: () -> Unit) {
    var addingPhotos by remember { mutableStateOf(false) }
    CompositionLocalProvider(LocalContentColor provides MaterialTheme.colorScheme.onSurface) {
        Column(modifier = Modifier.padding(top = 2.dp, bottom = 14.dp)) {
            VisitDatePicker(draft.dates) { change -> onEdit { it.withDates(change) } }
            Fold(open = draft.dates.step != Step.DAYS) { Words(draft, onEdit) }
            Photos(draft, onEdit, addingPhotos, onAddingChange = { addingPhotos = it })
            SaveButton(enabled = draft.dates.from != null && !addingPhotos, onClick = onSave)
        }
    }
}

@Composable
private fun Words(draft: VisitDraft, onEdit: ((VisitDraft) -> VisitDraft) -> Unit) {
    Column(
        modifier = Modifier.padding(horizontal = FORM_INSET).padding(top = 10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Field(draft.title, stringResource(R.string.visit_title), lines = 1..1, displayStyle(19)) { text -> onEdit { it.withTitle(text) } }
        Field(draft.note, stringResource(R.string.visit_note), lines = 2..6) { text -> onEdit { it.withNote(text) } }
    }
}

@Composable
private fun Field(
    value: String,
    placeholder: String,
    lines: IntRange,
    style: TextStyle = textStyle(15),
    onChange: (String) -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    BasicTextField(
        value = value,
        onValueChange = onChange,
        textStyle = style.copy(color = colors.onSurface),
        cursorBrush = SolidColor(VoyagePalette.buttonColor),
        singleLine = lines.last == 1,
        minLines = lines.first,
        maxLines = lines.last,
        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
        modifier = Modifier.fillMaxWidth().semantics { contentDescription = placeholder },
        decorationBox = { field ->
            Box(
                Modifier
                    .background(subtleFill(), RoundedCornerShape(14.dp))
                    .padding(horizontal = 14.dp, vertical = 12.dp),
            ) {
                if (value.isEmpty()) Text(placeholder, style = style, color = colors.onSurfaceVariant)
                field()
            }
        },
    )
}

// region Photos

@Composable
private fun Photos(
    draft: VisitDraft,
    onEdit: ((VisitDraft) -> VisitDraft) -> Unit,
    adding: Boolean,
    onAddingChange: (Boolean) -> Unit,
) {
    val resolver = LocalContext.current.contentResolver
    val scope = rememberCoroutineScope()
    val edit by rememberUpdatedState(onEdit)
    var failed by remember { mutableStateOf(false) }

    val add = { uris: List<Uri> ->
        if (uris.isNotEmpty()) {
            scope.launch {
                onAddingChange(true)
                val names = uris.map { VisitPhotos.shared.add(resolver, it) }
                failed = null in names
                edit { it.withPhotos(names.filterNotNull()) }
                onAddingChange(false)
            }
        }
    }
    val left = draft.photosLeft
    // The multiple picker refuses a limit of one.
    val pickOne = rememberLauncherForActivityResult(PickVisualMedia()) { add(listOfNotNull(it)) }
    val pickSeveral = rememberLauncherForActivityResult(
        remember(left) { PickMultipleVisualMedia(left.coerceAtLeast(2)) },
    ) { add(it) }
    val pick = {
        val images = PickVisualMediaRequest(PickVisualMedia.ImageOnly)
        if (left == 1) pickOne.launch(images) else pickSeveral.launch(images)
    }

    Column(
        modifier = Modifier.padding(horizontal = FORM_INSET).padding(top = 12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            draft.photos.forEachIndexed { index, name ->
                PhotoTile(
                    name = name,
                    isCover = index == 0,
                    onMakeCover = { onEdit { it.withCover(name) } },
                    onRemove = { onEdit { it.withoutPhoto(name) } },
                )
            }
            if (left > 0) AddPhotoTile(adding = adding, onClick = pick)
        }
        if (failed) {
            Text(
                stringResource(R.string.visit_photo_failed),
                style = textStyle(13),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun PhotoTile(name: String, isCover: Boolean, onMakeCover: () -> Unit, onRemove: () -> Unit) {
    val label = stringResource(if (isCover) R.string.visit_cover_photo else R.string.visit_make_cover)
    Box(modifier = Modifier.size(TILE_SIZE).clip(PHOTO_SHAPE)) {
        VisitPhoto(
            name,
            Modifier
                .clickable(role = Role.Button, onClick = onMakeCover)
                .semantics { contentDescription = label },
        )
        if (isCover) {
            Text(
                stringResource(R.string.visit_cover),
                style = textStyle(11, FontWeight.SemiBold),
                color = VoyagePalette.journeyChipContent,
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(5.dp)
                    .background(PHOTO_CHIP, CircleShape)
                    .padding(horizontal = 7.dp, vertical = 2.dp),
            )
        }
        RemovePhotoButton(onClick = onRemove, modifier = Modifier.align(Alignment.TopEnd))
    }
}

@Composable
private fun AddPhotoTile(adding: Boolean, onClick: () -> Unit) {
    val label = stringResource(R.string.visit_add_photos)
    Box(
        modifier = Modifier
            .size(TILE_SIZE)
            .clip(PHOTO_SHAPE)
            .background(subtleFill())
            .clickable(enabled = !adding, role = Role.Button, onClick = onClick)
            .semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) {
        if (adding) {
            CircularProgressIndicator(modifier = Modifier.size(22.dp), strokeWidth = 2.dp)
        } else {
            Icon(Icons.Rounded.AddPhotoAlternate, contentDescription = null, tint = VoyagePalette.buttonColor)
        }
    }
}

@Composable
private fun RemovePhotoButton(onClick: () -> Unit, modifier: Modifier) {
    val label = stringResource(R.string.visit_remove_photo)
    Box(
        modifier = modifier
            .size(32.dp)
            .clickable(role = Role.Button, onClick = onClick)
            .semantics { contentDescription = label }
            .padding(5.dp)
            .background(PHOTO_CHIP, CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            Icons.Rounded.Close,
            contentDescription = null,
            tint = VoyagePalette.journeyChipContent,
            modifier = Modifier.size(13.dp),
        )
    }
}

// endregion

@Composable
private fun SaveButton(enabled: Boolean, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .padding(horizontal = FORM_INSET)
            .padding(top = 14.dp)
            .alpha(if (enabled) 1f else 0.45f)
            .fillMaxWidth()
            .height(48.dp)
            .clip(CircleShape)
            .background(VoyagePalette.buttonColor)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            stringResource(R.string.visit_save),
            style = textStyle(16, FontWeight.SemiBold),
            color = VoyagePalette.textPrimaryLight,
        )
    }
}

private val PHOTO_SHAPE = RoundedCornerShape(14.dp)

internal val PHOTO_CHIP = VoyagePalette.postcardShade.copy(alpha = 0.55f)

@Composable
internal fun subtleFill(): Color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.1f)

/** The accent as text, dark enough to read by day. */
@Composable
internal fun visitAccent(): Color = VoyagePalette.postcardAccent(isDarkSurface())
