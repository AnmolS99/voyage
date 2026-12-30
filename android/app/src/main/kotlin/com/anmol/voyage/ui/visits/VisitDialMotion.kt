package com.anmol.voyage.ui.visits

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.setValue
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.ln

/**
 * Where the dial is and how it moves: it follows the finger, runs on when it is
 * thrown, and eases to a mark — iOS's `VisitDialMotion`, with the same tests. In dp.
 */
internal class VisitDialMotion(day: Int, precision: Int) {
    /** The day in the middle. */
    var position by mutableDoubleStateOf(day.toDouble())
        private set

    /** Dp per day. */
    var scale by mutableDoubleStateOf(SCALES[precision - 1])
        private set
    var isHeld = false
        private set
    private var goal = day.toDouble()
    private var goalScale = SCALES[precision - 1]
    private var settle = SETTLE
    private var grabbed = 0.0

    /** Marks pass too quickly to count while it zooms. */
    val isZooming: Boolean get() = abs(ln(goalScale / scale)) > 0.6

    fun aim(day: Int, precision: Int, settle: Double = SETTLE) {
        goal = day.toDouble()
        goalScale = SCALES[precision - 1]
        this.settle = settle
        isHeld = false
    }

    fun grab() {
        grabbed = position
        isHeld = true
    }

    /** [distance] counts from where it was grabbed; past the ends it gives less and less. */
    fun drag(distance: Double, bounds: IntRange, width: Double) {
        val day = grabbed - distance / scale
        val inside = day.coerceIn(bounds.first.toDouble(), bounds.last.toDouble())
        val past = (day - inside) * scale
        position = inside + past * 0.55 * width / (width + 0.55 * abs(past)) / scale
    }

    /** Where it would come to rest, let go at this many dp a second. */
    fun landing(velocity: Double): Double = position - velocity.coerceIn(-3000.0, 3000.0) * 0.325 / scale

    /** Moves it on by a frame, and tells whether there is more to come. */
    fun step(seconds: Double, reduceMotion: Boolean): Boolean {
        fun share(time: Double) = if (reduceMotion) 1.0 else 1 - exp(-seconds / time)
        if (!isHeld) position += (goal - position) * share(settle)
        scale *= exp(ln(goalScale / scale) * share(0.11))
        val isZoomed = abs(ln(goalScale / scale)) < 0.002
        if (isZoomed) scale = goalScale
        if (isHeld) return !isZoomed
        val isThere = abs(goal - position) * scale < 0.15
        if (isThere) position = goal
        return !(isThere && isZoomed)
    }

    companion object {
        /** Dp per day when it turns years, months and days. */
        val SCALES = listOf(30 / 365.25, 50 / 30.44, 38.0)
        private const val SETTLE = 0.13
    }
}
