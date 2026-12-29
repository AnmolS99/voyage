package com.anmol.voyage.ui.visits

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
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
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.input.pointer.util.addPointerInputChange
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import com.anmol.voyage.R
import com.anmol.voyage.state.Visit
import com.anmol.voyage.state.VisitLength
import com.anmol.voyage.ui.EdgeToEdgeDialogWindow
import com.anmol.voyage.ui.theme.VoyagePalette
import com.anmol.voyage.ui.theme.readableWidth
import com.anmol.voyage.ui.theme.rememberFrameClock
import com.anmol.voyage.ui.theme.rememberReduceMotion
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlinx.coroutines.launch

/**
 * A visit on a page of its own. The card grows into it and back; pulled down it
 * follows the finger — iOS's `VisitDetailView`.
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
    // The page inside knows how to leave.
    var close by remember { mutableStateOf(onClosed) }
    Dialog(
        onDismissRequest = { close() },
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
    ) {
        EdgeToEdgeDialogWindow(darkIcons = false)
        val window = (LocalView.current.parent as? DialogWindowProvider)?.window
        SideEffect {
            // The page makes its own entrance and its own dimming.
            window?.setDimAmount(0f)
            window?.setWindowAnimations(0)
        }
        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val density = LocalDensity.current.density
            val full = Size(maxWidth.value, maxHeight.value)
            VisitPage(
                visit, photo, countryName, painting, full,
                card = {
                    card()?.let { Rect(it.topLeft / density, it.size / density) }
                        ?: Rect(Offset(full.width / 2, full.height / 2), Size.Zero)
                },
                onEdit = onEdit,
                onClosed = onClosed,
                onCloseReady = { close = it },
            )
        }
    }
}

private sealed interface Hold {
    data object Undecided : Hold
    data class Turning(val photo: Float) : Hold
    data class Pulling(val from: Offset) : Hold

    /** Stopped on its way, wherever it was. */
    data class Caught(val place: VisitPageMotion.Place) : Hold
}

@Composable
private fun VisitPage(
    visit: Visit,
    firstPhoto: Int,
    countryName: String,
    painting: ImageBitmap?,
    full: Size,
    card: () -> Rect,
    onEdit: () -> Unit,
    onClosed: () -> Unit,
    onCloseReady: (() -> Unit) -> Unit,
) {
    val photos = visit.photosHere()
    val lastPhoto by rememberUpdatedState((photos.size - 1).coerceAtLeast(0))
    val reduceMotion = rememberReduceMotion()
    val openPlace = VisitPageMotion.open(full)
    // A page restored after rotating is open already.
    var wasOpen by rememberSaveable { mutableStateOf(false) }
    val motion = remember { VisitPageMotion(if (wasOpen) openPlace else VisitPageMotion.card(card()), firstPhoto) }
    // With animations off the page only fades.
    val fade = remember { Animatable(if (wasOpen || !reduceMotion) 1f else 0f) }
    val clock = rememberFrameClock()
    val scope = rememberCoroutineScope()
    val shownPhoto by remember { derivedStateOf { motion.photo.roundToInt().coerceIn(0, lastPhoto) } }

    val run = {
        clock.run { seconds ->
            val moves = motion.step(seconds, reduceMotion)
            if (!moves && !motion.isOpening && !reduceMotion) onClosed()
            moves
        }
    }
    val close = { velocity: Float ->
        if (reduceMotion) {
            scope.launch {
                fade.animateTo(0f, tween(durationMillis = 200))
                onClosed()
            }
        } else {
            motion.go(VisitPageMotion.card(card()), isOpening = false, down = velocity)
            run()
        }
    }
    val reopen = { velocity: Float ->
        motion.go(openPlace, isOpening = true, down = velocity)
        run()
    }
    val turn = { index: Int, velocity: Float ->
        motion.showPhoto(index.coerceIn(0, lastPhoto), velocity)
        run()
    }
    SideEffect { onCloseReady { close(0f) } }
    LaunchedEffect(full) {
        if (motion.isOpening) motion.turn(openPlace, isOpening = true)
        run()
        wasOpen = true
        fade.animateTo(1f, tween(durationMillis = 200))
    }
    LaunchedEffect(lastPhoto) { if (motion.photo.roundToInt() > lastPhoto) turn(lastPhoto, 0f) }

    val place = { if (reduceMotion) openPlace else motion.place }
    val progress = { place().progress.coerceIn(0f, 1f) }
    val cover = { VisitCardLayout.coverHeight(photos.size, place().frame.size, progress()) }
    val photosHeight = { VisitCardLayout.photosHeight(place().frame.size, progress()) }
    val controls = { ((progress() - 0.5f) * 2).coerceIn(0f, 1f) }

    /** Sideways turns the photos, down pulls the page away. The page moves, so the finger is followed on the screen. */
    val dragging = Modifier.pointerInput(full, reduceMotion, photos.size) {
        awaitEachGesture {
            val down = awaitFirstDown()
            val start = down.position / density
            val frame = place().frame
            if (!Rect(frame.left, frame.top, frame.right, frame.top + photosHeight()).contains(start)) {
                return@awaitEachGesture
            }
            val tracker = VelocityTracker()
            tracker.addPointerInputChange(down)
            val startPhoto = motion.photo
            var hold: Hold = Hold.Undecided
            if (motion.isMoving && motion.place != openPlace) {
                clock.stop()
                hold = Hold.Caught(motion.place)
                motion.hold(motion.place)
            }
            var moved = Offset.Zero
            var velocity = Offset.Zero
            while (true) {
                val finger = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
                tracker.addPointerInputChange(finger)
                moved = finger.position / density - start
                when (val held = hold) {
                    Hold.Undecided -> if (abs(moved.x) > 10 && abs(moved.x) > abs(moved.y)) {
                        clock.stop()
                        hold = Hold.Turning(startPhoto + moved.x / full.width)
                    } else if (moved.y > 8 && moved.y > abs(moved.x)) {
                        hold = Hold.Pulling(moved)
                    }
                    is Hold.Turning -> {
                        val wanted = held.photo - moved.x / full.width
                        val inside = wanted.coerceIn(0f, lastPhoto.toFloat())
                        motion.hold(inside + (wanted - inside) * 0.3f)
                    }
                    is Hold.Pulling -> if (!reduceMotion) {
                        motion.hold(VisitPageMotion.pulled(moved - held.from, start.x / full.width, full))
                    }
                    is Hold.Caught -> motion.hold(held.place.copy(frame = held.place.frame.translate(moved)))
                }
                if (hold != Hold.Undecided) finger.consume()
                if (!finger.pressed) {
                    velocity = tracker.calculateVelocity().let { Offset(it.x, it.y) / density }
                    break
                }
            }
            val thrown = moved.y + velocity.y * 0.18f
            when (val held = hold) {
                Hold.Undecided -> Unit
                is Hold.Turning -> {
                    val speed = -velocity.x / full.width
                    val from = held.photo.roundToInt()
                    turn((motion.photo + speed * 0.18f).roundToInt().coerceIn(from - 1, from + 1), speed)
                }
                is Hold.Pulling -> if (thrown > 150) close(velocity.y) else reopen(velocity.y)
                is Hold.Caught ->
                    if (thrown > 20 || (thrown >= -20 && !motion.isOpening)) close(velocity.y) else reopen(velocity.y)
            }
        }
    }

    val insets = WindowInsets.safeDrawing.asPaddingValues()
    val buttonsTop = insets.calculateTopPadding() + 18.dp
    val direction = LocalLayoutDirection.current
    val left = insets.calculateLeftPadding(direction)
    val right = insets.calculateRightPadding(direction)
    val light by rememberVisitAmbience(visit, painting)
    Box(
        modifier = Modifier
            .fillMaxSize()
            .drawBehind { drawRect(Color.Black, alpha = 0.45f * if (reduceMotion) fade.value else progress()) }
            .then(dragging),
    ) {
        Box(
            modifier = Modifier
                .placed { place().frame }
                .graphicsLayer {
                    if (reduceMotion) alpha = fade.value
                    shape = RoundedCornerShape(place().radius.dp)
                    clip = true
                }
                .background(MaterialTheme.colorScheme.background)
                .drawBehind { drawRect(Brush.verticalGradient(listOf(light, light.copy(alpha = 0f)))) },
        ) {
            Words(
                visit,
                Modifier
                    .placed { Rect(Offset(0f, photosHeight()), Size(full.width, (place().frame.height - photosHeight()).coerceAtLeast(0f))) }
                    .graphicsLayer { alpha = ((progress() - 0.55f) / 0.45f).coerceIn(0f, 1f) }
                    .padding(start = left, end = right),
            )
            val name = "${visit.nameIn(countryName)}, ${visit.period}"
            val position = stringResource(R.string.visit_photo_position, shownPhoto + 1, photos.size)
            VisitPoster(
                visit, countryName, painting, photos,
                size = { place().frame.size },
                progress = progress,
                position = { motion.photo },
                openYear = Offset(20 + left.value, VisitCardLayout.openYearTop(full, insets.calculateTopPadding().value)),
                modifier = Modifier
                    .placed { Rect(0f, 0f, place().frame.width, photosHeight()) }
                    .clipToBounds()
                    .clearAndSetSemantics {
                        contentDescription = name
                        heading()
                        if (photos.size > 1) {
                            stateDescription = position
                            progressBarRangeInfo = ProgressBarRangeInfo(shownPhoto.toFloat(), 0f..lastPhoto.toFloat(), photos.size - 2)
                            setProgress { target ->
                                turn(shownPhoto + if (target > shownPhoto) 1 else -1, 0f)
                                true
                            }
                        }
                    },
            )
            if (photos.size > 1) {
                Dots(
                    count = photos.size,
                    shown = shownPhoto,
                    modifier = Modifier
                        .placed { Rect(0f, cover() - 46, place().frame.width, cover() - 20) }
                        .graphicsLayer { alpha = controls() },
                )
            }
            Row(
                modifier = Modifier
                    .placed { Rect(0f, buttonsTop.value, place().frame.width, buttonsTop.value + 44) }
                    .graphicsLayer { alpha = controls() }
                    .padding(end = 16.dp + right),
                horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.End),
            ) {
                EditButton(onEdit)
                RoundButton(Icons.Rounded.Close, stringResource(R.string.close), { close(0f) }, fill = PHOTO_CHIP, tint = Color.White)
            }
        }
    }
}

@Composable
private fun EditButton(onClick: () -> Unit) {
    val label = stringResource(R.string.visit_edit)
    Box(
        modifier = Modifier
            .height(44.dp)
            .clip(CircleShape)
            .background(PHOTO_CHIP)
            .clickable(role = Role.Button, onClick = onClick)
            .semantics { contentDescription = label }
            .padding(horizontal = 18.dp),
        contentAlignment = Alignment.Center,
    ) { Text(stringResource(R.string.visit_edit_action), style = textStyle(15, FontWeight.SemiBold), color = Color.White) }
}

@Composable
private fun Dots(count: Int, shown: Int, modifier: Modifier) {
    Box(modifier = modifier.padding(end = 20.dp), contentAlignment = Alignment.CenterEnd) {
        Row(
            modifier = Modifier
                .height(26.dp)
                .background(VoyagePalette.postcardShade.copy(alpha = 0.4f), CircleShape)
                .padding(horizontal = 11.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            repeat(count) { index ->
                val alpha by animateFloatAsState(if (index == shown) 1f else 0.45f, tween(durationMillis = 200))
                Box(Modifier.size(7.dp).graphicsLayer { this.alpha = alpha }.background(Color.White, CircleShape))
            }
        }
    }
}

@Composable
private fun Words(visit: Visit, modifier: Modifier) {
    val colors = MaterialTheme.colorScheme
    Box(modifier = modifier) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .padding(horizontal = 22.dp, vertical = 20.dp)
                .readableWidth(),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            visit.length?.let { length ->
                val (count, unit) = when (length) {
                    is VisitLength.Days -> length.count to R.string.visit_length_days
                    is VisitLength.Months -> length.count to R.string.visit_length_months
                }
                Column(modifier = Modifier.semantics(mergeDescendants = true) { }) {
                    Text(
                        count.toString(),
                        style = textStyle(34, FontWeight.Bold).copy(letterSpacing = (-0.04).em),
                        color = colors.onBackground,
                    )
                    Text(stringResource(unit), style = textStyle(14), color = colors.onSurfaceVariant)
                }
            }
            Text(
                visit.note.ifEmpty { stringResource(R.string.visit_nothing_yet) },
                style = textStyle(17, FontWeight.Normal).copy(lineHeight = 1.5.em),
                color = if (visit.note.isEmpty()) colors.onSurfaceVariant else colors.onBackground,
            )
        }
    }
}
