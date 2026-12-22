package com.anmol.voyage.daily

import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.hypot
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
    val homeFrequency: Double = 10.0,
    val homeDamping: Double = 0.55,
    val gripFrequency: Double = 60.0,
    val reach: Double = 0.3,
    val pressForce: Double = 3.0,
    val lift: Double = 0.07,
    val sway: Double = 0.11,
    val hoverAngle: Double = 0.018,
    val hoverHeight: Double = 0.012,
) {
    companion object {
        val standard = PostcardTuning()

        /** Reduced motion: the card still follows a finger, but never moves by itself or bounces. */
        val calm = PostcardTuning(
            leanAngle = 0.0, tiltDamping = 1.0, homeDamping = 1.0, pressForce = 0.0,
            sway = 0.0, hoverAngle = 0.0, hoverHeight = 0.0,
        )
    }
}

@Serializable
data class PostcardPose(
    val x: Double = 0.0,
    val y: Double = 0.0,
    val z: Double = 0.0,
    val pitch: Double = 0.0,
    val yaw: Double = 0.0,
    val roll: Double = 0.0,
) {
    fun plus(change: PostcardPose, seconds: Double) = PostcardPose(
        x + change.x * seconds,
        y + change.y * seconds,
        z + change.z * seconds,
        pitch + change.pitch * seconds,
        yaw + change.yaw * seconds,
        roll + change.roll * seconds,
    )

    /** Where a point on the card, measured from its centre, is seen from three card widths away. */
    fun project(point: PostcardPoint): PostcardPoint {
        val flat = point.rotated(roll)
        val across = flat.x * cos(yaw)
        val depth = -flat.x * sin(yaw)
        val down = flat.y * cos(pitch) - depth * sin(pitch)
        val near = flat.y * sin(pitch) + depth * cos(pitch) + z
        val scale = VIEWING_DISTANCE / (VIEWING_DISTANCE - near)
        return PostcardPoint(x + across * scale, y + down * scale)
    }

    private companion object {
        const val VIEWING_DISTANCE = 3.0
    }
}

@Serializable
data class PostcardPoint(val x: Double = 0.0, val y: Double = 0.0) {
    fun rotated(angle: Double) = PostcardPoint(x * cos(angle) - y * sin(angle), x * sin(angle) + y * cos(angle))
}

private fun clamp(value: Double, limit: Double) = value.coerceIn(-limit, limit)

private fun spring(offset: Double, velocity: Double, frequency: Double, damping: Double) =
    frequency * frequency * offset - 2 * damping * frequency * velocity

/** A stiff card on springs. Touch and phone tilt only add forces, so either can take over mid-swing. */
class PostcardMotion(calm: Boolean = false) {
    private data class Grip(val anchor: PostcardPoint, val start: PostcardPoint, val pointer: PostcardPoint)

    private class Pull(
        val x: Double,
        val y: Double,
        val roll: Double = 0.0,
        val arm: PostcardPoint = PostcardPoint(),
        val pressed: Double = 0.0,
        val carried: Double = 0.0,
    )

    var pose = PostcardPose()
        private set
    private val tuning = if (calm) PostcardTuning.calm else PostcardTuning.standard
    private var velocity = PostcardPose()
    private var leaning = PostcardPoint()
    private var grip: Grip? = null
    private var time = 0.0

    /** Turns the face toward a direction, from -1 to 1 on each axis. */
    fun lean(point: PostcardPoint) {
        leaning = PostcardPoint(clamp(point.x, 1.0), clamp(point.y, 1.0))
    }

    /** Points are measured from the card's resting centre. */
    fun grab(point: PostcardPoint) {
        val anchor = PostcardPoint(point.x - pose.x, point.y - pose.y).rotated(-pose.roll)
        grip = Grip(anchor, start = point, pointer = point)
    }

    fun drag(point: PostcardPoint) {
        grip = grip?.copy(pointer = point)
    }

    fun release() {
        grip = null
    }

    fun advance(seconds: Double) {
        val frame = min(seconds, MAX_FRAME)
        val steps = ceil(frame / MAX_STEP).toInt()
        repeat(steps) { step(frame / steps) }
    }

    private fun step(dt: Double) {
        time += dt
        val pull = pull()

        val drift = tuning.hoverAngle
        val yaw = leaning.x * tuning.leanAngle + velocity.x * tuning.sway + drift * sin(time * 0.9)
        val pitch = -leaning.y * tuning.leanAngle - velocity.y * tuning.sway + drift * sin(time * 1.3 + 1)
        val height = tuning.lift * pull.carried + tuning.hoverHeight * sin(time * 1.1)
        val press = tuning.pressForce * pull.pressed

        val change = PostcardPose(
            x = pull.x,
            y = pull.y,
            z = spring(height - pose.z, velocity.z, tuning.tiltFrequency, 0.7) - press,
            pitch = tilt(pitch, pose.pitch, velocity.pitch) - (press * pull.arm.y * 12) / (tuning.aspect * tuning.aspect),
            yaw = tilt(yaw, pose.yaw, velocity.yaw) + press * pull.arm.x * 12,
            roll = tilt(0.0, pose.roll, velocity.roll) + pull.roll,
        )
        velocity = velocity.plus(change, dt)
        pose = pose.plus(velocity, dt)
    }

    private fun tilt(target: Double, angle: Double, speed: Double) =
        spring(clamp(target, MAX_ANGLE) - angle, speed, tuning.tiltFrequency, tuning.tiltDamping)

    private fun pull(): Pull {
        val grip = grip ?: return Pull(
            x = spring(-pose.x, velocity.x, tuning.homeFrequency, tuning.homeDamping),
            y = spring(-pose.y, velocity.y, tuning.homeFrequency, tuning.homeDamping),
        )
        val arm = grip.anchor.rotated(pose.roll)
        val moved = PostcardPoint(grip.pointer.x - grip.start.x, grip.pointer.y - grip.start.y)
        val distance = hypot(moved.x, moved.y)
        val resistance = tuning.reach / (tuning.reach + distance)
        val ax = spring(
            grip.start.x + moved.x * resistance - pose.x - arm.x,
            velocity.x - velocity.roll * arm.y, tuning.gripFrequency, 1.0,
        )
        val ay = spring(
            grip.start.y + moved.y * resistance - pose.y - arm.y,
            velocity.y + velocity.roll * arm.x, tuning.gripFrequency, 1.0,
        )

        // The force that gives the held point that acceleration, once the card is free to turn around it.
        val turn = 12 / (1 + tuning.aspect * tuning.aspect)
        val mass = 1 / (1 + turn * (arm.x * arm.x + arm.y * arm.y))
        val along = turn * (arm.x * ax + arm.y * ay)
        val x = mass * (ax + arm.x * along)
        val y = mass * (ay + arm.y * along)
        val carried = min(1.0, distance / LIFT_DISTANCE)
        return Pull(x, y, turn * (arm.x * y - arm.y * x), arm, pressed = 1 - carried, carried = carried)
    }

    private companion object {
        const val MAX_STEP = 1.0 / 240
        const val MAX_FRAME = 1.0 / 15
        const val MAX_ANGLE = 0.4
        const val LIFT_DISTANCE = 0.12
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
                pose.x - offset * 0.6, pose.y + offset, cos(pose.yaw) * spread, cos(pose.pitch) * spread, opacity,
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
