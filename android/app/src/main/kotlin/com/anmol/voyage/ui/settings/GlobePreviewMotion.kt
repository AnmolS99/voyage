package com.anmol.voyage.ui.settings

import com.anmol.voyage.globe.GlobeCamera
import com.anmol.voyage.globe.GlobeInertia

/** Where the preview globe is turned to, and its coast after a flick. iOS `GlobePreviewPose`. */
internal class GlobePreviewMotion {

    var camera = HOME
        private set

    private val inertia = GlobeInertia()

    val isCoasting: Boolean get() = inertia.isActive

    fun hold() = inertia.reset()

    /**
     * Turns the globe under a finger moving by [x], [y]. Distances are in globe
     * radii, an arc of one per radian, so the middle of the globe stays under it.
     */
    fun dragBy(x: Float, y: Float) {
        camera = camera.rotatedBy(
            deltaLatitude = Math.toDegrees(y.toDouble()),
            deltaLongitude = -Math.toDegrees(x.toDouble()),
        )
    }

    /** Lets go at a finger speed of [x], [y] globe radii per second. */
    fun fling(x: Float, y: Float) {
        inertia.latitude = Math.toDegrees(y.toDouble()).toFloat()
        inertia.longitude = -Math.toDegrees(x.toDouble()).toFloat()
    }

    fun advance(dt: Float) {
        camera = inertia.step(dt, camera)
    }

    companion object {
        /** The pose of the stills from `scripts/generate_globe_previews.py`. */
        val HOME = GlobeCamera(latitude = 20.0, longitude = 15.0)
    }
}
