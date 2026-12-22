package com.anmol.voyage.daily

import com.anmol.voyage.data.SharedFiles
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** `shared/fixtures/postcard_motion.json`, which iOS's `PostcardMotionTests` and the website read too. */
class PostcardMotionTest {
    @Serializable
    private data class Event(val frame: Int, val type: String, val x: Double = 0.0, val y: Double = 0.0)

    @Serializable
    private data class Sample(val frame: Int, val pose: PostcardPose, val light: PostcardLight)

    @Serializable
    private data class Case(val name: String, val calm: Boolean, val events: List<Event>, val poses: List<Sample>)

    @Serializable
    private data class Turn(val x: Double, val y: Double, val frames: Int, val lean: PostcardPoint)

    @Serializable
    private data class Fixture(val tuning: PostcardTuning, val frameRate: Double, val cases: List<Case>, val phoneTilt: List<Turn>)

    private val fixture = Json.decodeFromString<Fixture>(SharedFiles.file("shared/fixtures/postcard_motion.json").readText())

    @Test
    fun tuningMatchesTheFixture() = assertEquals(fixture.tuning, PostcardTuning.standard)

    @Test
    fun motionAndLightMatchTheFixture() = fixture.cases.forEach { case ->
        val motion = PostcardMotion(case.calm)
        repeat(case.poses.last().frame) { frame ->
            case.events.filter { it.frame == frame }.forEach {
                val point = PostcardPoint(it.x, it.y)
                when (it.type) {
                    "lean" -> motion.lean(point)
                    "grab" -> motion.grab(point)
                    "drag" -> motion.drag(point)
                    else -> motion.release()
                }
            }
            motion.advance(1 / fixture.frameRate)
            case.poses.find { it.frame == frame + 1 }?.let {
                val place = "${case.name}, frame ${it.frame}"
                assertClose(place, numbers(it.pose), numbers(motion.pose))
                assertClose("light: $place", numbers(it.light), numbers(PostcardLight.of(motion.pose)))
            }
        }
    }

    @Test
    fun phoneTiltMatchesTheFixture() = fixture.phoneTilt.forEach {
        val tilt = PhoneTilt()
        repeat(it.frames) { _ -> tilt.turn(PostcardPoint(it.x, it.y), 1 / fixture.frameRate) }
        assertClose("$it", listOf(it.lean.x, it.lean.y), listOf(tilt.lean.x, tilt.lean.y))
    }

    @Test
    fun theTopAndRightEdgesTurnAwayTogether() {
        val corner = PostcardPoint(0.5, -0.625)
        assertEquals(corner, PostcardPose().project(corner))
        val pitched = PostcardPose(pitch = 0.2)
        assertTrue(pitched.project(PostcardPoint(0.5, -0.625)).x < pitched.project(PostcardPoint(0.5, 0.625)).x)
        val turned = PostcardPose(yaw = 0.2)
        assertTrue(turned.project(PostcardPoint(0.5, 0.625)).y < turned.project(PostcardPoint(-0.5, 0.625)).y)
    }

    private fun numbers(pose: PostcardPose) = with(pose) { listOf(x, y, z, pitch, yaw, roll) }

    private fun numbers(light: PostcardLight) =
        listOf(light.contact, light.cast).flatMap { listOf(it.x, it.y, it.scaleX, it.scaleY, it.opacity) } +
            with(light.sheen) { listOf(x, y, opacity) } + light.shade

    private fun assertClose(place: String, expected: List<Double>, actual: List<Double>) =
        expected.zip(actual).forEach { (a, b) -> assertEquals(place, a, b, 1e-6) }
}
