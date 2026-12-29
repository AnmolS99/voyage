package com.anmol.voyage.ui.visits

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.pow

/**
 * The page a card grows into: where it is on screen, how far it is open and which
 * photo it shows, each on its own spring. It can be caught and turned around
 * anywhere on the way — iOS's `VisitPageMotion`, with the same tests. In dp.
 */
internal class VisitPageMotion(place: Place, photo: Int) {

    /** @param progress 0 is the card, 1 the full page. */
    data class Place(val frame: Rect, val radius: Float, val progress: Float)

    var place by mutableStateOf(place)
        private set

    /** The photo on show, with how far it is dragged to the next. */
    var photo by mutableFloatStateOf(photo.toFloat())
        private set

    /** Whether it is open, or on its way there. */
    var isOpening = true
        private set
    var isMoving = false
        private set
    private var target = valuesOf(place) + photo.toFloat()
    private val velocity = FloatArray(7)

    fun go(place: Place, isOpening: Boolean, down: Float = 0f) {
        velocity.fill(0f, 0, 6)
        velocity[1] = down.coerceIn(-2000f, 2000f)
        turn(place, isOpening)
    }

    /** Changes course but keeps its speed. */
    fun turn(place: Place, isOpening: Boolean) {
        this.isOpening = isOpening
        valuesOf(place).copyInto(target)
        isMoving = true
    }

    fun showPhoto(index: Int, velocity: Float = 0f) {
        target[6] = index.toFloat()
        this.velocity[6] = velocity
        isMoving = true
    }

    fun hold(place: Place) {
        this.place = place
        isMoving = false
    }

    fun hold(photo: Float) {
        this.photo = photo
    }

    /** Moves it on by a frame, and tells whether there is more to come. */
    fun step(seconds: Float, reduceMotion: Boolean): Boolean {
        var values = valuesOf(place) + photo
        var isThere = true
        val part = seconds.coerceAtMost(0.034f) / 4
        for (index in values.indices) {
            repeat(4) {
                velocity[index] += (STIFFNESS * (target[index] - values[index]) - FRICTION * velocity[index]) * part
                values[index] += velocity[index] * part
            }
            val isShare = index > 4
            if (abs(target[index] - values[index]) > (if (isShare) 0.002f else 0.3f) ||
                abs(velocity[index]) > (if (isShare) 0.02f else 4f)
            ) {
                isThere = false
            }
        }
        if (isThere || reduceMotion) {
            values = target.copyOf()
            velocity.fill(0f)
            isThere = true
        }
        place = Place(
            Rect(Offset(values[0], values[1]), Size(values[2].coerceAtLeast(0f), values[3].coerceAtLeast(0f))),
            radius = values[4].coerceAtLeast(0f),
            progress = values[5],
        )
        photo = values[6]
        isMoving = !isThere
        return isMoving
    }

    companion object {
        private const val RESPONSE = 0.42f
        private const val DAMPING = 0.88f
        private val STIFFNESS = (2 * PI.toFloat() / RESPONSE).pow(2)
        private const val FRICTION = 4 * PI.toFloat() * DAMPING / RESPONSE

        fun card(frame: Rect) = Place(frame, VisitCardLayout.CORNER_RADIUS, 0f)

        fun open(size: Size) = Place(Rect(Offset.Zero, size), 0f, 1f)

        /** The open page pulled down: it shrinks under the finger that holds it. */
        fun pulled(pull: Offset, grip: Float, size: Size): Place {
            val share = (pull.y / size.height).coerceIn(0f, 1f)
            val scale = 1 - 0.42f * share
            val corner = Offset(size.width * (1 - scale) * grip + pull.x, pull.y * if (pull.y < 0) 0.25f else 0.86f)
            return Place(Rect(corner, size * scale), (share * 8).coerceAtMost(1f) * VisitCardLayout.CORNER_RADIUS, 1 - 0.5f * share)
        }

        private fun valuesOf(place: Place) = with(place) {
            floatArrayOf(frame.left, frame.top, frame.width, frame.height, radius, progress)
        }
    }
}
