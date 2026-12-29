package com.anmol.voyage.ui.visits

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts.PickMultipleVisualMedia
import androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.util.lerp
import com.anmol.voyage.R
import com.anmol.voyage.state.VisitDate
import com.anmol.voyage.state.VisitDates
import com.anmol.voyage.state.VisitDates.End
import com.anmol.voyage.state.VisitDraft
import com.anmol.voyage.state.VisitPhotos
import com.anmol.voyage.ui.theme.VoyagePalette
import com.anmol.voyage.ui.theme.isDarkSurface
import com.anmol.voyage.ui.theme.morph
import com.anmol.voyage.ui.theme.rememberReduceMotion
import kotlin.math.roundToInt
import kotlinx.coroutines.launch

/**
 * Everything a visit is made of: the dates first, then photos and words. In the
 * dock and in [VisitEditor] — iOS's `VisitForm`.
 *
 * @param onEdit changes the draft as it is when the change lands, since photos
 *   arrive while the player may be typing.
 */
@Composable
internal fun VisitForm(
    draft: VisitDraft,
    onEdit: ((VisitDraft) -> VisitDraft) -> Unit,
    maxHeight: Dp,
    onClose: () -> Unit,
    onSave: () -> Unit,
    onDelete: (() -> Unit)? = null,
) {
    var showsMemories by rememberSaveable { mutableStateOf(false) }
    val focus = LocalFocusManager.current
    val photos = rememberPhotoPicking(draft.photosLeft, onEdit)
    val reduceMotion = rememberReduceMotion()
    val back = {
        focus.clearFocus()
        showsMemories = false
    }

    BackHandler(enabled = showsMemories, onBack = back)
    Column {
        // Outside the scrolling part, so saving is in reach with the keyboard up.
        Header(draft, showsMemories, canSave = !photos.isAdding, onClose = if (showsMemories) back else onClose, onSave = onSave)
        AnimatedContent(
            targetState = showsMemories,
            transitionSpec = {
                fadeIn(tween(200, delayMillis = 80)) togetherWith fadeOut(tween(120)) using
                    SizeTransform(clip = false) { _, _ -> morph(true, reduceMotion) }
            },
            modifier = Modifier.heightIn(max = (maxHeight - HEADER_HEIGHT).coerceAtLeast(0.dp)).verticalScroll(rememberScrollState()),
            label = "visit form",
        ) { memories ->
            if (memories) {
                Memories(draft, onEdit, photos)
            } else {
                Dates(draft, onEdit, onShowMemories = { showsMemories = true }, onDelete = onDelete)
            }
        }
    }
}

@Composable
private fun Header(draft: VisitDraft, showsMemories: Boolean, canSave: Boolean, onClose: () -> Unit, onSave: () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().height(HEADER_HEIGHT).padding(start = INSET, top = INSET, end = INSET),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        RoundButton(
            icon = if (showsMemories) Icons.AutoMirrored.Rounded.ArrowBack else Icons.Rounded.Close,
            label = stringResource(if (showsMemories) R.string.visit_back else R.string.close),
            onClick = onClose,
        )
        AnimatedContent(
            targetState = showsMemories,
            transitionSpec = { fadeIn() togetherWith fadeOut() using null },
            contentAlignment = Alignment.Center,
            modifier = Modifier.weight(1f),
            label = "visit form title",
        ) { memories ->
            Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                if (memories) {
                    Text(
                        VisitDate.period(draft.dates.from, draft.dates.to),
                        style = textStyle(16, FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                } else {
                    VisitQuestion(draft.country)
                }
            }
        }
        RoundButton(
            icon = Icons.Rounded.Check,
            label = stringResource(R.string.visit_save),
            onClick = onSave,
            enabled = canSave,
            fill = VoyagePalette.buttonColor,
            tint = Color.White,
        )
    }
}

@Composable
internal fun RoundButton(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    fill: Color = subtleFill(),
    tint: Color = MaterialTheme.colorScheme.onSurface,
) {
    Box(
        modifier = modifier
            .size(44.dp)
            .alpha(if (enabled) 1f else 0.45f)
            .clip(CircleShape)
            .background(fill)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) { Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(22.dp)) }
}

// region Dates

@Composable
private fun Dates(
    draft: VisitDraft,
    onEdit: ((VisitDraft) -> VisitDraft) -> Unit,
    onShowMemories: () -> Unit,
    onDelete: (() -> Unit)?,
) {
    val onChange = { change: (VisitDates) -> VisitDates -> onEdit { it.withDates(change) } }
    val hasMemories = draft.title.isNotEmpty() || draft.note.isNotEmpty() || draft.photos.isNotEmpty()
    Column(modifier = Modifier.padding(top = 14.dp, bottom = INSET), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Readouts(draft.dates, onChange, Modifier.padding(horizontal = INSET + 4.dp))
        VisitDial(draft.dates, onChange)
        PrecisionPicker(draft.dates, onChange, Modifier.padding(horizontal = INSET))
        WideButton(
            text = stringResource(if (hasMemories) R.string.visit_memories else R.string.visit_add_memories),
            color = MaterialTheme.colorScheme.onSurface,
            fill = subtleFill(),
            onClick = onShowMemories,
        )
        if (onDelete != null) {
            WideButton(stringResource(R.string.visit_delete), VoyagePalette.challengeWrong, Color.Transparent, onDelete)
        }
    }
}

@Composable
private fun WideButton(text: String, color: Color, fill: Color, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .padding(horizontal = INSET)
            .fillMaxWidth()
            .height(50.dp)
            .clip(CircleShape)
            .background(fill)
            .clickable(role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { Text(text, style = textStyle(16, FontWeight.SemiBold), color = color, maxLines = 1) }
}

/** From and To in large type; the one the dial turns is the largest. */
@Composable
private fun Readouts(dates: VisitDates, onChange: ((VisitDates) -> VisitDates) -> Unit, modifier: Modifier) {
    val reduceMotion = rememberReduceMotion()
    val onTo by animateFloatAsState(if (dates.end == End.TO) 1f else 0f, morph(true, reduceMotion))
    BoxWithConstraints(modifier = modifier.fillMaxWidth().height(104.dp)) {
        val fromWidth = maxWidth * lerp(WIDE_SHARE, 1 - WIDE_SHARE, onTo)
        Readout(End.FROM, dates, growth = 1 - onTo, onChange, Modifier.width(fromWidth))
        Box(modifier = Modifier.offset(x = fromWidth).width(maxWidth - fromWidth)) {
            Readout(End.TO, dates, growth = onTo, onChange, Modifier.fillMaxWidth())
            if (dates.end == End.TO) {
                val label = stringResource(R.string.visit_remove_end)
                Box(
                    modifier = Modifier
                        .offset(x = 24.dp, y = (-8).dp)
                        .size(44.dp)
                        .clip(CircleShape)
                        .clickable(role = Role.Button) { onChange(VisitDates::clearEnd) }
                        .semantics { contentDescription = label },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        Icons.Rounded.Close,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(17.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun Readout(
    end: End,
    dates: VisitDates,
    growth: Float,
    onChange: ((VisitDates) -> VisitDates) -> Unit,
    modifier: Modifier,
) {
    val colors = MaterialTheme.colorScheme
    val date = if (end == End.FROM) dates.from else dates.to
    val isActive = dates.end == end
    val name = stringResource(if (end == End.FROM) R.string.visit_from else R.string.visit_to)
    val optional = stringResource(R.string.visit_optional)
    val caption = when {
        date == null -> optional
        date.precision > 1 -> date.year.toString()
        end == End.FROM && dates.to == null -> stringResource(R.string.visit_year_is_enough)
        else -> ""
    }
    val focus = { onChange { it.focus(end) } }
    val largest = with(LocalDensity.current) { 58.dp.toSp() }
    val smallest = with(LocalDensity.current) { 28.dp.toSp() }
    Column(
        modifier = modifier
            .fillMaxHeight()
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = focus)
            .clearAndSetSemantics {
                contentDescription = name
                stateDescription = date?.label(longMonth = true) ?: optional
                selected = isActive
                role = Role.Button
                onClick {
                    focus()
                    true
                }
            },
        verticalArrangement = Arrangement.Bottom,
    ) {
        Text(name, style = textStyle(14, FontWeight.SemiBold), color = if (isActive) visitAccent() else colors.onSurfaceVariant)
        BasicText(
            text = date?.shortLabel() ?: stringResource(R.string.visit_prompt_action),
            style = textStyle(58, FontWeight.Bold).copy(
                color = colors.onSurface,
                letterSpacing = (-0.045).em,
                fontFeatureSettings = "tnum",
            ),
            maxLines = 1,
            softWrap = false,
            autoSize = TextAutoSize.StepBased(minFontSize = smallest, maxFontSize = largest),
            modifier = Modifier
                .padding(end = 6.dp)
                .layout { measurable, constraints ->
                    val scale = lerp(SMALL_SCALE, 1f, growth)
                    val height = 58.dp.roundToPx()
                    val placeable = measurable.measure(
                        Constraints(maxWidth = (constraints.maxWidth / scale).roundToInt(), maxHeight = (height * 1.4f).roundToInt()),
                    )
                    layout(constraints.maxWidth, height) {
                        placeable.placeWithLayer(0, height - placeable.height + ((placeable.height - height) / 2)) {
                            scaleX = scale
                            scaleY = scale
                            transformOrigin = TransformOrigin(0f, 0.86f)
                            alpha = lerp(0.75f, 1f, growth)
                        }
                    }
                },
        )
        Text(caption, style = textStyle(15), color = colors.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/** How exact the dates are, which is how far the dial is zoomed in. */
@Composable
private fun PrecisionPicker(dates: VisitDates, onChange: ((VisitDates) -> VisitDates) -> Unit, modifier: Modifier) {
    val place by animateFloatAsState(dates.precision - 1f, morph(true, rememberReduceMotion()))
    val thumb = if (isDarkSurface()) Color.White.copy(alpha = 0.2f) else MaterialTheme.colorScheme.surface
    val names = listOf(R.string.visit_year, R.string.visit_month, R.string.visit_day)
    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(44.dp)
            .background(subtleFill(), CircleShape)
            .padding(3.dp)
            .drawBehind {
                val width = size.width / names.size
                drawRoundRect(thumb, Offset(width * place, 0f), Size(width, size.height), CornerRadius(size.height / 2))
            }
            .selectableGroup(),
    ) {
        names.forEachIndexed { index, name ->
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .clip(CircleShape)
                    .selectable(dates.precision == index + 1, role = Role.RadioButton) { onChange { it.zoom(index + 1) } },
                contentAlignment = Alignment.Center,
            ) {
                Text(stringResource(name), style = textStyle(15, FontWeight.SemiBold), color = MaterialTheme.colorScheme.onSurface)
            }
        }
    }
}

// endregion

// region Photos and words

@Composable
private fun Memories(draft: VisitDraft, onEdit: ((VisitDraft) -> VisitDraft) -> Unit, photos: PhotoPicking) {
    Column(modifier = Modifier.padding(start = INSET, top = 14.dp, end = INSET, bottom = 24.dp)) {
        Row(modifier = Modifier.height(226.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Tile(0, draft, onEdit, photos, RoundedCornerShape(28.dp, 20.dp, 20.dp, 28.dp), Modifier.weight(2f).fillMaxHeight())
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                for (index in 1..2) {
                    Tile(index, draft, onEdit, photos, RoundedCornerShape(20.dp), Modifier.weight(1f).fillMaxWidth())
                }
            }
        }
        if (photos.failed) {
            Text(
                stringResource(R.string.visit_photo_failed),
                style = textStyle(13),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(start = 6.dp, top = 8.dp),
            )
        }
        Field(draft.title, stringResource(R.string.visit_title), displayStyle(30), maxLines = 1, Modifier.padding(6.dp, 14.dp, 6.dp, 0.dp)) { text ->
            onEdit { it.withTitle(text) }
        }
        Field(draft.note, stringResource(R.string.visit_note), textStyle(16), maxLines = 5, Modifier.padding(6.dp, 8.dp, 6.dp, 0.dp)) { text ->
            onEdit { it.withNote(text) }
        }
    }
}

@Composable
private fun Field(value: String, placeholder: String, style: TextStyle, maxLines: Int, modifier: Modifier, onChange: (String) -> Unit) {
    val colors = MaterialTheme.colorScheme
    BasicTextField(
        value = value,
        onValueChange = onChange,
        textStyle = style.copy(color = colors.onSurface),
        cursorBrush = SolidColor(VoyagePalette.buttonColor),
        singleLine = maxLines == 1,
        maxLines = maxLines,
        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
        modifier = modifier.fillMaxWidth().semantics { contentDescription = placeholder },
        decorationBox = { field ->
            Box {
                if (value.isEmpty()) Text(placeholder, style = style, color = colors.onSurfaceVariant.copy(alpha = 0.7f))
                field()
            }
        },
    )
}

private class PhotoPicking(val isAdding: Boolean, val failed: Boolean, val pick: () -> Unit)

@Composable
private fun rememberPhotoPicking(left: Int, onEdit: ((VisitDraft) -> VisitDraft) -> Unit): PhotoPicking {
    val resolver = LocalContext.current.contentResolver
    val scope = rememberCoroutineScope()
    val edit by rememberUpdatedState(onEdit)
    var isAdding by remember { mutableStateOf(false) }
    var failed by remember { mutableStateOf(false) }
    val add = { uris: List<Uri> ->
        if (uris.isNotEmpty()) {
            scope.launch {
                isAdding = true
                val names = uris.map { VisitPhotos.shared.add(resolver, it) }
                failed = null in names
                edit { it.withPhotos(names.filterNotNull()) }
                isAdding = false
            }
        }
    }
    val focus = LocalFocusManager.current
    // The multiple picker refuses a limit of one.
    val pickOne = rememberLauncherForActivityResult(PickVisualMedia()) { add(listOfNotNull(it)) }
    val pickSeveral = rememberLauncherForActivityResult(
        remember(left) { PickMultipleVisualMedia(left.coerceAtLeast(2)) },
    ) { add(it) }
    return PhotoPicking(isAdding, failed) {
        // The keyboard would come back after the picker.
        focus.clearFocus()
        val images = PickVisualMediaRequest(PickVisualMedia.ImageOnly)
        if (left == 1) pickOne.launch(images) else pickSeveral.launch(images)
    }
}

@Composable
private fun Tile(
    index: Int,
    draft: VisitDraft,
    onEdit: ((VisitDraft) -> VisitDraft) -> Unit,
    photos: PhotoPicking,
    shape: Shape,
    modifier: Modifier,
) {
    val name = draft.photos.getOrNull(index)
    Box(modifier = modifier.clip(shape)) {
        if (name == null) {
            AddPhotoTile(isNext = index == draft.photos.size, photos)
        } else {
            PhotoTile(
                name = name,
                isCover = index == 0,
                onMakeCover = { onEdit { it.withCover(name) } },
                onRemove = { onEdit { it.withoutPhoto(name) } },
            )
        }
    }
}

@Composable
private fun BoxScope.PhotoTile(name: String, isCover: Boolean, onMakeCover: () -> Unit, onRemove: () -> Unit) {
    val label = stringResource(if (isCover) R.string.visit_cover_photo else R.string.visit_make_cover)
    VisitPhoto(name, Modifier.clickable(role = Role.Button, onClick = onMakeCover).semantics { contentDescription = label })
    if (isCover) {
        Text(
            stringResource(R.string.visit_cover),
            style = textStyle(12, FontWeight.SemiBold),
            color = VoyagePalette.journeyChipContent,
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(12.dp)
                .background(PHOTO_CHIP, CircleShape)
                .padding(horizontal = 10.dp, vertical = 3.dp),
        )
    }
    val remove = stringResource(R.string.visit_remove_photo)
    Box(
        modifier = Modifier
            .align(Alignment.TopEnd)
            .size(44.dp)
            .clickable(role = Role.Button, onClick = onRemove)
            .semantics { contentDescription = remove }
            .padding(9.dp)
            .background(PHOTO_CHIP, CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        Icon(Icons.Rounded.Close, contentDescription = null, tint = VoyagePalette.journeyChipContent, modifier = Modifier.size(15.dp))
    }
}

@Composable
private fun AddPhotoTile(isNext: Boolean, photos: PhotoPicking) {
    val label = stringResource(R.string.visit_add_photos)
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(subtleFill())
            .clickable(enabled = !photos.isAdding, role = Role.Button, onClick = photos.pick)
            // One way in is enough to hear about.
            .then(if (isNext) Modifier.semantics { contentDescription = label } else Modifier.clearAndSetSemantics { }),
        contentAlignment = Alignment.Center,
    ) {
        if (photos.isAdding && isNext) {
            CircularProgressIndicator(modifier = Modifier.size(24.dp), strokeWidth = 2.dp)
        } else {
            Icon(Icons.Rounded.Add, contentDescription = null, tint = VoyagePalette.buttonColor, modifier = Modifier.size(28.dp))
        }
    }
}

// endregion

private val INSET = 16.dp
private val HEADER_HEIGHT = 60.dp

/** How much of the width the date the dial turns gets. */
private const val WIDE_SHARE = 2.1f / 3.1f
private const val SMALL_SCALE = 0.46f

internal val PHOTO_CHIP = VoyagePalette.postcardShade.copy(alpha = 0.55f)

@Composable
internal fun subtleFill(): Color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.1f)

/** The accent as text, dark enough to read by day. */
@Composable
internal fun visitAccent(): Color = VoyagePalette.postcardAccent(isDarkSurface())
