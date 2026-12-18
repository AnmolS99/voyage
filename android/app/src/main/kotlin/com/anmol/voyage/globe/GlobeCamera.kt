package com.anmol.voyage.globe

import com.anmol.voyage.data.CountryHitTester
import com.anmol.voyage.data.LatLon

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.tan

/**
 * Where the camera is and what a screen tap points at.
 *
 * Kept separate from the renderer for the same reason `MapProjection` is kept
 * out of `WorldMap`: the projection and its inverse have to agree, and the only
 * way to be sure is to test them against each other without a GPU.
 *
 * The camera orbits a globe of radius 1 at the origin. [latitude] and
 * [longitude] are the point on the sphere the camera looks straight down at, so
 * they read the same way as the coordinates everywhere else in the app, and
 * [distance] is the camera's distance from the center — matching iOS's
 * `GlobeState.zoomLevel` and its 1.1…10.0 clamps.
 */
data class GlobeCamera(
    val latitude: Double = 20.0,
    val longitude: Double = 0.0,
    val distance: Float = DEFAULT_DISTANCE,
) {

    /** The camera's position in world space. */
    val position: Vec3d
        get() {
            // The inverse of PolygonTriangulator.latLonToSphere, at `distance`
            // instead of on the surface, so the looked-at point stays centered.
            val latRad = latitude * PI / 180.0
            val lonRad = -longitude * PI / 180.0
            return Vec3d(
                x = distance * cos(latRad) * cos(lonRad),
                y = distance * sin(latRad),
                z = distance * cos(latRad) * sin(lonRad),
            )
        }

    /** Applies a drag, in degrees, clamping latitude so the globe never flips over. */
    fun rotatedBy(deltaLatitude: Double, deltaLongitude: Double): GlobeCamera =
        at(latitude + deltaLatitude, longitude + deltaLongitude, distance)

    /**
     * Advances the idle spin by [dt] seconds.
     *
     * iOS turns its globe node a full circle every 60 seconds; here the globe is
     * fixed and the camera orbits, so the same motion is the camera's longitude
     * running backwards at [AUTO_ROTATION_DEGREES_PER_SECOND]. Rotating the globe
     * about its polar axis and moving the camera the other way around it are the
     * same picture, and the direction is the one Earth actually turns: new land
     * arrives at the left limb.
     */
    fun autoRotated(dt: Float): GlobeCamera =
        rotatedBy(0.0, -AUTO_ROTATION_DEGREES_PER_SECOND * dt)

    /** Applies a pinch. [scale] > 1 zooms in, matching Compose's gesture convention. */
    fun zoomedBy(scale: Float): GlobeCamera = at(latitude, longitude, distance / scale)

    /**
     * Applies a one-finger zoom drag: [dragDp] of vertical finger travel since a
     * drag that began at [startDistance].
     *
     * Measured from where the drag started rather than stepped frame by frame,
     * as iOS's `handleDoubleTapDrag` measures from `doubleTapDragStartDistance`.
     * That is what makes the gesture reversible: dragging back to where the
     * finger went down puts the zoom back exactly where it was, which a sequence
     * of incremental steps through the distance clamps would not.
     *
     * Dragging **down** zooms in. This is the one part of the gesture that is
     * deliberately not a port — iOS moves the camera the other way, and down-to-
     * zoom-in is what Google Maps does on Android, so it is the direction a
     * finger arrives here already expecting.
     */
    fun zoomDraggedBy(startDistance: Float, dragDp: Float): GlobeCamera =
        at(latitude, longitude, startDistance - dragDp * ZOOM_DRAG_DISTANCE_PER_DP)

    /**
     * Degrees of rotation per dp of finger travel — iOS's pan curve, ported.
     *
     * Speed grows with the square of camera distance so the globe stays quick to
     * spin when zoomed out. That falloff alone overshoots close in, though,
     * because the on-screen arc a rotation sweeps grows as
     * `1 / (distance - radius)`: at the minimum distance the surface ran ahead of
     * the finger. Zoomed in past [DEFAULT_DISTANCE] the speed is therefore capped
     * at finger tracking, and the cap tightens to [FULL_ZOOM_TRACKING_FACTOR] of
     * finger speed at the closest zoom, ramping back to 1:1 by the reference
     * distance so the extra damping lands where fine control matters. Both
     * branches agree at the reference distance, so speed is continuous.
     *
     * Per *dp*, not per pixel: iOS's constants are radians per point, and a point
     * and a dp are the same physical size, so the globe moves the same distance
     * under the same finger travel on both platforms regardless of screen
     * density. This replaced a projection-derived speed that was correct in its
     * own terms and about 2.4x slower than iOS at the default zoom — matching the
     * feel matters more here than deriving it, since the constants below are what
     * was actually tuned against a finger.
     *
     * iOS `GlobeView.Coordinator.panRotationSpeed`.
     */
    val degreesPerDp: Double
        get() = Math.toDegrees(panRadiansPerDp(distance).toDouble())

    /**
     * Turns a tap into a point on the globe, or null if it missed.
     *
     * The ray is built for the same perspective projection the renderer uses,
     * then handed to [PolygonTriangulator.raySphereSurfaceDirection] — the
     * analytic intersection ported from iOS PR #50, rather than a mesh hit-test
     * that oblique rays would strike on the raised fills first.
     */
    fun latLonAt(x: Float, y: Float, viewportWidth: Float, viewportHeight: Float): LatLon? {
        if (viewportWidth <= 0f || viewportHeight <= 0f) return null

        // Normalized device coordinates: -1…1, y up.
        val ndcX = (2.0 * x / viewportWidth) - 1.0
        val ndcY = 1.0 - (2.0 * y / viewportHeight)

        val aspect = viewportWidth / viewportHeight
        val tanHalfFov = tan(FOV_RADIANS / 2.0)

        val eye = position
        val forward = (Vec3d(0.0, 0.0, 0.0) - eye).normalized()
        val worldUp = Vec3d(0.0, 1.0, 0.0)
        val right = forward.cross(worldUp).normalized()
        val up = right.cross(forward).normalized()

        // Filament's FOV is vertical, matching iOS's 45° fieldOfView.
        val direction = forward +
            right * (ndcX * tanHalfFov * aspect) +
            up * (ndcY * tanHalfFov)

        val surface = PolygonTriangulator.raySphereSurfaceDirection(eye, direction) ?: return null
        return PolygonTriangulator.sphereToLatLon(surface)
    }

    /**
     * How many world units one screen pixel covers, at the globe's near face.
     *
     * This is what lets the markers be measured in `dp` like the flat map's:
     * multiply a pixel size by this and the resulting world size covers those
     * pixels at the current zoom. Distinct from [screenScale], which is a
     * *ratio* against the default distance and is what the borders use — a
     * border has a base world width to scale, a marker has a target pixel size
     * to hit.
     */
    fun pixelSizeInWorld(viewportHeight: Float): Float {
        if (viewportHeight <= 0f) return 0f
        // The globe's near face is (distance - radius) in front of the camera,
        // where the viewport spans 2·tan(fov/2)·depth world units.
        val depth = (distance - GLOBE_RADIUS).coerceAtLeast(0f)
        return (2.0 * tan(FOV_RADIANS / 2.0) * depth / viewportHeight).toFloat()
    }

    /**
     * How far a microstate's dot reaches from its center, in world units — both
     * the size it is drawn at and how far from it a tap still lands on it.
     *
     * Fixed on the globe, as iOS's is: the dot covers
     * [CountryHitTester.POINT_HIT_RADIUS] of arc at every zoom, so it grows with
     * the land around it instead of shrinking against it, and what is drawn is
     * exactly what can be tapped. Zoomed out, where that arc becomes a speck,
     * it holds at [minRadiusPx] on screen instead, so it never gets harder to
     * find with a finger.
     */
    fun dotRadiusInWorld(minRadiusPx: Float, viewportHeight: Float): Float =
        maxOf(DOT_RADIUS, minRadiusPx * pixelSizeInWorld(viewportHeight))

    /**
     * The capital seal's outer radius, in world units.
     *
     * Sized on the globe rather than on screen, so it reads as printed on the
     * surface, but not left to perspective alone: on screen it goes as
     * `screenScale^-0.15`, growing gently as the camera closes in — 8x closer
     * draws it about 1.4x larger — so it neither shrinks to a speck framing
     * Russia nor swamps a microstate. iOS `GlobeView.Coordinator`'s
     * `capitalMarkerRadius` and `capitalMarkerScale`, exactly.
     */
    val capitalMarkerRadius: Float
        get() = CAPITAL_MARKER_RADIUS * screenScale.pow(CAPITAL_MARKER_ZOOM_EXPONENT)

    /**
     * How much to shrink world-sized decorations so they keep a constant size on
     * screen — today the border outlines, and whatever else the globe grows.
     *
     * Perspective makes anything on the globe's near face cover a span
     * proportional to `1 / (distance - radius)`, so a world-space width has to
     * scale by the inverse to look unchanged. 1.0 at the default distance.
     *
     * The lower clamp is the scale at the closest zoom, so it never binds inside
     * the usable range: width stays constant all the way down rather than the
     * outlines fattening once past a floor. iOS
     * `GlobeView.Coordinator.screenScale` and its clamp, exactly.
     */
    val screenScale: Float
        get() {
            val minimum = rawScreenScale(MIN_DISTANCE)
            return rawScreenScale(distance).coerceIn(minimum, 1.0f)
        }

    /**
     * Whether a mesh with this bounding sphere lies entirely beyond the globe's
     * horizon — everything it draws is on the far side and hidden by the globe.
     *
     * A point p on the unit sphere is visible from a camera at distance d iff
     * `dot(p, camDir) >= 1/d`. For a bounding sphere (center c, radius r),
     * `dot(p, camDir) <= dot(c, camDir) + r` for every point it contains, so the
     * whole mesh is safely behind the horizon once that upper bound falls below
     * it. Ported from iOS `cullFarSideOutlineSectors`, [HORIZON_MARGIN] included
     * to keep sectors from popping right at the limb.
     *
     * Conservative by construction: it can answer false for a mesh that happens
     * to be invisible, never true for one with a visible vertex.
     */
    fun isBeyondHorizon(center: Vec3, boundingRadius: Float): Boolean {
        if (distance <= 1.0f) return false
        // The camera orbits a globe fixed at the origin, so its position *is*
        // its direction from the globe's center, once normalized.
        val eye = position.normalized()
        val dot = center.x * eye.x + center.y * eye.y + center.z * eye.z
        return dot + boundingRadius < 1.0 / distance - HORIZON_MARGIN
    }

    companion object {
        /**
         * Where the camera starts: the pose the globe has when the app opens and
         * the idle spin begins, and the one re-selecting Home turns it back to.
         */
        val HOME = GlobeCamera()

        /**
         * A camera at a place, with every limit already applied: latitude
         * clamped short of the pole, longitude wrapped into ±180°, distance
         * clamped to the zoom range.
         *
         * The one way to build a camera from raw numbers, so a drag, a pinch and
         * a flight cannot each end up with their own idea of the limits.
         */
        fun at(latitude: Double, longitude: Double, distance: Float) = GlobeCamera(
            latitude = latitude.coerceIn(-MAX_LATITUDE, MAX_LATITUDE),
            longitude = wrapLongitude(longitude),
            distance = distance.coerceIn(MIN_DISTANCE, MAX_DISTANCE),
        )

        /**
         * How far from the globe's center the camera must sit for a country to
         * fill the view: a cap of [radiusDegrees] around [latitude], fitted to
         * the narrower axis of a viewport [aspect] (width ÷ height) wide.
         *
         * A point θ from the view's center is seen at α off-axis, where
         * tan α = sin θ / (d − cos θ); solving that for d with tan α at
         * [FIT_MARGIN] of the narrower half-field of view gives the distance.
         * A camera can't tilt past [MAX_LATITUDE], so a cap centered beyond it
         * is widened by the shortfall — the camera looks at it from the side.
         *
         * Clamped to [MIN_FIT_DISTANCE]..[MAX_FIT_DISTANCE]: a microstate still
         * shows its neighbors, and nothing pulls back to the zoom-out limit.
         * The same formula and constants as iOS `GlobeState.distanceToFit`;
         * `GlobeCameraTest` and `CountryFocusTests` pin the same distances.
         */
        fun distanceToFit(
            radiusDegrees: Double,
            latitude: Double,
            aspect: Float,
            margin: Double = FIT_MARGIN,
            furthest: Float = MAX_FIT_DISTANCE,
        ): Float {
            val shortfall = (abs(latitude) - MAX_LATITUDE).coerceAtLeast(0.0)
            val theta = Math.toRadians(radiusDegrees + shortfall)
            val tanHalf = tan(FOV_RADIANS / 2.0) * min(1.0, aspect.toDouble()) * margin
            val distance = cos(theta) + sin(theta) / tanHalf
            return distance.toFloat().coerceIn(MIN_FIT_DISTANCE, furthest)
        }

        /**
         * [distanceToFit] for a whole route: more room around it, and as far back as
         * the zoom goes, since its ends can be half a world apart.
         */
        fun distanceToFitRoute(radiusDegrees: Double, latitude: Double, aspect: Float): Float =
            distanceToFit(radiusDegrees, latitude, aspect, ROUTE_FIT_MARGIN, MAX_DISTANCE)

        /**
         * How much to shrink the globe when only [visibleHeight] of a [width] × [height]
         * view is uncovered, such as above the keyboard: not at all until that is
         * shorter than the view's narrower side, which is what the globe is fitted to.
         * iOS `GlobeCamera.coveredScale`.
         */
        fun coveredScale(width: Float, height: Float, visibleHeight: Float): Float =
            min(1f, visibleHeight / min(width, height))

        /** Share of the narrower half-field of view a selected country may span. */
        const val FIT_MARGIN = 0.85

        /** Share of the narrower half-field of view a route may span. */
        const val ROUTE_FIT_MARGIN = 0.75

        /** Closest a selection flies in: Luxembourg, Vatican City, every microstate dot. */
        const val MIN_FIT_DISTANCE = 1.25f

        /** Furthest a selection pulls back: Russia in portrait lands just inside it. */
        const val MAX_FIT_DISTANCE = 4.8f

        /** Keeps the horizon test from popping meshes right at the limb. */
        const val HORIZON_MARGIN = 0.02

        /** The globe's own radius; the ocean sphere is built at exactly this. */
        const val GLOBE_RADIUS = 1.0f

        /**
         * A microstate dot's radius in world units: [CountryHitTester.POINT_HIT_RADIUS]
         * of arc, about 0.014 — the radius of iOS's `SCNCylinder` dot outline.
         */
        private val DOT_RADIUS =
            (Math.toRadians(CountryHitTester.POINT_HIT_RADIUS) * GLOBE_RADIUS).toFloat()

        /**
         * A dot's ring width as a fraction of its radius: iOS's 0.012…0.014
         * `SCNTube` around a 0.014 dot.
         */
        const val DOT_RING_RATIO = 0.002f / 0.014f

        /** How much wider selection makes the ring, outward: iOS's tube out to 0.0155. */
        const val DOT_SELECTED_RING_GROWTH = 0.0035f / 0.002f

        private fun rawScreenScale(distance: Float): Float =
            (distance - GLOBE_RADIUS) / (DEFAULT_DISTANCE - GLOBE_RADIUS)

        /** Matches iOS `SCNCamera.fieldOfView = 45`. */
        const val FOV_DEGREES = 45.0
        private const val FOV_RADIANS = FOV_DEGREES * PI / 180.0

        /** The capital seal's radius at the default distance — iOS `capitalMarkerRadius`. */
        const val CAPITAL_MARKER_RADIUS = 0.015f

        /** How much of the zoom the seal follows — iOS `capitalMarkerScale`'s exponent. */
        const val CAPITAL_MARKER_ZOOM_EXPONENT = 0.85f

        /** iOS `GlobeState.zoomLevel` and its starting value. */
        const val DEFAULT_DISTANCE = 4.0f

        /** iOS `GlobeState.minCameraDistance`. */
        const val MIN_DISTANCE = 1.1f

        /**
         * How far out the globe can be pushed.
         *
         * Far enough that the whole world is in frame — the globe still spans
         * about 40% of the screen's height — and no further: past this it is a
         * small ball in a lot of empty space. Decided here and adopted by iOS,
         * whose pinch used to stop at 8.0; `GlobeState.maxCameraDistance` is now
         * this value and `voyageTests.testZoomRangeMatchesAndroid` pins it,
         * so changing it is a two-platform change.
         */
        const val MAX_DISTANCE = 6.0f

        /**
         * How far from the equator a drag can tilt the camera. iOS's
         * `±.pi / 2.5` clamp on `currentRotationX`, in degrees.
         *
         * Well short of the poles, which the view basis needs anyway: at exactly
         * ±90° the camera's forward vector is parallel to the world up vector and
         * the basis collapses.
         */
        const val MAX_LATITUDE = 72.0

        /**
         * How fast an untouched globe turns. iOS runs `rotateBy(y: 2π)` over 60
         * seconds, which is this.
         */
        const val AUTO_ROTATION_DEGREES_PER_SECOND = 360.0 / 60.0

        /**
         * How much camera distance one dp of vertical travel covers in a
         * one-finger zoom drag. iOS `handleDoubleTapDrag`'s `zoomSpeed`.
         *
         * Per *dp* for the reason [degreesPerDp] gives: a dp and an iOS point
         * are the same physical size, so the same finger travel covers the same
         * zoom range on both platforms. Only the sign differs — see
         * [zoomDraggedBy].
         */
        const val ZOOM_DRAG_DISTANCE_PER_DP = 0.01f

        /** Radians of rotation per point of finger travel at [DEFAULT_DISTANCE]. */
        private const val BASE_PAN_SPEED = 0.005f

        /**
         * Fraction of finger speed the globe tracks at when fully zoomed in.
         * Below 1.0 the surface deliberately lags the finger, trading 1:1 feel
         * for finer control when a single country fills the screen.
         */
        private const val FULL_ZOOM_TRACKING_FACTOR = 0.6f

        private fun panRadiansPerDp(distance: Float): Float {
            val distanceRatio = distance / DEFAULT_DISTANCE
            val quadratic = BASE_PAN_SPEED * distanceRatio * distanceRatio
            if (distance >= DEFAULT_DISTANCE) return quadratic

            val zoomOutProgress = (distance - MIN_DISTANCE) / (DEFAULT_DISTANCE - MIN_DISTANCE)
            val tracking = FULL_ZOOM_TRACKING_FACTOR +
                (1f - FULL_ZOOM_TRACKING_FACTOR) * zoomOutProgress.coerceIn(0f, 1f)
            // The unclamped ratio, as iOS uses here: `screenScale` clamps for the
            // outline widths, and the cap wants the raw perspective factor.
            return minOf(quadratic, BASE_PAN_SPEED * tracking * rawScreenScale(distance))
        }

        private fun wrapLongitude(value: Double): Double {
            var wrapped = (value + 180.0) % 360.0
            if (wrapped < 0) wrapped += 360.0
            return wrapped - 180.0
        }
    }
}
