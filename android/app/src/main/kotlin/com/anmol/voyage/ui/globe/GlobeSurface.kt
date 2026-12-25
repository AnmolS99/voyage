package com.anmol.voyage.ui.globe

import android.content.res.AssetManager
import android.graphics.Bitmap
import android.view.Choreographer
import android.view.Surface
import android.view.TextureView
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerEvent
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerInputScope
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.currentStateAsState
import com.anmol.voyage.data.CountryDataCache
import com.anmol.voyage.data.CountryHitTester
import com.anmol.voyage.data.LatLon
import com.anmol.voyage.globe.FrameDemand
import com.anmol.voyage.globe.GlobeCamera
import com.anmol.voyage.globe.GlobeFlight
import com.anmol.voyage.globe.GlobeInertia
import com.anmol.voyage.globe.MarkerMeshes
import com.anmol.voyage.globe.MicrostateDot
import com.anmol.voyage.globe.NamedCountryMesh
import com.anmol.voyage.globe.OutlineMesh
import com.anmol.voyage.globe.SphereMesh
import com.anmol.voyage.state.Daylight
import com.anmol.voyage.ui.map.CameraFocus
import com.anmol.voyage.ui.map.CapitalMarker
import com.anmol.voyage.ui.map.CountryMark
import com.anmol.voyage.ui.map.CountryMarkShape
import com.anmol.voyage.ui.map.MarkerSizes
import com.anmol.voyage.ui.map.detectZoomDrags
import com.anmol.voyage.ui.map.rememberMarkerSizes
import com.anmol.voyage.ui.theme.rememberReduceMotion
import com.google.android.filament.android.UiHelper
import java.time.ZoneId
import kotlin.math.exp
import kotlin.math.roundToInt

/**
 * How one microstate's dot is currently painted.
 *
 * Only its colors and whether it is selected: on the globe the ring is sized
 * in proportion to the dot, as iOS's is ([GlobeCamera.DOT_RING_RATIO]), not by
 * the style's on-screen border width the map uses.
 */
internal class GlobeDotStyle(
    val name: String,
    /** Null over an Earth texture for an unmarked dot, which is then only its ring. */
    val fill: GlobeFill?,
    /** Null for a dot whose border a game hides (`WorldScene.outlinedCountries`). */
    val border: GlobeFill?,
    val isSelected: Boolean,
)

/**
 * The globe's rendering surface: a Filament-backed [TextureView] hosted in
 * Compose, with the rotate / pinch / tap gestures on top of it. It is a
 * TextureView and not a SurfaceView on purpose — see [GlobeSurfaceHost.attach].
 *
 * The render loop is driven by [Choreographer] rather than a background thread,
 * which is what Filament's own Android samples do: it keeps every Engine call
 * on one thread and paces frames to the display's vsync for free. It runs only
 * while the picture is changing ([FrameDemand]): a still globe draws nothing.
 *
 * @param colorFor a country's fill, or null to leave it undrawn over the texture.
 * @param earthTexture the image the ocean sphere is painted with. Null paints it
 *   flat [oceanColor] instead, and then every fill should be painted.
 * @param reliefTexture the shaded-relief layer the ocean and the fills are
 *   hard-lit with, as the flat map draws it. Null shades nothing.
 * @param dotStyles how each microstate's dot is currently painted. The dots
 *   themselves are meshes in the scene, uploaded with the rest of the geometry.
 * @param capitals the selected country's capitals, each marked with a star —
 *   two for Bolivia, three for South Africa.
 * @param mark the selected country being marked, lit up over [markShape], or as a
 *   dot when that is null.
 * @param focus a place to fly the camera to, once, when it changes. On Home the
 *   selected country's center, so picking a country brings it into view; in a
 *   challenge, the region being played or the country being asked about.
 * @param homeRequest bumped to turn the globe to where the user is —
 *   Home's tab re-selected. See [GlobeSurfaceHost.returnHome].
 * @param autoRotating whether the globe turns on its own — true until something
 *   is selected or the globe is dragged.
 * @param onInteraction a drag or a zoom started, which ends the idle spin. A tap
 *   does not report here: on iOS a tap that misses every country leaves the
 *   globe turning, and one that hits stops it by selecting a country.
 * @param visible whether this globe is the thing the user is looking at. A
 *   hidden globe keeps its engine, its geometry and its surface — that is the
 *   whole point of hiding it rather than removing it — but stops rendering
 *   frames and stops taking touches.
 * @param host the engine and its scene. Created here by default; `HomeScreen`
 *   passes its own, so the engine outlives the globe/map toggle as well.
 */
@Composable
internal fun GlobeSurface(
    ocean: SphereMesh,
    countries: List<NamedCountryMesh>,
    outlineSectors: List<OutlineMesh>,
    microstateDots: List<MicrostateDot>,
    colorFor: (String) -> GlobeFill?,
    earthTexture: Bitmap?,
    reliefTexture: Bitmap?,
    oceanColor: androidx.compose.ui.graphics.Color,
    hitTester: CountryHitTester,
    onCountryTapped: (String?) -> Unit,
    modifier: Modifier = Modifier,
    dotStyles: List<GlobeDotStyle> = emptyList(),
    capitals: List<LatLon> = emptyList(),
    selectedOutline: OutlineMesh? = null,
    selectedOutlineColor: GlobeFill? = null,
    countryOutlines: Map<String, OutlineMesh>? = null,
    mark: CountryMark? = null,
    markShape: CountryMarkShape? = null,
    focus: CameraFocus? = null,
    homeRequest: Int = 0,
    autoRotating: Boolean = false,
    onInteraction: () -> Unit = {},
    onCameraChange: (GlobeCamera) -> Unit = {},
    visible: Boolean = true,
    host: GlobeSurfaceHost = rememberGlobeSurfaceHost(),
) {
    val sizes = rememberMarkerSizes()

    // Nobody looking, nobody paying: a globe behind another tab, or in an app
    // that has gone to the background, stops posting frames. Everything the
    // frames draw stays uploaded, so showing it again costs the next vsync.
    // A globe that is being looked at but is not changing posts none either —
    // see `FrameDemand`.
    val lifecycleState by LocalLifecycleOwner.current.lifecycle.currentStateAsState()
    SideEffect {
        host.rendering = visible && lifecycleState.isAtLeast(Lifecycle.State.STARTED)
    }

    // Geometry is uploaded once per mesh set; recoloring below never touches it.
    DisposableEffect(host, ocean, countries, outlineSectors, microstateDots) {
        host.setGeometry(ocean, countries, outlineSectors, microstateDots)
        onDispose { }
    }

    // A texture upload, so only when the image changes rather than on every
    // recolor. After the geometry, whose ocean it is bound to.
    DisposableEffect(host, earthTexture, oceanColor) {
        host.setEarthTexture(earthTexture, oceanColor)
        onDispose { }
    }

    DisposableEffect(host, reliefTexture) {
        host.setReliefTexture(reliefTexture)
        onDispose { }
    }

    // Resolved during composition on purpose: reading visited/wishlist/selection
    // here is what subscribes this composable to them, so a tap or a toggle
    // recomposes and repaints. Applying them is deferred to a SideEffect,
    // because on first composition the material instances do not exist until the
    // DisposableEffect above has uploaded the geometry.
    val fills = countries.map { colorFor(it.name) }
    SideEffect { host.applyColors(countries, fills, dotStyles, sizes) }

    // The seals are meshes, so they are rebuilt when the capitals move — not on
    // every recomposition. Their size is a uniform and rides the per-frame size pass.
    DisposableEffect(host, capitals) {
        host.setCapitalSeals(capitals)
        onDispose { }
    }

    // The overlay border is a mesh upload, not a uniform write, so it is keyed
    // on both the shape and its color and re-runs only when one of them changes.
    DisposableEffect(host, selectedOutline, selectedOutlineColor) {
        host.setSelectedOutline(selectedOutline, selectedOutlineColor)
        onDispose { }
    }

    // Only some borders, for a game; null draws every sector. After the geometry,
    // whose border material they share.
    DisposableEffect(host, countryOutlines, outlineSectors) {
        host.setCountryOutlines(countryOutlines)
        onDispose { }
    }

    // After the colors and the border, which it paints over until it ends.
    val calm = rememberReduceMotion()
    DisposableEffect(host, mark) {
        host.setMark(mark, markShape, calm)
        onDispose { }
    }

    // Keyed on the place, so selecting a country flies to it exactly once and
    // re-selecting it after a deselect flies again — the guard iOS spends
    // `hasAnimatedToCountry` and `lastAnimatedCountry` on, for free.
    DisposableEffect(host, focus) {
        host.focusOn(focus)
        onDispose { }
    }

    // Home re-selected: back to where the globe opened. Kept apart from the
    // focus above, which on Home is the selection that re-selecting Home clears.
    DisposableEffect(host, homeRequest) {
        host.returnHome(homeRequest)
        onDispose { }
    }

    // The camera is the host's, not Compose state, so the callback that reports
    // it has to be pushed down rather than passed at each call: the render loop
    // moves the camera on its own now, while a flick is coasting.
    SideEffect {
        host.onCameraChange = onCameraChange
        host.onInteraction = onInteraction
        host.autoRotating = autoRotating
    }

    AndroidView(
        modifier = if (visible) {
            modifier.globeGestures(host, hitTester, sizes, onCountryTapped)
        } else {
            // Hidden, so no gesture handlers at all — not merely ignored ones.
            // A pointer node here would be hit before the screen drawn beneath
            // this one and would swallow taps meant for it.
            modifier
        },
        factory = { context ->
            TextureView(context).also { view -> host.attach(view) }
        },
        onRelease = { host.detachView() },
    )
}

/**
 * The globe's engine, created once and destroyed once, on the thread that owns
 * it — the main thread, where composition and the render loop both run.
 *
 * Held by a composable rather than a `ViewModel` on purpose: the host owns a
 * `TextureView` and its surface, and a `ViewModel` outlives the Activity those
 * belong to. What it needs instead is a composition that outlives the *screen* —
 * on Home that is `HomeScreen` itself, which since 7.11 is composed outside the
 * `NavHost` and hidden rather than removed when another tab is chosen.
 *
 * Built with the screen rather than with the globe, so it is ready before the
 * geometry is and a session that starts on the flat map pays for it too. That is
 * the cheap half of the engine — `Engine.create()` and three materials whose
 * shaders were compiled by the build — while the expensive half, the
 * meshes and the Earth texture, is uploaded only when something asks to draw.
 */
@Composable
internal fun rememberGlobeSurfaceHost(): GlobeSurfaceHost {
    val assets = LocalContext.current.applicationContext.assets
    val host = remember { GlobeSurfaceHost(assets) }
    DisposableEffect(host) {
        onDispose { host.destroy() }
    }
    return host
}

/**
 * Every gesture the globe answers, in the order they have to be layered.
 *
 * Written as one chain so the globe can be handed the whole set or none of it:
 * a hidden globe takes no touches, and that has to mean no pointer nodes rather
 * than nodes that decline, because Compose stops at the first sibling it hits.
 */
private fun Modifier.globeGestures(
    host: GlobeSurfaceHost,
    hitTester: CountryHitTester,
    sizes: MarkerSizes,
    onCountryTapped: (String?) -> Unit,
): Modifier = this
    .pointerInput(host) {
        detectTransformGestures { _, pan, zoom, _ ->
            host.drag(pan / density, zoom)
        }
    }
    .pointerInput(host) {
        // Sits alongside the transform detector rather than inside it,
        // because what inertia needs is the two things that detector does
        // not report: when the gesture starts (to kill a spin still in
        // flight, as a tap does on iOS) and how fast the finger was
        // travelling when it left the screen.
        trackFlicks(host)
    }
    .pointerInput(host) {
        // Wheel and trackpad zoom. A touchscreen has pinch, but a mouse
        // is a first-class pointer on Chromebooks, DeX, tablets with a
        // mouse attached — and on the emulator, where pinch otherwise
        // needs a modifier key most people never find.
        awaitPointerEventScope {
            while (true) {
                val event = awaitPointerEvent()
                if (event.type != PointerEventType.Scroll) continue
                val scroll = event.changes.sumOf { it.scrollDelta.y.toDouble() }.toFloat()
                if (scroll == 0f) continue
                host.zoom(zoomForScroll(scroll))
                event.changes.forEach { it.consume() }
            }
        }
    }
    .pointerInput(host, hitTester, sizes) {
        detectTapGestures { offset ->
            onCountryTapped(host.countryAt(offset.x, offset.y, hitTester, sizes))
        }
    }
    .pointerInput(host) {
        // Last in the chain on purpose, which makes it the innermost
        // handler: Compose delivers the main pass inwards-out, so this
        // sees every event before the detectors above it and its
        // consumption is what keeps a zoom drag from also turning the
        // globe. See `detectZoomDrags`.
        detectZoomDrags(onStart = { host.beginZoomDrag() }, onDrag = host::zoomDrag)
    }

/**
 * Binds a [GlobeRenderer] to a [TextureView] and a Choreographer loop.
 *
 * Kept out of the composable so the engine's lifetime is tied to one object
 * that `DisposableEffect` can destroy, rather than to several remembered values
 * that would have to be torn down in the right order. It is deliberately
 * longer-lived than the surface it draws to: see [rememberGlobeSurfaceHost] for
 * where it is owned, [attach] for what a new `TextureView` costs, and
 * [setGeometry] for what it does not.
 */
internal class GlobeSurfaceHost(assets: AssetManager) {

    private val renderer = GlobeRenderer(assets)
    private val uiHelper = UiHelper(UiHelper.ContextErrorPolicy.DONT_CHECK)
    private val choreographer: Choreographer = Choreographer.getInstance()
    private var destroyed = false
    private var surfaceWidth = 0
    private var surfaceHeight = 0
    private var viewportWidth = 0f
    private var viewportHeight = 0f
    private var viewportTop = 0f

    /**
     * Height covered at the surface's bottom, such as by the keyboard. Only the
     * viewport moves with it: resizing the surface on every frame stutters.
     */
    var bottomInset = 0
        set(value) {
            if (field == value) return
            field = value
            updateViewport()
        }

    private fun updateViewport() {
        val visibleHeight = surfaceHeight - bottomInset
        if (destroyed || surfaceWidth <= 0 || visibleHeight <= 0) return
        val scale = GlobeCamera.coveredScale(surfaceWidth.toFloat(), surfaceHeight.toFloat(), visibleHeight.toFloat())
        val height = (surfaceHeight * scale).roundToInt()
        val bottom = bottomInset + (visibleHeight - height) / 2
        renderer.setViewport(surfaceWidth, height, bottom)
        viewportWidth = surfaceWidth.toFloat()
        viewportHeight = height.toFloat()
        viewportTop = (surfaceHeight - bottom - height).toFloat()
        frames.request()
    }

    /**
     * The camera, owned here rather than held as Compose state.
     *
     * A drag changes it up to once per frame, and recomposing the whole globe
     * for that would re-resolve all 182 country colors each time for a value
     * only the render loop reads. Everything that touches it — the gesture
     * handlers, the tap hit-test and [doFrame] — runs on the main thread, so it
     * needs no synchronization.
     *
     * Nothing outside the render loop reads it any more: the markers were
     * briefly drawn by a Compose overlay that had to, and that is exactly why
     * they trailed the globe while dragging. They are meshes in the scene now.
     */
    private var camera = GlobeCamera.HOME

    /** The spin left over from the last flick, stepped once per frame. */
    private val inertia = GlobeInertia()

    /** A camera flight in progress, or null. Outranks both kinds of spin. */
    private var flight: GlobeFlight? = null

    private var lastFrameNanos = 0L

    /** Where a one-finger zoom drag started from; only read while one is live. */
    private var zoomDragStartDistance = camera.distance

    /** Reported to the composable after every camera move, coasting included. */
    var onCameraChange: (GlobeCamera) -> Unit = {}

    /** Reported once at the start of each drag or zoom. */
    var onInteraction: () -> Unit = {}

    /** Whether to keep turning the globe when nothing else is moving it. */
    var autoRotating: Boolean = false
        set(value) {
            if (field == value) return
            field = value
            if (value) frames.request()
        }

    /**
     * Whether frames may be drawn.
     *
     * Turning it off leaves the engine, its geometry and its surface exactly
     * where they are and only stops asking the [Choreographer] for frames —
     * which is what lets the globe be left behind another tab for free and come
     * back on the next vsync. Turning it on draws one frame; whether more
     * follow is [frames]' call.
     */
    var rendering: Boolean
        get() = frames.enabled
        set(value) {
            if (!destroyed) frames.enabled = value
        }

    /** The view currently bound to the engine's swap chain, or null. */
    private var attachedView: TextureView? = null

    /**
     * The geometry the GPU is already holding, compared by identity.
     *
     * The meshes come from the process-wide `GlobeGeometryCache`, so the same
     * four objects arriving again means the upload can be skipped — which is
     * what keeps a trip to the flat map and back from re-uploading 182 meshes
     * onto an engine that never went anywhere.
     */
    private var uploadedOcean: SphereMesh? = null
    private var uploadedCountries: List<NamedCountryMesh>? = null
    private var uploadedOutlines: List<OutlineMesh>? = null
    private var uploadedDots: List<MicrostateDot>? = null

    private val frameCallback: Choreographer.FrameCallback = object : Choreographer.FrameCallback {
        override fun doFrame(frameTimeNanos: Long) {
            if (destroyed) return
            frames.frame { afterPause ->
                // The loop had stopped, so the time since the last frame is not
                // a step: start the clock again rather than jump the globe.
                if (afterPause) lastFrameNanos = 0L
                advance(frameTimeNanos)
                stepMark(frameTimeNanos)
                renderer.setCamera(camera)
                // A frame Filament skipped is still owed.
                if (!renderer.render(frameTimeNanos)) frames.request()
                isAnimating
            }
        }
    }

    /**
     * Posts a frame only while the picture is changing. Everything that changes
     * it without going through [advance] — a finger, an upload, a recolor, a new
     * surface — asks for a frame here; a flight, a coast and the idle spin keep
     * the loop going through [isAnimating]. With none of them, nothing is drawn:
     * the surface keeps showing the last frame, as iOS's SceneKit view does.
     */
    private val frames: FrameDemand = FrameDemand(
        post = { choreographer.postFrameCallback(frameCallback) },
        cancel = { choreographer.removeFrameCallback(frameCallback) },
    )

    /** Whether the next frame will differ: [advance] moves the camera, or a mark is playing. */
    private val isAnimating: Boolean
        get() = flight != null || inertia.isActive || autoRotating || mark != null

    /**
     * Moves the globe by everything that is not a finger: one frame of coasting
     * from the last flick, or of the idle spin when nothing was flicked.
     *
     * Integrating here rather than off a timer is what makes the motion even:
     * one step per rendered frame, paced by the same vsync that will show it.
     * iOS does this in `renderer(_:updateAtTime:)` for the same reason, and
     * clamps the step the same way — a frame the app was not scheduled for
     * (a tab switch, a stall) must not teleport the globe.
     *
     * Momentum wins over the idle spin while it lasts, as it does on iOS, where
     * the interactive spin overwrites the auto-rotation action's transform every
     * frame it is active. In practice the two rarely overlap: a drag stops the
     * idle spin, and only a deselect during the second or two a flick is still
     * coasting can turn it back on mid-flight.
     */
    private fun advance(frameTimeNanos: Long) {
        val elapsed = if (lastFrameNanos == 0L) 0f else (frameTimeNanos - lastFrameNanos) / NANOS_PER_SECOND
        lastFrameNanos = frameTimeNanos
        val dt = elapsed.coerceIn(0f, MAX_FRAME_STEP)
        if (dt <= 0f) return
        val flying = flight
        when {
            flying != null -> {
                updateCamera { flying.step(dt) }
                if (flying.isFinished) flight = null
            }
            inertia.isActive -> updateCamera { inertia.step(dt, it) }
            autoRotating -> updateCamera { it.autoRotated(dt) }
        }
    }

    /** A focus that arrived before the surface had a size to fit it to. */
    private var pendingFocus: CameraFocus? = null

    /** Flies to [focus], fitted to the whole surface so it still fits once the keyboard closes. */
    fun focusOn(focus: CameraFocus?) {
        val hasSize = surfaceWidth > 0 && surfaceHeight > 0
        pendingFocus = focus.takeUnless { hasSize }
        if (focus == null || !hasSize) return
        val distance = focus.fitRadiusDegrees?.let {
            val aspect = surfaceWidth.toFloat() / surfaceHeight
            if (focus.isRoute) {
                GlobeCamera.distanceToFitRoute(it, focus.target.lat, aspect)
            } else {
                GlobeCamera.distanceToFit(it, focus.target.lat, aspect)
            }
        }
        flyTo(focus.target, distance ?: focus.distance)
    }

    /**
     * Starts a flight to [target], from wherever the globe is now, settling at
     * [distance] — or at the current zoom, for null.
     *
     * Any momentum is dropped rather than added to the flight: the camera has
     * one writer per frame, and a flick still coasting would otherwise be
     * fighting the flight for the same 0.8 seconds.
     */
    fun flyTo(target: LatLon, distance: Float? = GlobeFlight.SELECTION_DISTANCE) {
        inertia.reset()
        flight = GlobeFlight(
            camera,
            latitude = target.lat,
            longitude = target.lon,
            distance = distance ?: camera.distance,
        )
        frames.request()
    }

    /**
     * The last [returnHome] request this globe has seen, or null before the
     * first. The first is only recorded: a globe composed after Home was
     * re-selected (a rotation, a trip to the map) has nothing to go back from.
     */
    private var seenHomeRequest: Int? = null

    /**
     * Turns the globe to where the user is — their time zone's city
     * ([Daylight.location]), or where it opened if the zone has none — at
     * [GlobeCamera.HOME]'s distance, when [request] is one it has not seen, over
     * [GlobeFlight.RETURN_HOME_SECONDS].
     *
     * Only the flight is started here. The idle spin resumes by itself: the
     * state turns `autoRotating` back on with the request, and [advance] lets a
     * flight outrank it, so the spin takes over the frame the flight lands —
     * unless a touch ends the flight first, which ends the spin with it.
     */
    fun returnHome(request: Int) {
        val seen = seenHomeRequest
        seenHomeRequest = request
        if (seen == null || seen == request) return
        inertia.reset()
        val home = Daylight.location(ZoneId.systemDefault(), CountryDataCache.shared.timeZoneLocations)
        flight = GlobeFlight(
            camera,
            latitude = home?.lat ?: GlobeCamera.HOME.latitude,
            longitude = home?.lon ?: GlobeCamera.HOME.longitude,
            distance = GlobeCamera.HOME.distance,
            duration = GlobeFlight.RETURN_HOME_SECONDS,
        )
        frames.request()
    }

    /**
     * A drag: rotate under the finger and pinch, in one gesture as iOS does.
     *
     * [pan] is in dp, not pixels — see [GlobeCamera.degreesPerDp].
     */
    fun drag(pan: Offset, zoom: Float) {
        onInteraction()
        updateCamera { camera ->
            val degreesPerDp = camera.degreesPerDp
            camera
                // Dragging right spins the globe east-to-west under the finger,
                // so the surface tracks the touch rather than running away from
                // it.
                .rotatedBy(
                    deltaLatitude = pan.y * degreesPerDp,
                    deltaLongitude = -pan.x * degreesPerDp,
                )
                .zoomedBy(zoom)
        }
    }

    /**
     * Any new touch stops the globe moving by itself — a spin still coasting, as
     * a tap or a drag does on iOS, and a camera flight along with it. iOS leaves
     * its flight animating under the finger, where the drag and the animation
     * write the same transform and the globe stutters between them; a touch
     * taking the wheel is the behavior that gesture was asking for.
     */
    fun stopMotion() {
        inertia.reset()
        flight = null
    }

    /**
     * Hands the globe the finger's parting speed, in dp per second.
     *
     * Converted through the same pan curve a drag uses, so the first coasting
     * frame carries on at the speed the finger left at instead of stepping.
     */
    fun flick(velocity: Velocity) {
        val degreesPerDp = camera.degreesPerDp
        inertia.latitude = (velocity.y * degreesPerDp).toFloat()
        inertia.longitude = (-velocity.x * degreesPerDp).toFloat()
        frames.request()
    }

    /**
     * A one-finger zoom drag began. Takes the camera away from everything else
     * that might be moving it, and records the distance the drag measures from
     * — iOS's `doubleTapDragStartDistance`.
     */
    fun beginZoomDrag() {
        onInteraction()
        stopMotion()
        zoomDragStartDistance = camera.distance
    }

    /** [travelDp] is the finger's vertical travel since [beginZoomDrag]. */
    fun zoomDrag(travelDp: Float) {
        updateCamera { it.zoomDraggedBy(zoomDragStartDistance, travelDp) }
    }

    /** A wheel or trackpad zoom, which ends the idle spin as a pinch does. */
    fun zoom(scale: Float) {
        onInteraction()
        updateCamera { it.zoomedBy(scale) }
    }

    private fun updateCamera(transform: (GlobeCamera) -> GlobeCamera) {
        camera = transform(camera)
        onCameraChange(camera)
        frames.request()
    }

    /**
     * The country under a tap, or null for a tap that missed the globe.
     *
     * A microstate is hit anywhere its dot is drawn: the dot's radius, as arc,
     * is the hit radius — which only differs from the default when zoomed out,
     * where the dot holds a minimum size on screen.
     */
    fun countryAt(x: Float, y: Float, hitTester: CountryHitTester, sizes: MarkerSizes): String? {
        val latLon = camera.latLonAt(x, y - viewportTop, viewportWidth, viewportHeight) ?: return null
        val dotRadius = camera.dotRadiusInWorld(sizes.dotRadiusPx, viewportHeight) / GlobeCamera.GLOBE_RADIUS
        return hitTester.findCountry(latLon.lat, latLon.lon, pointHitRadius = Math.toDegrees(dotRadius.toDouble()))
    }

    /**
     * Binds the engine to [view]'s surface, releasing any previous one.
     *
     * Since 7.11 this runs once per Activity for the globe on Home: its view is
     * composed outside the `NavHost` and hidden rather than removed, so a tab
     * switch never detaches it. Switching to the flat map and back still builds
     * a new view — but only a swap chain is rebuilt with it, not the engine.
     */
    fun attach(view: TextureView) {
        if (destroyed) return
        detachView()
        attachedView = view
        uiHelper.renderCallback = object : UiHelper.RendererCallback {
            override fun onNativeWindowChanged(surface: Surface) {
                if (destroyed) return
                renderer.onNativeWindowChanged(surface)
                frames.request()
            }

            override fun onDetachedFromSurface() {
                if (!destroyed) renderer.onDetachedFromSurface()
            }

            override fun onResized(width: Int, height: Int) {
                surfaceWidth = width
                surfaceHeight = height
                updateViewport()
                pendingFocus?.let(::focusOn)
            }
        }
        // A TextureView, not a SurfaceView. A SurfaceView is its own window
        // layer: it punches a hole through the app window and shows black until
        // its first buffer is composited. Compose navigation builds a new one on
        // every return to Home, so that black gap was visible on every tab
        // switch. A TextureView draws inside the normal view hierarchy, so
        // before the first frame it is simply transparent and the theme
        // background shows through instead.
        uiHelper.isOpaque = false
        uiHelper.attachTo(view)
    }

    /** Gives up the surface. The engine and everything uploaded to it stay. */
    fun detachView() {
        if (attachedView == null) return
        attachedView = null
        uiHelper.detach()
    }

    fun setGeometry(
        ocean: SphereMesh,
        countries: List<NamedCountryMesh>,
        outlines: List<OutlineMesh>,
        microstateDots: List<MicrostateDot>,
    ) {
        if (destroyed) return
        val alreadyUploaded = ocean === uploadedOcean &&
            countries === uploadedCountries &&
            outlines === uploadedOutlines &&
            microstateDots === uploadedDots
        if (alreadyUploaded) return
        uploadedOcean = ocean
        uploadedCountries = countries
        uploadedOutlines = outlines
        uploadedDots = microstateDots
        renderer.setGeometry(ocean, countries, outlines, microstateDots)
        frames.request()
    }

    fun setSelectedOutline(outline: OutlineMesh?, color: GlobeFill?) {
        if (destroyed) return
        renderer.setSelectedOutline(outline, color)
        frames.request()
    }

    private var mark: CountryMark? = null
    private var isMarkCalm = false

    fun setMark(mark: CountryMark?, shape: CountryMarkShape?, calm: Boolean) {
        if (destroyed) return
        renderer.endMark()
        this.mark = mark?.takeUnless { it.isFinished(System.nanoTime()) }
        isMarkCalm = calm
        this.mark?.let { renderer.beginMark(it.country, shape) }
        frames.request()
    }

    private fun stepMark(nanos: Long) {
        val playing = mark ?: return
        renderer.setMarkFrame(playing.frame(nanos, isMarkCalm))
        if (playing.isFinished(nanos)) {
            renderer.endMark()
            mark = null
        }
    }

    fun setCountryOutlines(outlines: Map<String, OutlineMesh>?) {
        if (destroyed) return
        renderer.setCountryOutlines(outlines)
        frames.request()
    }

    /**
     * Builds each capital seal's three layers and hands them to the renderer: the
     * ink rim as a full disc, the terracotta disc inside it, and the cream star.
     *
     * Proportions come from [CapitalMarker], the same ones the flat map paints,
     * with the star's corners in the +Y-up orientation the sphere's tangent plane
     * wants. Sizes are relative to the seal's outer radius — the material scales
     * all three to [GlobeCamera.capitalMarkerRadius] every frame, so a zoom never
     * rebuilds the meshes.
     */
    fun setCapitalSeals(capitals: List<LatLon>) {
        if (destroyed) return
        val starCorners = CapitalMarker.starVertices(
            outerRadius = CapitalMarker.STAR_TO_SEAL_RATIO,
            yUp = true,
        )
        renderer.setCapitalSeals(
            capitals.map { (lat, lon) ->
                CapitalSealMeshes(
                    rim = MarkerMeshes.disc(lat, lon, SEAL_RIM_RADIUS),
                    disc = MarkerMeshes.disc(lat, lon, SEAL_DISC_RADIUS, 1f - CapitalMarker.RIM_TO_SEAL_RATIO),
                    star = MarkerMeshes.star(lat, lon, SEAL_STAR_RADIUS, starCorners),
                )
            },
        )
        frames.request()
    }

    fun setEarthTexture(image: Bitmap?, fallback: androidx.compose.ui.graphics.Color) {
        if (destroyed) return
        renderer.setEarthTexture(image, fallback)
        frames.request()
    }

    fun setReliefTexture(image: Bitmap?) {
        if (destroyed) return
        renderer.setReliefTexture(image)
        frames.request()
    }

    fun applyColors(
        countries: List<NamedCountryMesh>,
        fills: List<GlobeFill?>,
        dotStyles: List<GlobeDotStyle>,
        sizes: MarkerSizes,
    ) {
        if (destroyed) return
        for ((index, country) in countries.withIndex()) {
            renderer.setCountryColor(country.name, fills[index])
        }
        for (dot in dotStyles) {
            renderer.setDotAppearance(
                name = dot.name,
                fill = dot.fill,
                border = dot.border,
                radiusPx = sizes.dotRadiusPx,
                ringPx = sizes.dotRingPx,
                isSelected = dot.isSelected,
            )
        }
        frames.request()
    }

    /** Runs exactly once, on the main thread — the one that created the engine. */
    fun destroy() {
        if (destroyed) return
        rendering = false
        destroyed = true
        detachView()
        renderer.destroy()
    }
}

/**
 * Watches a whole touch gesture for the two things the transform detector does
 * not report: its start, and the finger's speed at its end.
 *
 * The pan it accumulates is the centroid's, matching what
 * `detectTransformGestures` applies to the camera — so the spin a flick leaves
 * behind continues at the speed the globe was already turning, not at the speed
 * of some other measure of the gesture. Positions are fed in dp and stamped with
 * the event's own time, so the velocity comes back in dp/s directly.
 *
 * Nothing here consumes: this observes a gesture the detectors above own.
 */
private suspend fun PointerInputScope.trackFlicks(host: GlobeSurfaceHost) {
    awaitEachGesture {
        awaitFirstDown(requireUnconsumed = false)
        host.stopMotion()

        val velocity = VelocityTracker()
        var travel = Offset.Zero
        var event: PointerEvent
        do {
            event = awaitPointerEvent()
            // Pointers that were down before this event and still are: a finger
            // arriving or leaving moves the centroid without moving the globe.
            // Consumed ones belong to the zoom drag, which moves the camera in
            // and out rather than around — measuring it here would leave the
            // globe spinning north or south when the finger lifts.
            val moving = event.changes.filter { it.pressed && it.previousPressed && !it.isConsumed }
            if (moving.isNotEmpty()) {
                var pan = Offset.Zero
                for (change in moving) pan += change.position - change.previousPosition
                travel += pan / (moving.size * density)
                velocity.addPosition(moving.first().uptimeMillis, travel)
            }
        } while (event.changes.any { it.pressed })

        host.flick(velocity.calculateVelocity())
    }
}

/** Nanoseconds in a second, as a float — [Choreographer] counts in nanos. */
private const val NANOS_PER_SECOND = 1_000_000_000f

/**
 * The longest step a single frame may take, in seconds. iOS clamps its frame
 * delta to the same 0.1 s.
 */
private const val MAX_FRAME_STEP = 0.1f

/**
 * Turns one scroll step into a zoom factor.
 *
 * Scroll deltas are ~±1 per wheel notch but arbitrary and much smaller on a
 * precision trackpad, so this is exponential rather than linear: every unit of
 * scroll is a constant *ratio* of zoom, which keeps the feel the same at both
 * ends of the 1.1…10.0 distance range and can never flip the sign of the
 * distance the way a subtractive step could.
 *
 * Scrolling up (negative delta) zooms in, matching every map on the platform.
 */
internal fun zoomForScroll(scrollDelta: Float): Float = exp(-scrollDelta * SCROLL_ZOOM_RATE)

private const val SCROLL_ZOOM_RATE = 0.2f

/**
 * Sphere radii for the seal's three layers, just above the dots so a capital on a
 * microstate is drawn over its dot rather than inside it.
 */
internal const val SEAL_RIM_RADIUS = 1.0019f
internal const val SEAL_DISC_RADIUS = 1.0020f
internal const val SEAL_STAR_RADIUS = 1.0021f
