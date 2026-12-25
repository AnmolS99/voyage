package com.anmol.voyage.ui.globe

import android.content.res.AssetManager
import android.graphics.Bitmap
import android.view.Surface
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import com.anmol.voyage.globe.GlobeCamera
import com.anmol.voyage.globe.MarkerMesh
import com.anmol.voyage.globe.MicrostateDot
import com.anmol.voyage.globe.NamedCountryMesh
import com.anmol.voyage.globe.OutlineMesh
import com.anmol.voyage.globe.PolygonTriangulator
import com.anmol.voyage.globe.SphereMesh
import com.anmol.voyage.ui.globe.GlobeCountryFills.toGlobeFill
import com.anmol.voyage.ui.map.CountryMark
import com.anmol.voyage.ui.map.CountryMarkShape
import com.google.android.filament.Box
import com.google.android.filament.Camera
import com.google.android.filament.Engine
import com.google.android.filament.EntityManager
import com.google.android.filament.Filament
import com.google.android.filament.IndexBuffer
import com.google.android.filament.MaterialInstance
import com.google.android.filament.RenderableManager
import com.google.android.filament.Renderer
import com.google.android.filament.Scene
import com.google.android.filament.SwapChain
import com.google.android.filament.SwapChainFlags
import com.google.android.filament.Texture
import com.google.android.filament.TextureSampler
import com.google.android.filament.VertexBuffer
import com.google.android.filament.View
import com.anmol.voyage.ui.theme.VoyagePalette
import com.google.android.filament.Viewport
import com.google.android.filament.android.TextureHelper
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.abs

/**
 * Owns the Filament engine and everything in the globe's scene.
 *
 * Every method here must be called from one thread — the main thread, which is
 * where the [GlobeSurface] render loop runs. Filament's `Engine` is not
 * thread-safe, and the expensive part (triangulating 182 countries) happens off
 * this thread anyway: [setGeometry] receives meshes that are already built and
 * only uploads them.
 *
 * Scene layer order follows iOS: ocean sphere (radius 1.0) → country fills
 * (1.0005) → border outlines (1.001) → the selected country's overlay outline
 * (1.0013) → microstate dots and the capital seal (1.0015…1.0021) — kept that
 * close to the ocean so they don't drift off its texture at close zoom (see
 * [com.anmol.voyage.globe.PolygonTriangulator.FILL_RADIUS]). The ocean is
 * painted with the Earth texture, and a country with nothing to show leaves the
 * scene so the texture shows through it.
 */
internal class GlobeRenderer(assets: AssetManager) {

    private val engine: Engine = Engine.create().also { enginesCreated++ }
    private val renderer: Renderer = engine.createRenderer()
    private val scene: Scene = engine.createScene()
    private val view: View = engine.createView()
    private val cameraEntity: Int = EntityManager.get().create()
    private val camera: Camera = engine.createCamera(cameraEntity)
    private val materials: GlobeMaterials = GlobeMaterials.build(engine, assets)

    private var swapChain: SwapChain? = null
    private var viewportWidth = 0
    private var viewportHeight = 0

    /** Everything created per geometry upload, so a rebuild can release it all. */
    private val entities = mutableListOf<Int>()
    private val vertexBuffers = mutableListOf<VertexBuffer>()
    private val indexBuffers = mutableListOf<IndexBuffer>()
    private val materialInstances = mutableListOf<MaterialInstance>()

    /** Country name → its material instance, so recoloring never rebuilds geometry. */
    private val countryMaterials = mutableMapOf<String, MaterialInstance>()

    /** Country name → its fill entity, so an unpainted country can leave the scene. */
    private val countryEntities = mutableMapOf<String, Int>()
    private var oceanMaterial: MaterialInstance? = null

    /**
     * The ocean's texture: the Earth image, or a 1 × 1 swatch of the ocean color
     * when there is none. It belongs to this engine, so it outlives geometry
     * rebuilds and is re-bound to each new ocean instance.
     */
    private var earthTexture: Texture? = null

    /** What [earthTexture] was made from, so the same image is never uploaded twice. */
    private var earthSource: Any? = null

    private val earthSampler = TextureSampler(
        TextureSampler.MinFilter.LINEAR_MIPMAP_LINEAR,
        TextureSampler.MagFilter.LINEAR,
        // Across: the sphere's u runs 0.5 → -0.5 (see UvSphere), so it has to wrap.
        TextureSampler.WrapMode.REPEAT,
        TextureSampler.WrapMode.CLAMP_TO_EDGE,
        TextureSampler.WrapMode.CLAMP_TO_EDGE,
    )

    /**
     * The shaded-relief image the ocean and every fill hard-light over their
     * color (see `GlobeMaterials`), or a 1 × 1 neutral gray when there is none,
     * which leaves every color as it is. Engine-owned like [earthTexture], and
     * bound to each new material instance.
     */
    private var reliefTexture: Texture = uploadTexture(neutralRelief())

    /** What [reliefTexture] was made from; null for the neutral swatch. */
    private var reliefSource: Bitmap? = null

    /** Same addressing as the Earth texture: the relief is laid out like it. */
    private val reliefSampler = earthSampler

    /**
     * The shared border material, and the sectors drawn with it.
     *
     * One instance for every sector, as on iOS: zoom then writes a single
     * `thickness` uniform instead of one per sector.
     */
    private var outlineMaterial: MaterialInstance? = null
    private val outlineSectors = mutableListOf<OutlineSector>()

    /**
     * While a game draws only some borders ([setCountryOutlines]): each outlined
     * country's own border, drawn with [outlineMaterial], and the sectors left out.
     */
    private val countryOutlines = mutableMapOf<String, Renderable>()
    private var sectorsHidden = false

    /** The selected country's overlay outline, rebuilt whenever the selection changes. */
    private var selectedOutline: Renderable? = null
    private var selectedOutlineMaterial: MaterialInstance? = null

    /** Last thickness scale written to the outline materials — throttles uniform writes. */
    private var outlineScale = Float.NaN

    /** World units per screen pixel last written to the markers; NaN forces a rewrite. */
    private var markerScale = Float.NaN

    /** One microstate's two material instances, plus what sizes them. */
    private class Dot(
        val ring: MaterialInstance,
        val fill: MaterialInstance,
        /** Leaves the scene when the border is hidden. */
        val ringEntity: Int,
        /** Leaves the scene when the fill is unpainted, leaving the ring. */
        val fillEntity: Int,
    ) {
        /** The smallest the dot gets on screen, however far out the camera is. */
        var minRadiusPx = 0f

        /** The thinnest the ring gets on screen, however far out the camera is. */
        var minRingPx = 0f

        /** Selection widens the ring outward, as iOS's does. */
        var isSelected = false

        /** A mark's pulse of the whole dot, and how much of it the fill covers. */
        var scale = 1f
        var fillShare = 1f
    }

    private val dots = mutableMapOf<String, Dot>()

    /** The selected country's capital seals, rim to star, and the material sizing each. */
    private val capitalSeal = mutableListOf<Pair<Renderable, MaterialInstance>>()

    /** A sector outline entity plus the bounding sphere the horizon test uses. */
    private class OutlineSector(val entity: Int, val mesh: OutlineMesh) {
        var visible = true
    }

    /** One uploaded mesh's engine resources, so it can be released on its own. */
    private class Renderable(
        val entity: Int,
        val vertexBuffer: VertexBuffer,
        val indexBuffer: IndexBuffer,
    )

    init {
        view.scene = scene
        view.camera = camera
        // No skybox: every frame clears to transparent, so whatever Compose
        // draws behind the TextureView — the theme background, or the starry
        // sky in dark mode — shows around the globe, as the SwiftUI backdrop
        // does behind a clear SCNView on iOS. Needs the transparent swap chain
        // created in [onNativeWindowChanged].
        renderer.clearOptions = renderer.clearOptions.apply {
            clearColor = doubleArrayOf(0.0, 0.0, 0.0, 0.0)
            clear = true
        }
        // Materials already output sRGB. Filament's post-processing would encode it twice.
        view.isPostProcessingEnabled = false
    }

    fun onNativeWindowChanged(surface: Surface) {
        swapChain?.let { engine.destroySwapChain(it) }
        swapChain = engine.createSwapChain(surface, SwapChainFlags.CONFIG_TRANSPARENT)
    }

    fun onDetachedFromSurface() {
        swapChain?.let {
            engine.destroySwapChain(it)
            engine.flushAndWait()
            swapChain = null
        }
    }

    /** Draws into a [width] × [height] starting [bottom] above the surface's bottom edge; it may reach past the surface. */
    fun setViewport(width: Int, height: Int, bottom: Int) {
        viewportWidth = width
        viewportHeight = height
        view.viewport = Viewport(0, bottom, width, height)
        camera.setProjection(
            GlobeCamera.FOV_DEGREES,
            width.toDouble() / height.toDouble(),
            NEAR_PLANE,
            FAR_PLANE,
            Camera.Fov.VERTICAL,
        )
    }

    /** Points the camera, without touching geometry. Cheap enough to call per frame. */
    fun setCamera(globeCamera: GlobeCamera) {
        val eye = globeCamera.position
        camera.lookAt(eye.x, eye.y, eye.z, 0.0, 0.0, 0.0, 0.0, 1.0, 0.0)
        setOutlineThickness(globeCamera)
        setMarkerSizes(globeCamera)
        cullFarSideOutlineSectors(globeCamera)
    }

    /**
     * Sizes the markers for the current zoom.
     *
     * The capital seal is sized on the globe, gently compensated for zoom
     * ([GlobeCamera.capitalMarkerRadius]), as iOS's is. A dot keeps a fixed size
     * on the globe, as iOS's does, so it grows with the land around it and stays
     * the area a tap on it reaches — down to a floor in pixels when zoomed out
     * ([GlobeCamera.dotRadiusInWorld]). Its ring is in proportion to the dot,
     * as iOS's `SCNTube` is ([GlobeCamera.DOT_RING_RATIO]), so it grows with
     * it — and like the dot it holds a floor in pixels zoomed out.
     */
    private fun setMarkerSizes(globeCamera: GlobeCamera) {
        if (viewportHeight == 0) return
        val scale = globeCamera.pixelSizeInWorld(viewportHeight.toFloat())
        if (!markerScale.isNaN() && abs(scale - markerScale) <= scale * 0.005f) return
        markerScale = scale

        for (dot in dots.values) {
            val radius = globeCamera.dotRadiusInWorld(dot.minRadiusPx, viewportHeight.toFloat()) * dot.scale
            val ring = maxOf(radius * GlobeCamera.DOT_RING_RATIO, dot.minRingPx * scale)
            // The fill stops a ring's width inside the radius; the ring runs from
            // there to the radius, or past it when selected.
            val inner = radius - ring
            val band = if (dot.isSelected) ring * GlobeCamera.DOT_SELECTED_RING_GROWTH else ring
            dot.fill.setParameter("thickness", inner * dot.fillShare)
            dot.ring.setParameter("thickness", inner)
            dot.ring.setParameter("band", band)
        }
        // Every layer's mesh is already in proportion to the seal's outer radius,
        // so all three take the same uniform.
        val sealRadius = globeCamera.capitalMarkerRadius
        for ((_, material) in capitalSeal) {
            material.setParameter("thickness", sealRadius)
        }
    }

    /**
     * Keeps borders a constant width on screen as the camera moves. Without it,
     * zooming in drowns a small country in black.
     *
     * The scale itself is [GlobeCamera.screenScale]; this only pushes it into
     * the two materials, so a zoom writes one float per material instead of
     * rebuilding ~335k vertices.
     */
    private fun setOutlineThickness(globeCamera: GlobeCamera) {
        val scale = globeCamera.screenScale
        // Sub-half-percent moves are invisible and not worth a uniform write per
        // frame during a drag.
        if (!outlineScale.isNaN() && abs(scale - outlineScale) <= 0.005f) return
        outlineScale = scale

        outlineMaterial?.setParameter("thickness", BASE_OUTLINE_THICKNESS * scale)
        selectedOutlineMaterial?.setParameter(
            "thickness",
            BASE_OUTLINE_THICKNESS * scale * SELECTED_OUTLINE_FACTOR,
        )
    }

    /**
     * Hides the outline sectors that are entirely beyond the globe's horizon.
     *
     * The outline mesh dominates the scene's vertex count, and frustum culling
     * never removes the far side — the whole globe is inside the frustum at
     * every zoom that matters. The ocean sphere hides those borders visually,
     * but only after the GPU has transformed every one of their vertices.
     *
     * The test itself is [GlobeCamera.isBeyondHorizon]; this only applies its
     * answer, and only when it changes.
     */
    private fun cullFarSideOutlineSectors(globeCamera: GlobeCamera) {
        if (outlineSectors.isEmpty() || sectorsHidden) return

        for (sector in outlineSectors) {
            val visible = !globeCamera.isBeyondHorizon(sector.mesh.center, sector.mesh.boundingRadius)
            if (sector.visible == visible) continue
            sector.visible = visible
            if (visible) scene.addEntity(sector.entity) else scene.removeEntity(sector.entity)
        }
    }

    /**
     * Replaces the scene's geometry with [ocean], [countries] and [outlines].
     *
     * Safe to call again; the previous upload's engine resources are destroyed
     * first.
     */
    fun setGeometry(
        ocean: SphereMesh,
        countries: List<NamedCountryMesh>,
        outlines: List<OutlineMesh>,
        microstateDots: List<MicrostateDot>,
    ) {
        releaseGeometry()

        val oceanInstance = materials.ocean.createInstance()
        materialInstances += oceanInstance
        oceanMaterial = oceanInstance
        earthTexture?.let { oceanInstance.setParameter("earth", it, earthSampler) }
        oceanInstance.setParameter("relief", reliefTexture, reliefSampler)
        track(
            addRenderable(
                positions = ocean.positions,
                secondary = Secondary.uvs(ocean.uvs),
                indices = ocean.indices,
                material = oceanInstance,
                boundingBox = GLOBE_BOX,
            ),
        )

        for (country in countries) {
            val instance = materials.country.createInstance()
            materialInstances += instance
            countryMaterials[country.name] = instance
            instance.setParameter("relief", reliefTexture, reliefSampler)
            val renderable = addRenderable(
                positions = country.mesh.positions,
                secondary = Secondary.uvs(country.mesh.uvs),
                indices = country.mesh.indices,
                material = instance,
                // Countries are small patches on the sphere, but a per-country
                // box buys nothing here: they are all within the globe, which is
                // either fully on screen or being zoomed into.
                boundingBox = GLOBE_BOX,
            )
            track(renderable)
            countryEntities[country.name] = renderable.entity
        }

        markMaterial = materials.mark.createInstance().also {
            materialInstances += it
            it.setParameter("edge", CountryMark.EDGE)
        }

        // One material instance shared by every sector — see `outlineMaterial`.
        val outlineInstance = materials.outline.createInstance()
        materialInstances += outlineInstance
        outlineInstance.setFill(GlobeFill(Color.Black, Color.Black, gradient = false))
        outlineInstance.setParameter("thickness", BASE_OUTLINE_THICKNESS)
        outlineMaterial = outlineInstance
        // A written scale is stale the moment the materials are new.
        outlineScale = Float.NaN

        for (outline in outlines) {
            val renderable = addRenderable(
                positions = outline.positions,
                secondary = Secondary.offsets(outline.miters),
                indices = outline.indices,
                material = outlineInstance,
                // A real box per sector, unlike the fills: this is the one place
                // a tight bounding volume pays, because it is what lets Filament
                // skip a sector when zoomed in past it.
                boundingBox = outline.box(),
            )
            track(renderable)
            outlineSectors += OutlineSector(renderable.entity, outline)
        }

        // Microstates are dots in the scene, not an overlay above it. An overlay
        // draws from its own copy of the camera, so during a drag it lands a
        // frame away from the surface underneath and visibly trails the borders;
        // in the scene the dots move under the same matrix as everything else.
        for (dot in microstateDots) {
            val ring = materials.outline.createInstance()
            val fill = materials.outline.createInstance()
            materialInstances += ring
            materialInstances += fill
            val ringRenderable = addMarkerRenderable(dot.ring, ring)
            track(ringRenderable)
            val fillRenderable = addMarkerRenderable(dot.fill, fill)
            track(fillRenderable)
            dots[dot.name] = Dot(ring = ring, fill = fill, ringEntity = ringRenderable.entity, fillEntity = fillRenderable.entity)
        }
    }

    /**
     * Paints the ocean sphere with [image], or flat [fallback] when there is none
     * — iOS keeps its plain ocean color when `UIImage(named:)` comes back empty.
     *
     * An upload, so it returns early for the image already on the GPU.
     */
    fun setEarthTexture(image: Bitmap?, fallback: Color) {
        val source: Any = image ?: fallback
        if (source == earthSource) return

        val bitmap = image
            ?: Bitmap.createBitmap(1, 1, Bitmap.Config.ARGB_8888).apply { eraseColor(fallback.toArgb()) }
        val texture = uploadTexture(bitmap)

        oceanMaterial?.setParameter("earth", texture, earthSampler)
        // Only once nothing samples the old one.
        earthTexture?.let { engine.destroyTexture(it) }
        earthTexture = texture
        earthSource = source
    }

    /**
     * Shades the ocean and the fills with [image], or with nothing when it is
     * null. An upload, so it returns early for the image already on the GPU.
     */
    fun setReliefTexture(image: Bitmap?) {
        if (image === reliefSource) return
        val texture = uploadTexture(image ?: neutralRelief())
        oceanMaterial?.setParameter("relief", texture, reliefSampler)
        for (instance in countryMaterials.values) instance.setParameter("relief", texture, reliefSampler)
        // Only once nothing samples the old one.
        engine.destroyTexture(reliefTexture)
        reliefTexture = texture
        reliefSource = image
    }

    /** Hard light's identity: 128 of 255, which shifts a color by under one 8-bit step. */
    private fun neutralRelief(): Bitmap =
        Bitmap.createBitmap(1, 1, Bitmap.Config.ARGB_8888).apply { eraseColor(android.graphics.Color.rgb(128, 128, 128)) }

    /** Uploads [bitmap] as a mipmapped texture owned by this engine. */
    private fun uploadTexture(bitmap: Bitmap): Texture {
        val levels = 32 - Integer.numberOfLeadingZeros(maxOf(bitmap.width, bitmap.height))
        val texture = Texture.Builder()
            .width(bitmap.width)
            .height(bitmap.height)
            .levels(levels)
            .sampler(Texture.Sampler.SAMPLER_2D)
            // Not SRGB8_A8 — see the ocean material.
            .format(Texture.InternalFormat.RGBA8)
            .usage(Texture.Usage.DEFAULT or Texture.Usage.GEN_MIPMAPPABLE)
            .build(engine)
        TextureHelper.setBitmap(engine, texture, 0, bitmap)
        // The globe shows the whole image in a few hundred pixels when zoomed
        // out; without mipmaps it shimmers as it turns.
        if (levels > 1) texture.generateMipmaps(engine)
        return texture
    }

    /**
     * Paints one microstate's dot. [radiusPx] and [ringPx] are floors on its
     * on-screen radius and ring width; [isSelected] widens the ring outward.
     */
    fun setDotAppearance(
        name: String,
        fill: GlobeFill?,
        border: GlobeFill?,
        radiusPx: Float,
        ringPx: Float,
        isSelected: Boolean,
    ) {
        val dot = dots[name] ?: return
        setShown(dot.ringEntity, border != null)
        border?.let { dot.ring.setFill(it) }
        setShown(dot.fillEntity, fill != null)
        fill?.let { dot.fill.setFill(it) }
        restingFills[name] = fill
        dot.minRadiusPx = radiusPx
        dot.minRingPx = ringPx
        dot.isSelected = isSelected
        // A new size only reaches the shader on the next size pass, which the
        // render loop runs every frame; nothing here needs the camera.
        markerScale = Float.NaN
    }

    /**
     * Marks the selected country's capitals with [seals], or clears them when
     * empty.
     *
     * Rebuilt on selection rather than kept per country: unlike the dots, only
     * one country's seals are ever on screen.
     */
    fun setCapitalSeals(seals: List<CapitalSealMeshes>) {
        releaseCapitalSeal()

        for (seal in seals) {
            for ((mesh, color) in listOf(
                seal.rim to VoyagePalette.capitalMarkerOutline,
                seal.disc to VoyagePalette.capitalMarker,
                seal.star to VoyagePalette.capitalMarkerInset,
            )) {
                val instance = materials.outline.createInstance()
                instance.setFill(GlobeFill(color, color, false))
                capitalSeal += addMarkerRenderable(mesh, instance) to instance
            }
        }

        markerScale = Float.NaN
    }

    /**
     * Draws [outline] as the selected country's overlay border — thicker than
     * its neighbours, painted in the country's status color, and built at a
     * larger radius so it sits above them.
     *
     * Passing null clears it. The mesh is uploaded fresh each time the selection
     * changes rather than kept per country: one country's border is a small
     * upload, and keeping 207 of them resident on the GPU is not.
     */
    fun setSelectedOutline(outline: OutlineMesh?, color: GlobeFill?) {
        releaseSelectedOutline()
        if (outline == null || color == null) return

        val instance = materials.outline.createInstance()
        instance.setFill(color)
        instance.setParameter(
            "thickness",
            BASE_OUTLINE_THICKNESS *
                (if (outlineScale.isNaN()) 1.0f else outlineScale) *
                SELECTED_OUTLINE_FACTOR,
        )
        selectedOutlineMaterial = instance

        selectedOutline = addRenderable(
            positions = outline.positions,
            secondary = Secondary.offsets(outline.miters),
            indices = outline.indices,
            material = instance,
            boundingBox = outline.box(),
        )
    }

    /**
     * Draws only [outlines]' borders, by country name, in place of every
     * sector's — iOS's `GlobeState.outlinedCountries`. Null brings the sectors
     * back. Countries already drawn keep their upload.
     */
    fun setCountryOutlines(outlines: Map<String, OutlineMesh>?) {
        val material = outlineMaterial ?: return
        for (name in countryOutlines.keys - outlines?.keys.orEmpty()) {
            countryOutlines.remove(name)?.let { destroy(it) }
        }
        outlines?.forEach { (name, mesh) ->
            countryOutlines.getOrPut(name) {
                addRenderable(
                    positions = mesh.positions,
                    secondary = Secondary.offsets(mesh.miters),
                    indices = mesh.indices,
                    material = material,
                    boundingBox = mesh.box(),
                )
            }
        }

        val hidden = outlines != null
        if (hidden == sectorsHidden) return
        sectorsHidden = hidden
        for (sector in outlineSectors) {
            // Hidden, or left for the next cull to bring back those in view.
            scene.removeEntity(sector.entity)
            sector.visible = false
        }
    }

    private fun releaseCountryOutlines() {
        countryOutlines.values.forEach(::destroy)
        countryOutlines.clear()
        sectorsHidden = false
    }

    /** Paints one country, or takes it out of the scene when [fill] is null. */
    fun setCountryColor(name: String, fill: GlobeFill?) {
        val entity = countryEntities[name] ?: return
        setShown(entity, fill != null || name == markedCountry)
        restingFills[name] = fill
        if (fill != null) countryMaterials[name]?.setFill(fill)
    }

    /** What each country is painted with once a mark over it ends. */
    private val restingFills = mutableMapOf<String, GlobeFill?>()
    private var markMaterial: MaterialInstance? = null
    private var markedCountry: String? = null

    /** Lights the selected country up: a dot when [shape] is null. */
    fun beginMark(name: String, shape: CountryMarkShape?) {
        endMark()
        val material = markMaterial ?: return
        if (shape != null) {
            val entity = countryEntities[name] ?: return
            val origin = PolygonTriangulator.latLonToSphere(shape.origin.lat, shape.origin.lon, 1f)
            material.setParameter("origin", origin.x, origin.y, origin.z)
            material.setParameter("extent", shape.extentChord)
            // The country's own fill is not drawn while it is selected, so its mesh is free.
            setMaterial(entity, material)
            setShown(entity, true)
        } else if (name !in dots) {
            return
        }
        markedCountry = name
    }

    fun setMarkFrame(frame: CountryMark.Frame) {
        val name = markedCountry ?: return
        val border = frame.border.toGlobeFill()
        val dot = dots[name]
        if (dot == null) {
            selectedOutlineMaterial?.setFill(border)
            markMaterial?.setFlood("flood", frame.floods.lastOrNull())
            markMaterial?.setFlood("residual", frame.floods.dropLast(1).lastOrNull())
            return
        }
        dot.ring.setFill(border)
        dot.scale = frame.dotScale
        val flood = frame.floods.lastOrNull()
        setShown(dot.fillEntity, flood != null)
        if (flood != null) {
            dot.fill.setFill(GlobeFill(flood.color, flood.color, gradient = false))
            dot.fillShare = flood.dotRadius
        }
        markerScale = Float.NaN
    }

    fun endMark() {
        val name = markedCountry ?: return
        markedCountry = null
        val resting = restingFills[name]
        val dot = dots[name]
        if (dot != null) {
            dot.scale = 1f
            dot.fillShare = 1f
            resting?.let { dot.fill.setFill(it) }
            setShown(dot.fillEntity, resting != null)
            markerScale = Float.NaN
            return
        }
        val entity = countryEntities[name] ?: return
        countryMaterials[name]?.let { setMaterial(entity, it) }
        setShown(entity, resting != null)
    }

    private fun setMaterial(entity: Int, material: MaterialInstance) {
        val manager = engine.renderableManager
        manager.setMaterialInstanceAt(manager.getInstance(entity), 0, material)
    }

    private fun MaterialInstance.setFlood(name: String, flood: CountryMark.Flood?) {
        val color = (flood?.color ?: Color.Black).toFilamentColor()
        setParameter(name, color[0], color[1], color[2], flood?.opacity ?: 0f)
        setParameter("${name}Reach", flood?.reach ?: 0f)
    }

    /** A scene is a set, so adding a present entity or removing an absent one does nothing. */
    private fun setShown(entity: Int, shown: Boolean) {
        if (shown) scene.addEntity(entity) else scene.removeEntity(entity)
    }

    /**
     * Writes a [GlobeFill] into a material. The country and outline shaders take
     * the same trio — flat [GlobeFill.colorA], or the visited+wishlist diagonal
     * between both colors when `gradient` is set — so one writer covers fills,
     * borders and markers alike.
     */
    private fun MaterialInstance.setFill(fill: GlobeFill) {
        val a = fill.colorA.toFilamentColor()
        val b = fill.colorB.toFilamentColor()
        setParameter("colorA", a[0], a[1], a[2], a[3])
        setParameter("colorB", b[0], b[1], b[2], b[3])
        setParameter("gradient", if (fill.gradient) 1.0f else 0.0f)
    }

    /**
     * Renders one frame.
     *
     * Returns false when Filament skipped it to keep pace with the display: the
     * globe draws on demand, so that frame is still owed and the caller has to
     * ask again. With no surface to draw to there is nothing owed — a new
     * surface asks for its own first frame — and this returns true.
     */
    fun render(frameTimeNanos: Long): Boolean {
        val chain = swapChain ?: return true
        if (viewportWidth == 0 || viewportHeight == 0) return true
        if (!renderer.beginFrame(chain, frameTimeNanos)) return false
        renderer.render(view)
        renderer.endFrame()
        return true
    }

    fun destroy() {
        // Filament destroys in reverse creation order, and the engine last.
        engine.flushAndWait()
        releaseGeometry()
        earthTexture?.let { engine.destroyTexture(it) }
        engine.destroyTexture(reliefTexture)
        swapChain?.let { engine.destroySwapChain(it) }
        materials.destroy(engine)
        engine.destroyView(view)
        engine.destroyScene(scene)
        engine.destroyCameraComponent(cameraEntity)
        EntityManager.get().destroy(cameraEntity)
        engine.destroyRenderer(renderer)
        engine.destroy()
    }

    /**
     * The per-vertex attribute that rides alongside positions.
     *
     * Fills carry UVs for the visited+wishlist diagonal; outlines carry the
     * miter direction the outline material widens them along, with that same
     * gradient parameter in its fourth component.
     */
    private class Secondary(
        val data: FloatArray,
        val attribute: VertexBuffer.VertexAttribute,
        val type: VertexBuffer.AttributeType,
    ) {
        companion object {
            fun uvs(data: FloatArray) = Secondary(
                data,
                VertexBuffer.VertexAttribute.UV0,
                VertexBuffer.AttributeType.FLOAT2,
            )

            fun offsets(data: FloatArray) = Secondary(
                data,
                VertexBuffer.VertexAttribute.CUSTOM0,
                VertexBuffer.AttributeType.FLOAT4,
            )
        }
    }

    private fun addRenderable(
        positions: FloatArray,
        secondary: Secondary,
        indices: IntArray,
        material: MaterialInstance,
        boundingBox: Box,
    ): Renderable {
        val vertexCount = positions.size / 3

        val vertexBuffer = VertexBuffer.Builder()
            .bufferCount(2)
            .vertexCount(vertexCount)
            .attribute(VertexBuffer.VertexAttribute.POSITION, 0, VertexBuffer.AttributeType.FLOAT3, 0, 0)
            .attribute(secondary.attribute, 1, secondary.type, 0, 0)
            .build(engine)
        vertexBuffer.setBufferAt(engine, 0, positions.toDirectBuffer())
        vertexBuffer.setBufferAt(engine, 1, secondary.data.toDirectBuffer())

        val indexBuffer = IndexBuffer.Builder()
            .indexCount(indices.size)
            .bufferType(IndexBuffer.Builder.IndexType.UINT)
            .build(engine)
        indexBuffer.setBuffer(engine, indices.toDirectBuffer())

        val entity = EntityManager.get().create()
        RenderableManager.Builder(1)
            .boundingBox(boundingBox)
            .geometry(0, RenderableManager.PrimitiveType.TRIANGLES, vertexBuffer, indexBuffer)
            .material(0, material)
            // Frustum culling, on because [boundingBox] is honest for every
            // caller. It does nothing for the ocean and the fills, which are
            // given the whole globe's box, and everything for the outline
            // sectors, which are given their own.
            .culling(true)
            .build(engine, entity)

        scene.addEntity(entity)
        return Renderable(entity, vertexBuffer, indexBuffer)
    }

    /**
     * Uploads one marker. Every vertex sits at the marker's center until the
     * material pushes it out, so the bounding box has to cover where the marker
     * will end up rather than where its vertices are — [MARKER_BOX_HALF_EXTENT]
     * is comfortably wider than any marker at any zoom.
     */
    private fun addMarkerRenderable(mesh: MarkerMesh, material: MaterialInstance): Renderable =
        addRenderable(
            positions = mesh.positions,
            secondary = Secondary.offsets(mesh.offsets),
            indices = mesh.indices,
            material = material,
            boundingBox = Box(
                mesh.center.x, mesh.center.y, mesh.center.z,
                MARKER_BOX_HALF_EXTENT, MARKER_BOX_HALF_EXTENT, MARKER_BOX_HALF_EXTENT,
            ),
        )

    private fun releaseCapitalSeal() {
        for ((renderable, material) in capitalSeal) {
            destroy(renderable)
            engine.destroyMaterialInstance(material)
        }
        capitalSeal.clear()
    }

    /** Adds a renderable to the bulk geometry, which [releaseGeometry] frees together. */
    private fun track(renderable: Renderable) {
        entities += renderable.entity
        vertexBuffers += renderable.vertexBuffer
        indexBuffers += renderable.indexBuffer
    }

    private fun destroy(renderable: Renderable) {
        scene.removeEntity(renderable.entity)
        engine.destroyEntity(renderable.entity)
        EntityManager.get().destroy(renderable.entity)
        engine.destroyVertexBuffer(renderable.vertexBuffer)
        engine.destroyIndexBuffer(renderable.indexBuffer)
    }

    private fun releaseSelectedOutline() {
        selectedOutline?.let { destroy(it) }
        selectedOutline = null
        selectedOutlineMaterial?.let { engine.destroyMaterialInstance(it) }
        selectedOutlineMaterial = null
    }

    private fun releaseGeometry() {
        releaseSelectedOutline()
        releaseCountryOutlines()
        releaseCapitalSeal()
        for (entity in entities) {
            scene.removeEntity(entity)
            engine.destroyEntity(entity)
            EntityManager.get().destroy(entity)
        }
        entities.clear()
        vertexBuffers.forEach { engine.destroyVertexBuffer(it) }
        vertexBuffers.clear()
        indexBuffers.forEach { engine.destroyIndexBuffer(it) }
        indexBuffers.clear()
        materialInstances.forEach { engine.destroyMaterialInstance(it) }
        materialInstances.clear()
        countryMaterials.clear()
        countryEntities.clear()
        outlineSectors.clear()
        dots.clear()
        restingFills.clear()
        markedCountry = null
        markMaterial = null
        oceanMaterial = null
        outlineMaterial = null
        markerScale = Float.NaN
    }

    companion object {
        /** Well inside `GlobeCamera.MIN_DISTANCE - 1`, as iOS's zNear is. */
        private const val NEAR_PLANE = 0.01
        private const val FAR_PLANE = 100.0

        /**
         * Border thickness in world units at the default camera distance —
         * iOS `Coordinator.baseOutlineThickness`, and the selected overlay's
         * multiple of it.
         */
        private const val BASE_OUTLINE_THICKNESS = 0.0015f
        private const val SELECTED_OUTLINE_FACTOR = 5.0f / 3.0f

        /** Encloses the whole globe, outlines and all. */
        private val GLOBE_BOX = Box(0f, 0f, 0f, 1.01f, 1.01f, 1.01f)

        /**
         * Half-width of a marker's bounding box. Markers are a point of geometry
         * expanded by the material, so this has to bound the *drawn* size: at the
         * furthest zoom a 6dp star is well under 0.05 world units.
         */
        private const val MARKER_BOX_HALF_EXTENT = 0.08f

        /**
         * How many Filament engines this process has built.
         *
         * An engine is the globe's expensive possession — it carries the
         * compiled materials, 182 uploaded meshes and a 4096 x 2048 Earth
         * texture — and the Android plan's 7.11 says there is one per Activity.
         * That is not something a reader of [GlobeSurfaceHost] can check, so
         * `GlobeEngineLifetimeTest` counts them across tab and view-mode
         * switches instead.
         */
        @Volatile
        var enginesCreated: Int = 0
            private set

        init {
            Filament.init()
        }
    }
}


/**
 * The mesh's bounding sphere as the axis-aligned box Filament culls against,
 * grown by the widest the outline material can push a vertex out.
 */
private fun OutlineMesh.box(): Box {
    val half = boundingRadius + 0.01f
    return Box(center.x, center.y, center.z, half, half, half)
}

private fun FloatArray.toDirectBuffer(): ByteBuffer =
    ByteBuffer.allocateDirect(size * Float.SIZE_BYTES)
        .order(ByteOrder.nativeOrder())
        .apply { asFloatBuffer().put(this@toDirectBuffer) }

private fun IntArray.toDirectBuffer(): ByteBuffer =
    ByteBuffer.allocateDirect(size * Int.SIZE_BYTES)
        .order(ByteOrder.nativeOrder())
        .apply { asIntBuffer().put(this@toDirectBuffer) }

/** The capital seal's three layers, bottom to top, all centered on the capital. */
internal class CapitalSealMeshes(val rim: MarkerMesh, val disc: MarkerMesh, val star: MarkerMesh)
