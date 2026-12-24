package com.anmol.voyage.daily

import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlinx.serialization.Serializable

// Ported from web/src/scripts/daily/postcard-motion.ts; shared/fixtures/postcard_motion.json pins every port.
/** Lengths are in card widths, angles in radians, time in seconds. x points right, y down, z at the viewer. */
@Serializable
data class PostcardTuning(
    val aspect: Double = 1.25,
    val leanAngle: Double = 0.14,
    val tiltFrequency: Double = 10.0,
    val tiltDamping: Double = 0.7,
    val pressForce: Double = 3.0,
    val hoverAngle: Double = 0.018,
    val hoverHeight: Double = 0.012,
) {
    companion object {
        val standard = PostcardTuning()

        /** Reduced motion: the card stays still. */
        val calm = PostcardTuning(leanAngle = 0.0, pressForce = 0.0, hoverAngle = 0.0, hoverHeight = 0.0)
    }
}

@Serializable
data class PostcardPose(
    val z: Double = 0.0,
    val pitch: Double = 0.0,
    val yaw: Double = 0.0,
) {
    fun plus(change: PostcardPose, seconds: Double) = PostcardPose(
        z + change.z * seconds,
        pitch + change.pitch * seconds,
        yaw + change.yaw * seconds,
    )

    /** Where a point on the card, measured from its centre, is seen from three card widths away. */
    fun project(point: PostcardPoint): PostcardPoint {
        val across = point.x * cos(yaw)
        val depth = -point.x * sin(yaw)
        val down = point.y * cos(pitch) - depth * sin(pitch)
        val near = point.y * sin(pitch) + depth * cos(pitch) + z
        val scale = VIEWING_DISTANCE / (VIEWING_DISTANCE - near)
        return PostcardPoint(across * scale, down * scale)
    }

    private companion object {
        const val VIEWING_DISTANCE = 3.0
    }
}

@Serializable
data class PostcardPoint(val x: Double = 0.0, val y: Double = 0.0)

private fun clamp(value: Double, limit: Double) = value.coerceIn(-limit, limit)

private fun spring(offset: Double, velocity: Double, frequency: Double, damping: Double) =
    frequency * frequency * offset - 2 * damping * frequency * velocity

/** A stiff card on springs. Touch and phone tilt only add forces, so either can take over mid-swing. */
class PostcardMotion(calm: Boolean = false) {
    var pose = PostcardPose()
        private set
    private val tuning = if (calm) PostcardTuning.calm else PostcardTuning.standard
    private var velocity = PostcardPose()
    private var leaning = PostcardPoint()
    private var pressed: PostcardPoint? = null
    private var time = 0.0

    /** Turns the face toward a direction, from -1 to 1 on each axis. */
    fun lean(point: PostcardPoint) {
        leaning = PostcardPoint(clamp(point.x, 1.0), clamp(point.y, 1.0))
    }

    /** Dips the card at a point measured from its centre. */
    fun press(point: PostcardPoint) {
        pressed = point
    }

    fun release() {
        pressed = null
    }

    fun advance(seconds: Double) {
        val frame = min(seconds, MAX_FRAME)
        val steps = ceil(frame / MAX_STEP).toInt()
        repeat(steps) { step(frame / steps) }
    }

    private fun step(dt: Double) {
        time += dt

        val drift = tuning.hoverAngle
        val yaw = leaning.x * tuning.leanAngle + drift * sin(time * 0.9)
        val pitch = -leaning.y * tuning.leanAngle + drift * sin(time * 1.3 + 1)
        val height = tuning.hoverHeight * sin(time * 1.1)
        val press = if (pressed == null) 0.0 else tuning.pressForce
        val arm = pressed ?: PostcardPoint()

        val change = PostcardPose(
            z = spring(height - pose.z, velocity.z, tuning.tiltFrequency, 0.7) - press,
            pitch = tilt(pitch, pose.pitch, velocity.pitch) - (press * arm.y * 12) / (tuning.aspect * tuning.aspect),
            yaw = tilt(yaw, pose.yaw, velocity.yaw) + press * arm.x * 12,
        )
        velocity = velocity.plus(change, dt)
        pose = pose.plus(velocity, dt)
    }

    private fun tilt(target: Double, angle: Double, speed: Double) =
        spring(target - angle, speed, tuning.tiltFrequency, tuning.tiltDamping)

    private companion object {
        const val MAX_STEP = 1.0 / 240
        const val MAX_FRAME = 1.0 / 15
    }
}

/** Matte paper lit from the upper right, with its shadows on the page below. Opacities are of the shadow at rest. */
@Serializable
data class PostcardLight(val contact: Shadow, val cast: Shadow, val sheen: Sheen, val shade: Double) {
    @Serializable
    data class Shadow(val x: Double, val y: Double, val scaleX: Double, val scaleY: Double, val opacity: Double)

    @Serializable
    data class Sheen(val x: Double, val y: Double, val opacity: Double)

    companion object {
        fun of(pose: PostcardPose): PostcardLight {
            val height = max(0.0, pose.z)
            val facing = pose.yaw * 0.6 + pose.pitch * 0.8
            fun shadow(offset: Double, spread: Double, opacity: Double) = Shadow(
                -offset * 0.6, offset, cos(pose.yaw) * spread, cos(pose.pitch) * spread, opacity,
            )
            return PostcardLight(
                contact = shadow(0.012 + height * 0.2, 1.0, max(0.0, 1 - height * 8)),
                cast = shadow(0.045 + height * 0.7, 1 + height * 0.3, 1.0),
                sheen = Sheen(0.264 + pose.yaw * 2.64, -0.33 - pose.pitch * 3.3, max(0.0, 0.1 + facing * 0.5)),
                shade = max(0.0, -facing * 0.3),
            )
        }
    }
}

/** Keeps the card still while the phone turns around it. The turn fades, so any way of holding the phone becomes level. */
class PhoneTilt {
    private var angle = PostcardPoint()

    val lean get() = PostcardPoint(-angle.y / RANGE, -angle.x / RANGE)

    /** Turn rates in radians per second: x about the screen's width, y about its height, pointing up. */
    fun turn(rate: PostcardPoint, seconds: Double) {
        val fade = exp(-seconds / MEMORY)
        angle = PostcardPoint(
            clamp((angle.x + rate.x * seconds) * fade, RANGE),
            clamp((angle.y + rate.y * seconds) * fade, RANGE),
        )
    }

    private companion object {
        const val RANGE = 0.3
        const val MEMORY = 2.5
    }
}
