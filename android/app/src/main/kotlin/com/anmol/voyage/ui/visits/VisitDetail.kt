package com.anmol.voyage.ui.visits

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.zIndex
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.lerp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.constrainHeight
import androidx.compose.ui.unit.constrainWidth
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.min
import androidx.compose.ui.unit.sp
import androidx.compose.ui.util.lerp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import com.anmol.voyage.R
import com.anmol.voyage.state.Visit
import com.anmol.voyage.ui.EdgeToEdgeDialogWindow
import com.anmol.voyage.ui.theme.LocalVoyageFonts
import com.anmol.voyage.ui.theme.readableWidth
import com.anmol.voyage.ui.theme.rememberReduceMotion
import com.anmol.voyage.ui.theme.stiffnessFor
import kotlin.math.roundToInt
import kotlinx.coroutines.launch

/**
 * A visit on a page of its own. The card grows into it, each photo moving from its
 * place on the card to the pager, and back when it closes — iOS's `VisitDetailView`.
 *
 * @param card where the visit's card is on screen now, or null if it isn't.
 */
@Composable
internal fun VisitDetail(
    visit: Visit,
    photo: Int,
    countryName: String,
    painting: ImageBitmap?,
    card: () -> Rect?,
    onEdit: () -> Unit,
    onClosed: () -> Unit,
) {
    // A page restored after rotating is open already.
    var opened by rememberSaveable { mutableStateOf(false) }
    val progress = remember { Animatable(if (opened) 1f else 0f) }
    val reduceMotion = rememberReduceMotion()
    val move = if (reduceMotion) tween(durationMillis = 200) else MOVE
    val scope = rememberCoroutineScope()
    val close: () -> Unit = {
        scope.launch {
            progress.animateTo(0f, move)
            onClosed()
        }
    }
    LaunchedEffect(Unit) {
        opened = true
        progress.animateTo(1f, move)
    }

    Dialog(
        onDismissRequest = close,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
    ) {
        EdgeToEdgeDialogWindow(darkIcons = false)
        val window = (LocalView.current.parent as? DialogWindowProvider)?.window
        SideEffect {
            // The page makes its own entrance, over an undimmed Explore.
            window?.setDimAmount(0f)
            window?.setWindowAnimations(0)
        }
        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val density = LocalDensity.current.density
            val full = Size(maxWidth.value, maxHeight.value)
            val pull = remember { Animatable(0f) }
            Page(
                visit = visit,
                photo = photo,
                countryName = countryName,
                painting = painting,
                full = full,
                progress = { if (reduceMotion) 1f else progress.value },
                onPull = { delta -> scope.launch { pull.snapTo((pull.value + delta).coerceAtLeast(0f)) } },
                onLetGo = { velocity ->
                    if (pull.value > 54 || velocity > 800) close()
                    scope.launch { pull.animateTo(0f, MOVE) }
                },
                onEdit = onEdit,
                onClose = close,
                modifier = Modifier
                    .placed {
                        val from = card()?.let { Rect(it.topLeft / density, it.size / density) }
                            ?: Rect(Offset(full.width / 2, full.height / 2), Size.Zero)
                        lerp(from, Rect(Offset.Zero, full), if (reduceMotion) 1f else progress.value).translate(0f, pull.value)
                    }
                    .graphicsLayer {
                        if (reduceMotion) alpha = progress.value
                        val corner = if (pull.value > 0) 1f else if (reduceMotion) 0f else (1 - progress.value).coerceIn(0f, 1f)
                        shape = RoundedCornerShape((VisitCardLayout.CORNER_RADIUS * corner).dp)
                        clip = true
                    },
            )
        }
    }
}

@Composable
private fun Page(
    visit: Visit,
    photo: Int,
    countryName: String,
    painting: ImageBitmap?,
    full: Size,
    progress: () -> Float,
    onPull: (Float) -> Unit,
    onLetGo: (velocity: Float) -> Unit,
    onEdit: () -> Unit,
    onClose: () -> Unit,
    modifier: Modifier,
) {
    val photos = visit.photosHere()
    val photoHeight = min(430.dp, (full.height * 0.55f).dp)
    val pictures = Size(full.width, photoHeight.value)
    val cover = VisitCardLayout.slots(photos.size)[0]
    val pager = remember { Animatable(photo.toFloat()) }
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current.density
    val shown by remember { derivedStateOf { pager.value.roundToInt() } }
    val lastPage = (photos.size - 1).coerceAtLeast(0)
    LaunchedEffect(lastPage) { if (pager.targetValue > lastPage) pager.snapTo(lastPage.toFloat()) }
    val opening = { progress().coerceIn(0f, 1f) }

    Box(modifier = modifier.background(MaterialTheme.colorScheme.background)) {
        Box(
            modifier = Modifier
                .placed { lerp(Rect(Offset.Zero, VisitCardLayout.size), Rect(Offset.Zero, pictures), progress()) }
                .draggable(
                    orientation = Orientation.Horizontal,
                    enabled = photos.size > 1,
                    state = rememberDraggableState { delta ->
                        val pastEnd = if (delta > 0) pager.value <= 0 else pager.value >= lastPage
                        val turned = delta / density / full.width * if (pastEnd) 0.3f else 1f
                        scope.launch { pager.snapTo(pager.value - turned) }
                    },
                    onDragStopped = { velocity ->
                        // Where a throw would land, half a second on.
                        val target = pager.value - (velocity / density / full.width * 0.25f).coerceIn(-0.6f, 0.6f)
                        scope.launch { pager.animateTo(target.roundToInt().coerceIn(0, lastPage).toFloat(), MOVE) }
                    },
                )
                .draggable(
                    orientation = Orientation.Vertical,
                    state = rememberDraggableState { delta -> onPull(delta / density * 0.6f) },
                    onDragStopped = { velocity -> onLetGo(velocity / density) },
                ),
        ) {
            if (photos.isEmpty()) VisitPainting(painting, Modifier.fillMaxSize())
            photos.forEachIndexed { index, name ->
                val label = stringResource(R.string.visit_photo_position, index + 1, photos.size)
                VisitPhoto(
                    name,
                    Modifier
                        .zIndex(if (index == shown) 1f else 0f)
                        .placed { VisitCardLayout.photo(index, photos.size, pager.value, pictures, progress()) }
                        .semantics { contentDescription = label },
                )
            }
        }
        VisitCaption(
            visit,
            countryName,
            Modifier
                .placed { VisitCardLayout.stretched(cover, pictures, progress()) }
                .graphicsLayer { alpha = (1 - 2 * opening()).coerceAtLeast(0f) }
                .clearAndSetSemantics { },
        )
        if (photos.size > 1) {
            Dots(
                count = photos.size,
                page = { pager.value },
                modifier = Modifier
                    .placed { Rect(0f, photoHeight.value - 22, full.width, photoHeight.value - 15) }
                    .graphicsLayer { alpha = opening() },
            )
        }
        Words(
            visit = visit,
            countryName = countryName,
            onEdit = onEdit,
            modifier = Modifier
                .placed { Rect(0f, photoHeight.value, full.width, full.height).translate(0f, 14 * (1 - opening())) }
                .graphicsLayer { alpha = opening() },
        )
        Box(
            contentAlignment = Alignment.TopEnd,
            modifier = Modifier
                .placed { Rect(Offset.Zero, pictures) }
                .graphicsLayer { alpha = opening() },
        ) { CloseButton(onClose, Modifier.safeDrawingPadding().padding(top = 8.dp, end = 16.dp)) }
    }
}

/** Measured and placed by [rect], in dp, read as it is laid out so it can move every frame. */
private fun Modifier.placed(rect: () -> Rect) = layout { measurable, constraints ->
    val place = rect()
    val placeable = measurable.measure(
        Constraints.fixed(place.width.dp.roundToPx().coerceAtLeast(0), place.height.dp.roundToPx().coerceAtLeast(0)),
    )
    layout(constraints.constrainWidth(placeable.width), constraints.constrainHeight(placeable.height)) {
        placeable.place(place.left.dp.roundToPx(), place.top.dp.roundToPx())
    }
}

@Composable
private fun Dots(count: Int, page: () -> Float, modifier: Modifier) {
    Row(modifier = modifier, horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally)) {
        repeat(count) { index ->
            Box(
                Modifier
                    .size(7.dp)
                    .graphicsLayer {
                        alpha = lerp(1f, 0.5f, kotlin.math.abs(page() - index).coerceAtMost(1f))
                        shadowElevation = 2.dp.toPx()
                        shape = CircleShape
                    }
                    .background(Color.White, CircleShape),
            )
        }
    }
}

@Composable
private fun Words(visit: Visit, countryName: String, onEdit: () -> Unit, modifier: Modifier) {
    val colors = MaterialTheme.colorScheme
    Box(modifier = modifier) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .padding(horizontal = 20.dp, vertical = 22.dp)
                .readableWidth(),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Text(
                text = visit.nameIn(countryName),
                fontFamily = LocalVoyageFonts.current.display,
                fontWeight = FontWeight.SemiBold,
                fontSize = 30.sp,
                lineHeight = 34.sp,
                color = colors.onBackground,
                modifier = Modifier.semantics { heading() },
            )
            Text(visit.period, style = textStyle(15), color = colors.onSurfaceVariant)
            if (visit.note.isNotEmpty()) {
                Text(
                    visit.note,
                    style = textStyle(16, FontWeight.Normal).copy(lineHeight = 24.sp),
                    color = colors.onBackground,
                    modifier = Modifier.padding(top = 10.dp),
                )
            }
            Box(
                modifier = Modifier
                    .padding(top = 16.dp)
                    .height(44.dp)
                    .clip(CircleShape)
                    .background(subtleFill())
                    .clickable(role = Role.Button, onClick = onEdit)
                    .padding(horizontal = 20.dp),
                contentAlignment = Alignment.Center,
            ) { Text(stringResource(R.string.visit_edit), style = textStyle(14, FontWeight.SemiBold), color = colors.onBackground) }
        }
    }
}

@Composable
private fun CloseButton(onClick: () -> Unit, modifier: Modifier) {
    val label = stringResource(R.string.close)
    Box(
        modifier = modifier
            .size(44.dp)
            .clip(CircleShape)
            .background(PHOTO_CHIP)
            .clickable(role = Role.Button, onClick = onClick)
            .semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) { Icon(Icons.Rounded.Close, contentDescription = null, tint = Color.White, modifier = Modifier.size(22.dp)) }
}

private val MOVE = spring<Float>(dampingRatio = 0.86f, stiffness = stiffnessFor(0.42f))
