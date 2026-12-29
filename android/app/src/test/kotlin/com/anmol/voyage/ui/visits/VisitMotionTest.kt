package com.anmol.voyage.ui.visits

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Mirrors the dial's and the page's motion tests in iOS's `VisitDatesTests` and `VisitTests`. */
class VisitMotionTest {
    private val size = Size(400f, 800f)

    @Test
    fun `the dial comes to rest on its goal`() {
        val motion = VisitDialMotion(day = 100, precision = 1)
        motion.aim(400, precision = 3)
        var frames = 0
        while (motion.step(1.0 / 60, reduceMotion = false) && frames < 600) frames++
        assertTrue(frames < 180)
        assertEquals(400.0, motion.position, 0.0)
        assertEquals(VisitDialMotion.SCALES[2], motion.scale, 0.001)
    }

    @Test
    fun `the dial gives past its ends`() {
        val motion = VisitDialMotion(day = 0, precision = 3)
        motion.grab()
        motion.drag(-38.0 * 10, -100..0, width = 380.0)
        assertTrue(motion.position > 0 && motion.position < 6)
        assertEquals(motion.position, motion.landing(0.0), 0.0)
        assertTrue(motion.landing(1000.0) < motion.position)
    }

    @Test
    fun `the open page can be turned around`() {
        val card = VisitPageMotion.card(Rect(Offset(20f, 300f), VisitCardLayout.size))
        val motion = VisitPageMotion(card, photo = 1)
        motion.go(VisitPageMotion.open(size), isOpening = true)
        repeat(6) { motion.step(1f / 60, reduceMotion = false) }
        assertTrue(motion.place.progress in 0.05f..0.95f)
        motion.go(card, isOpening = false)
        var frames = 0
        while (motion.step(1f / 60, reduceMotion = false) && frames < 300) frames++
        assertTrue(frames < 120)
        assertEquals(card, motion.place)
        assertEquals(1f, motion.photo)
    }

    @Test
    fun `a pulled page shrinks under the finger`() {
        val pulled = VisitPageMotion.pulled(Offset(0f, 400f), grip = 0.5f, size)
        assertEquals(316f, pulled.frame.width, 0.01f)
        assertEquals(200f, pulled.frame.center.x, 0.01f)
        assertEquals(344f, pulled.frame.top, 0.01f)
        assertEquals(0.75f, pulled.progress, 0.01f)
    }
}
