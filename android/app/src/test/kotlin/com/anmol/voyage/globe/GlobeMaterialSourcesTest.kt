package com.anmol.voyage.globe

import com.anmol.voyage.data.SharedFiles
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class GlobeMaterialSourcesTest {

    @Test
    fun `ocean and solid fills use the SceneKit sun before relief`() {
        val shader = SharedFiles.file("shared/shaders/globe.glsl").readText()
        assertTrue(shader.contains("normalize(vec3(1.0, 1.0, 2.0))"))
        assertTrue(shader.contains("0.08 + 0.8 * max(0.0, dot(normal, sun))"))
        for (name in listOf("country", "ocean")) {
            val source = SharedFiles.file("android/app/src/main/materials/$name.mat").readText()
            assertTrue(source.contains("shared/shaders/globe.glsl"))
            assertTrue(source.contains("globeLight("))
        }
    }

    @Test
    fun `the outline shader looks for the tag the ring mesh writes`() {
        val source = SharedFiles.file("android/app/src/main/materials/outline.mat").readText()
        val declared = Regex("""const float RING_OUTER_TAG = ([0-9.]+);""").find(source)
        assertNotNull("outline.mat no longer declares RING_OUTER_TAG", declared)
        assertEquals(MarkerMeshes.RING_OUTER_TAG, declared!!.groupValues[1].toFloat())
    }
}
