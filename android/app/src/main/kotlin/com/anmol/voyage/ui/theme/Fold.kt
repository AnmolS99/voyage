package com.anmol.voyage.ui.theme

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.Constraints
import kotlin.math.PI
import kotlin.math.roundToInt

/**
 * The spring of SwiftUI's `.spring(response:dampingFraction:)`, whose
 * `response` is the undamped period: stiffness (2π / response)² at unit mass.
 */
internal fun stiffnessFor(responseSeconds: Float): Float = (2 * PI / responseSeconds).let { (it * it).toFloat() }

private val OPEN_STIFFNESS = stiffnessFor(0.42f)
private val CLOSE_STIFFNESS = stiffnessFor(0.36f)
private const val MORPH_DAMPING = 0.82f

/**
 * The morph between dock and card, as iOS: a spring to open, the same a little
 * faster to close — or, with animations turned off, a plain short resize.
 */
internal fun <T> morph(open: Boolean, reduceMotion: Boolean): FiniteAnimationSpec<T> =
    if (reduceMotion) {
        tween(durationMillis = 250)
    } else {
        spring(dampingRatio = MORPH_DAMPING, stiffness = if (open) OPEN_STIFFNESS else CLOSE_STIFFNESS)
    }

/**
 * [content], folded away from below: its height animates between nothing and
 * its own height while the content stays pinned to the top, clipped. A change in
 * the content's height is followed at once, so folds can sit inside folds.
 *
 * @param staysComposed false for content with a text field, which could otherwise
 *   take the keyboard while folded away.
 */
@Composable
internal fun Fold(
    open: Boolean,
    modifier: Modifier = Modifier,
    staysComposed: Boolean = true,
    fromBottom: Boolean = false,
    content: @Composable () -> Unit,
) {
    val reduceMotion = rememberReduceMotion()
    val fraction = remember { Animatable(if (open) 1f else 0f) }
    var isGone by remember { mutableStateOf(!open) }
    LaunchedEffect(open) {
        isGone = false
        fraction.animateTo(if (open) 1f else 0f, morph(open, reduceMotion))
        isGone = !open
    }
    Layout(
        content = { if (open || staysComposed || !isGone) content() },
        modifier = modifier
            .clipToBounds()
            .graphicsLayer { alpha = fraction.value.coerceIn(0f, 1f) }
            .then(if (open) Modifier else Modifier.closedToInput()),
    ) { measurables, constraints ->
        val placeable = measurables.firstOrNull()
            ?.measure(constraints.copy(minHeight = 0, maxHeight = Constraints.Infinity))
        val height = ((placeable?.height ?: 0) * fraction.value).roundToInt().coerceAtLeast(0)
        layout(placeable?.width ?: constraints.minWidth, height) { placeable?.place(0, if (fromBottom) height - placeable.height else 0) }
    }
}

/** Swallows touches and hides from TalkBack: what is folding away is not there. */
internal fun Modifier.closedToInput(): Modifier = this
    .clearAndSetSemantics { }
    .pointerInput(Unit) {
        awaitPointerEventScope {
            while (true) awaitPointerEvent(PointerEventPass.Initial).changes.forEach { it.consume() }
        }
    }

/**
 * [value], or while it is null the last value it was not — what a closing card
 * keeps drawing. Held outside snapshot state: it only ever changes alongside
 * [value], so it never needs to trigger a recomposition of its own.
 */
@Composable
internal fun <T : Any> rememberLastNonNull(value: T?): T? {
    val last = remember { arrayOfNulls<Any>(1) }
    if (value != null) last[0] = value
    @Suppress("UNCHECKED_CAST")
    return last[0] as T?
}
