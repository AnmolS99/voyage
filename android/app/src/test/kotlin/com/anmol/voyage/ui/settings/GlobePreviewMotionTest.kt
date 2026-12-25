package com.anmol.voyage.ui.settings

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** iOS's `GlobePreviewTests` pins the same behavior. */
class GlobePreviewMotionTest {

    private val home = GlobePreviewMotion.HOME
    private val motion = GlobePreviewMotion()

    @Test
    fun `the surface follows the finger`() {
        motion.dragBy(0.5f, 0.25f)
        assertEquals(home.longitude - Math.toDegrees(0.5), motion.camera.longitude, 1e-4)
        assertEquals(home.latitude + Math.toDegrees(0.25), motion.camera.latitude, 1e-4)
    }

    @Test
    fun `the globe never tips over a pole`() {
        motion.dragBy(0f, 9f)
        assertEquals(72.0, motion.camera.latitude, 1e-4)
        motion.dragBy(0f, -9f)
        assertEquals(-72.0, motion.camera.latitude, 1e-4)
    }

    @Test
    fun `a flick coasts on until caught`() {
        motion.fling(1f, 0f)
        motion.advance(0.1f)
        assertTrue(motion.isCoasting)
        assertEquals(home.longitude - Math.toDegrees(0.1), motion.camera.longitude, 1e-3)

        motion.hold()
        assertFalse(motion.isCoasting)
    }
}
