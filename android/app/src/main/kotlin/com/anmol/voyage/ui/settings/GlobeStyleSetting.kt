package com.anmol.voyage.ui.settings

import android.graphics.BitmapFactory
import androidx.activity.compose.LocalActivity
import androidx.annotation.StringRes
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.drag
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerInputScope
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.min
import androidx.compose.ui.unit.toSize
import androidx.compose.ui.util.lerp
import androidx.compose.ui.viewinterop.AndroidView
import com.anmol.voyage.R
import com.anmol.voyage.state.GlobeStyle
import com.anmol.voyage.store.PurchaseOutcome
import com.anmol.voyage.store.StyleStore
import com.anmol.voyage.store.isUnlocked
import com.anmol.voyage.ui.DragToSpinHint
import com.anmol.voyage.ui.SpotlightDialog
import com.anmol.voyage.ui.theme.VoyagePalette
import com.anmol.voyage.ui.theme.rememberReduceMotion
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * The Earth texture of both the globe and the map: a mini globe per style, the
 * one in use ringed. Tapping one opens it large, where it can be chosen.
 */
@Composable
internal fun GlobeStyleSetting(selected: GlobeStyle, styles: StyleStore, onSelect: (GlobeStyle) -> Unit) {
    var previewed by rememberSaveable { mutableStateOf<GlobeStyle?>(null) }
    val frames = remember { mutableMapOf<GlobeStyle, Rect>() }
    val stills = rememberGlobeStills()

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Rounded.Public, contentDescription = null, tint = VoyagePalette.buttonColor)
            Spacer(Modifier.width(12.dp))
            Text(stringResource(R.string.settings_globe_style), style = MaterialTheme.typography.bodyLarge)
        }
        Row {
            GlobeStyle.entries.forEach { style ->
                GlobeStyleOption(
                    style = style,
                    still = stills[style],
                    isSelected = style == selected,
                    isPresented = style == previewed,
                    isLocked = !styles.isUnlocked(style),
                    onFrameChange = { frames[style] = it },
                    onClick = { previewed = style },
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }

    previewed?.let { style ->
        GlobePreviewDialog(
            style = style,
            still = stills[style],
            isCurrent = style == selected,
            styles = styles,
            source = frames[style],
            onUse = {
                onSelect(style)
                previewed = null
            },
            onDismiss = { previewed = null },
        )
    }
}

@Composable
private fun GlobeStyleOption(
    style: GlobeStyle,
    still: ImageBitmap?,
    isSelected: Boolean,
    /** Whether the large globe, which starts on this spot, stands in for it. */
    isPresented: Boolean,
    isLocked: Boolean,
    onFrameChange: (Rect) -> Unit,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val openLabel = stringResource(R.string.style_open_preview)
    val lockedLabel = stringResource(R.string.style_locked)
    // Gone at once when the large globe takes over, back only after its dialog has faded
    val stillAlpha by animateFloatAsState(
        targetValue = if (isPresented) 0f else 1f,
        animationSpec = if (isPresented) snap() else tween(durationMillis = 120, delayMillis = 150),
        label = "stillAlpha",
    )
    Column(
        modifier = modifier
            .selectable(selected = isSelected, role = Role.Button, onClick = onClick)
            .semantics {
                onClick(label = openLabel, action = null)
                if (isLocked) stateDescription = lockedLabel
            }
            .testTag(styleOptionTag(style)),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Box {
            GlobeStill(
                still = still,
                modifier = Modifier
                    .border(2.dp, if (isSelected) VoyagePalette.buttonColor else Color.Transparent, CircleShape)
                    .padding(4.dp)
                    .widthIn(max = 72.dp)
                    .aspectRatio(1f)
                    .onGloballyPositioned { onFrameChange(it.frameInWindow()) }
                    .graphicsLayer { alpha = stillAlpha },
            )
            if (isLocked) {
                Icon(
                    Icons.Rounded.Lock,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .graphicsLayer { alpha = stillAlpha }
                        .background(VoyagePalette.buttonColor, CircleShape)
                        .padding(5.dp)
                        .size(12.dp),
                )
            }
        }
        Text(
            text = stringResource(style.labelRes),
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
            color = if (isSelected) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/** The bundled still of each style's globe, shared by the mini globe and the large one it grows into. */
@Composable
private fun rememberGlobeStills(): Map<GlobeStyle, ImageBitmap> {
    val assets = LocalContext.current.assets
    val stills by produceState(emptyMap<GlobeStyle, ImageBitmap>()) {
        value = withContext(Dispatchers.IO) {
            GlobeStyle.entries.associateWith { style ->
                assets.open(style.previewAsset).use(BitmapFactory::decodeStream).asImageBitmap()
            }
        }
    }
    return stills
}

@Composable
private fun GlobeStill(still: ImageBitmap?, modifier: Modifier = Modifier) {
    Box(modifier) {
        still?.let { Image(it, contentDescription = null, modifier = Modifier.fillMaxSize()) }
    }
}

/** [style]'s globe, large and spinnable, grown out of the mini globe at [source]. iOS `GlobePreviewOverlay`. */
@Composable
private fun GlobePreviewDialog(
    style: GlobeStyle,
    still: ImageBitmap?,
    isCurrent: Boolean,
    styles: StyleStore,
    source: Rect?,
    onUse: () -> Unit,
    onDismiss: () -> Unit,
) {
    SpotlightDialog(onDismiss = onDismiss) {
        BoxWithConstraints(Modifier.safeDrawingPadding(), contentAlignment = Alignment.Center) {
            val isLandscape = maxWidth > maxHeight
            val size = min(280.dp, (if (isLandscape) maxHeight else maxWidth) - 32.dp)
            if (isLandscape) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(32.dp),
                ) {
                    SpinningGlobe(style, still, source, Modifier.size(size))
                    PreviewDetails(style, isCurrent, styles, onUse, onDismiss)
                }
            } else {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(20.dp),
                ) {
                    SpinningGlobe(style, still, source, Modifier.size(size))
                    PreviewDetails(style, isCurrent, styles, onUse, onDismiss)
                }
            }
        }
    }
}

@Composable
private fun PreviewDetails(
    style: GlobeStyle,
    isCurrent: Boolean,
    styles: StyleStore,
    onUse: () -> Unit,
    onDismiss: () -> Unit,
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            text = stringResource(style.labelRes),
            style = MaterialTheme.typography.headlineSmall,
            modifier = Modifier.semantics { heading() },
        )
        DragToSpinHint()
        if (isCurrent) {
            Row(
                modifier = Modifier.padding(top = 12.dp).heightIn(min = ButtonDefaults.MinHeight),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Icon(
                    Icons.Rounded.Check,
                    contentDescription = null,
                    tint = VoyagePalette.buttonColor,
                    modifier = Modifier.size(18.dp),
                )
                Text(
                    text = stringResource(R.string.style_current),
                    style = MaterialTheme.typography.labelLarge,
                    color = VoyagePalette.buttonColor,
                )
            }
        } else if (styles.isUnlocked(style)) {
            PreviewButton(stringResource(R.string.style_use), USE_STYLE_TAG, onClick = onUse)
        } else {
            StylePurchase(style, styles, onUnlocked = onUse)
        }
        TextButton(onClick = onDismiss) { Text(stringResource(R.string.close)) }
    }
}

/** The price of a style that costs money, and what came of buying it. */
@Composable
private fun StylePurchase(style: GlobeStyle, styles: StyleStore, onUnlocked: () -> Unit) {
    val activity = LocalActivity.current
    val scope = rememberCoroutineScope()
    var isBuying by remember { mutableStateOf(false) }
    var note by remember { mutableIntStateOf(R.string.style_one_time) }
    LaunchedEffect(styles, style) { styles.loadPrices() }

    val price = styles.prices[style]
    if (price == null || activity == null) {
        Text(stringResource(R.string.style_unavailable), Modifier.padding(top = 12.dp))
        return
    }
    PreviewButton(stringResource(R.string.style_buy, price), BUY_STYLE_TAG, enabled = !isBuying) {
        isBuying = true
        scope.launch {
            val outcome = styles.buy(activity, style)
            isBuying = false
            when (outcome) {
                PurchaseOutcome.Unlocked -> onUnlocked()
                PurchaseOutcome.Pending -> note = R.string.style_pending
                PurchaseOutcome.Failed -> note = R.string.style_purchase_failed
                PurchaseOutcome.Cancelled -> note = R.string.style_one_time
            }
        }
    }
    Text(stringResource(note), style = MaterialTheme.typography.bodySmall, textAlign = TextAlign.Center)
}

@Composable
private fun PreviewButton(label: String, tag: String, enabled: Boolean = true, onClick: () -> Unit) {
    Button(
        onClick = onClick,
        enabled = enabled,
        colors = ButtonDefaults.buttonColors(
            containerColor = VoyagePalette.buttonColor,
            contentColor = Color.White,
        ),
        modifier = Modifier.padding(top = 12.dp).testTag(tag),
    ) {
        Text(label)
    }
}

/**
 * The still grows into place, then the live globe covers it in the same pose.
 * Its surface sits above the window and can't be scaled with the still.
 */
@Composable
private fun SpinningGlobe(style: GlobeStyle, still: ImageBitmap?, source: Rect?, modifier: Modifier = Modifier) {
    val reduceMotion = rememberReduceMotion()
    val scope = rememberCoroutineScope()
    val motion = remember(style) { GlobePreviewMotion() }
    val growth = remember { Animatable(0f) }
    var target by remember { mutableStateOf<Rect?>(null) }
    var isGrown by remember { mutableStateOf(false) }
    var view by remember { mutableStateOf<GlobePreviewView?>(null) }
    val description = stringResource(R.string.style_globe, stringResource(style.labelRes))

    LaunchedEffect(Unit) {
        if (!reduceMotion) growth.animateTo(1f, spring(dampingRatio = 0.85f, stiffness = Spring.StiffnessMediumLow))
        isGrown = true
    }

    Box(
        modifier = modifier
            .semantics { contentDescription = description }
            .onGloballyPositioned { target = it.frameInWindow() }
            .pointerInput(motion, view, reduceMotion) {
                val globe = view
                trackSpin(motion, scope, coasts = !reduceMotion) { globe?.show(motion.camera) }
            },
    ) {
        GlobeStill(
            still = still,
            modifier = Modifier.fillMaxSize().graphicsLayer {
                val to = target
                if (reduceMotion || source == null) return@graphicsLayer
                if (to == null || to.width == 0f) {
                    alpha = 0f
                    return@graphicsLayer
                }
                val scale = lerp(source.width / to.width, 1f, growth.value)
                scaleX = scale
                scaleY = scale
                translationX = lerp(source.center.x - to.center.x, 0f, growth.value)
                translationY = lerp(source.center.y - to.center.y, 0f, growth.value)
            },
        )
        if (isGrown) {
            AndroidView(
                factory = { context -> GlobePreviewView(context, style).also { view = it } },
                modifier = Modifier.fillMaxSize(),
            )
        }
    }
}

/** Turns drags into spin, and the finger's parting speed into a coast. */
private suspend fun PointerInputScope.trackSpin(
    motion: GlobePreviewMotion,
    scope: CoroutineScope,
    coasts: Boolean,
    show: () -> Unit,
) {
    var coast: Job? = null
    awaitEachGesture {
        // Consumed, so a tap on the globe does not reach the scrim and dismiss.
        val down = awaitFirstDown(requireUnconsumed = false).also { it.consume() }
        coast?.cancel()
        motion.hold()

        val radius = size.width / 2f
        val velocity = VelocityTracker()
        velocity.addPosition(down.uptimeMillis, down.position)
        val released = drag(down.id) { change ->
            val moved = change.positionChange()
            motion.dragBy(moved.x / radius, moved.y / radius)
            velocity.addPosition(change.uptimeMillis, change.position)
            change.consume()
            show()
        }

        if (released && coasts) {
            val speed = velocity.calculateVelocity()
            motion.fling(speed.x / radius, speed.y / radius)
            coast = scope.launch {
                var previous = withFrameNanos { it }
                while (motion.isCoasting) {
                    val now = withFrameNanos { it }
                    motion.advance((now - previous) / 1e9f)
                    previous = now
                    show()
                }
            }
        }
    }
}

@get:StringRes
private val GlobeStyle.labelRes: Int
    get() = when (this) {
        GlobeStyle.Stylized -> R.string.style_stylized
        GlobeStyle.Natural -> R.string.style_natural
        GlobeStyle.Realistic -> R.string.style_realistic
        GlobeStyle.Antique -> R.string.style_antique
    }

private fun LayoutCoordinates.frameInWindow() = Rect(positionInWindow(), size.toSize())

/** Test tag for one style's mini globe. */
internal fun styleOptionTag(style: GlobeStyle) = "settings_globe_style:${style.name}"

/** Test tag for the large globe's "Use this style". */
internal const val USE_STYLE_TAG = "settings_use_style"

/** Test tag for the large globe's "Buy for …". */
internal const val BUY_STYLE_TAG = "settings_buy_style"
