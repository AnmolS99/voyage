package com.anmol.voyage.ui.map

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.IntSize
import com.anmol.voyage.data.CountryHitTester
import com.anmol.voyage.data.GeoJsonCountry
import com.anmol.voyage.ui.theme.VoyagePalette
import com.anmol.voyage.ui.theme.rememberReduceMotion
import kotlin.math.roundToInt

private const val HAIRLINE_MAX_PX = 2f

private val HAIRLINE = Stroke(width = 0f)

/** [mark]'s current frame, read while drawing; null when there is nothing to play. */
@Composable
private fun rememberMarkFrame(mark: CountryMark?): State<CountryMark.Frame?> {
    val calm = rememberReduceMotion()
    fun frameAt(nanos: Long) = mark?.takeUnless { it.isFinished(nanos) }?.frame(nanos, calm)
    val frame = remember(mark) { mutableStateOf(frameAt(System.nanoTime())) }
    LaunchedEffect(mark) {
        while (frame.value != null) withFrameNanos { frame.value = frameAt(System.nanoTime()) }
    }
    return frame
}

/**
 * The flat world map: an equirectangular Compose `Canvas` port of iOS `MapView`.
 *
 * The globe and this map have to look and behave identically apart from
 * the projection, so everything that decides *appearance* lives outside this
 * composable — [CountryStyles] for colors, [CapitalMarker] for the capital seal,
 * [MapProjection] for the geometry — leaving drawing and gestures here.
 *
 * @param scene what to paint and where taps go — Home's travels. Challenges are
 *   played on the globe only, as on iOS, so a game's scene never reaches here.
 * @param paths countries pre-projected for the current view size; empty while they
 *   are still being built, which draws the ocean alone.
 * @param texture the Earth image under the countries. Null draws a flat ocean and
 *   land-green countries instead — iOS's fallback when its image is missing.
 * @param relief the shaded-relief layer, hard-lit over the texture and the fills
 *   but under the borders and markers — what the globe's materials do. Null
 *   draws the world unshaded.
 */
@Composable
fun WorldMap(
    countries: List<GeoJsonCountry>,
    paths: List<CountryPaths>,
    hitTester: CountryHitTester,
    scene: WorldScene,
    projection: MapProjection,
    texture: ImageBitmap?,
    modifier: Modifier = Modifier,
    relief: ImageBitmap? = null,
    darkTheme: Boolean = isSystemInDarkTheme(),
) {
    // Keyed on the projection: a view-size change (rotation, foldable, split
    // screen) invalidates a pan built against the old bounds, so zoom resets with it.
    // The map opens filling the view, centred on the selection as far as it can be.
    var scale by remember(projection) { mutableFloatStateOf(MapProjection.MIN_SCALE) }
    var offset by remember(projection) {
        val focus = scene.selectedCountry?.let { hitTester.center(it) }
        val (x, y) = focus?.let(projection::offsetCentring) ?: Pair(0f, 0f)
        mutableStateOf(Offset(x, y))
    }

    val oceanColor = if (darkTheme) VoyagePalette.oceanDark else VoyagePalette.oceanMap
    val hasTexture = texture != null
    val sizes = rememberMarkerSizes()
    val starPath = rememberCapitalStarPath()
    val mark = scene.mark
    val markFrame by rememberMarkFrame(mark)
    val markShape = remember(mark?.country, countries) {
        countries.firstOrNull { it.name == mark?.country }?.let(CountryMarkShape::of)
    }

    Canvas(
        modifier = modifier
            .fillMaxSize()
            // The map is scaled to *fill* the view, so in landscape — and when
            // zoomed — it is wider than the view, and a Canvas does not clip:
            // unclipped it painted over the navigation rail and under the
            // system bar beside it.
            .clipToBounds()
            .pointerInput(projection) {
                detectTransformGestures { centroid, pan, zoom, _ ->
                    val newScale = (scale * zoom)
                        .coerceIn(MapProjection.MIN_SCALE, MapProjection.MAX_SCALE)
                    // Zoom reaches its clamp long before the pinch does, so the
                    // anchor maths uses the scale change that actually happened.
                    val appliedZoom = newScale / scale
                    // Keeping the pinch centroid stationary: it sits this far from
                    // the view centre, and scaling moves it by (1 - zoom) of that.
                    val anchor = Offset(
                        centroid.x - projection.viewWidth / 2f - offset.x,
                        centroid.y - projection.viewHeight / 2f - offset.y,
                    )
                    val panned = offset + pan + anchor * (1f - appliedZoom)
                    val (x, y) = projection.clampOffset(panned.x, panned.y, newScale)
                    scale = newScale
                    offset = Offset(x, y)
                }
            }
            .pointerInput(projection) {
                detectTapGestures { touch ->
                    val point = projection.lonLatAt(
                        touchX = touch.x,
                        touchY = touch.y,
                        scale = scale,
                        offsetX = offset.x,
                        offsetY = offset.y,
                    )
                    val name = hitTester.findCountry(lat = point.lat, lon = point.lon)
                    if (name != null) scene.onCountryTapped(name)
                }
            }
            .pointerInput(projection) {
                // Last in the chain, so it is the innermost handler and its
                // consumption keeps a zoom drag from also panning — as on the
                // globe. Zooms about where the second touch pressed, as a pinch
                // zooms about its centroid.
                var startScale = scale
                var startOffset = offset
                var anchor = Offset.Zero
                detectZoomDrags(
                    onStart = { press ->
                        startScale = scale
                        startOffset = offset
                        anchor = press
                    },
                    onDrag = { travelDp ->
                        val newScale = MapProjection.zoomDragScale(startScale, travelDp)
                        val (x, y) = projection.offsetZoomingAbout(
                            anchorX = anchor.x,
                            anchorY = anchor.y,
                            offsetX = startOffset.x,
                            offsetY = startOffset.y,
                            fromScale = startScale,
                            toScale = newScale,
                        )
                        scale = newScale
                        offset = Offset(x, y)
                    },
                )
            },
    ) {
        drawRect(oceanColor)
        val marking = markFrame

        fun styleOf(name: String): CountryStyle {
            val style = scene.styleFor(name, hasTexture)
            return if (marking != null && name == mark?.country) style.copy(border = marking.border) else style
        }

        // Country shapes go through the pan/zoom matrix so their paths stay as
        // built — the same transform iOS applies to its canvas.
        withTransform({
            translate(size.width / 2f + offset.x, size.height / 2f + offset.y)
            scale(scale, scale, pivot = Offset.Zero)
            translate(-size.width / 2f, -size.height / 2f)
            translate(projection.horizontalOffset, projection.verticalOffset)
        }) {
            // Spans exactly the map rectangle the paths were built in, so the
            // image lines up with the borders — the rect iOS draws it into.
            if (texture != null) {
                drawImage(
                    image = texture,
                    dstSize = IntSize(projection.mapWidth.roundToInt(), projection.mapHeight.roundToInt()),
                )
            }

            val styles = paths.map { styleOf(it.name) }
            for ((country, style) in paths.zip(styles)) {
                drawPath(country.fill, style.fill.brush(country.bounds))
            }

            // Hard light, the blend the globe's materials apply per fragment:
            // neutral gray leaves a color as it is, so the ocean and flat land
            // keep their palette colors and only slopes shade. Over the fills,
            // under the borders — borders and markers are not shaded on the globe.
            if (relief != null) {
                drawImage(
                    image = relief,
                    dstSize = IntSize(projection.mapWidth.roundToInt(), projection.mapHeight.roundToInt()),
                    blendMode = BlendMode.Hardlight,
                )
            }

            val marked = paths.firstOrNull { it.name == mark?.country }
            if (marking != null && marked != null && markShape != null) {
                val center = Offset(projection.mapX(markShape.origin.lon), projection.mapY(markShape.origin.lat))
                val radius = markShape.extentDegrees / 360f * projection.mapWidth
                for (flood in marking.floods) {
                    val stops = flood.stops.map { (at, alpha) -> at to flood.color.copy(alpha = alpha) }
                    drawPath(marked.fill, Brush.radialGradient(*stops.toTypedArray(), center = center, radius = radius))
                }
            }

            for ((country, style) in paths.zip(styles)) {
                val width = style.borderWidth.toPx()
                // Thin borders are hairlines: a stroked path is outlined on the CPU every
                // frame, which made dragging the zoomed-out map lag (#187).
                val stroke = if (width <= HAIRLINE_MAX_PX) HAIRLINE else Stroke(width = width / scale)
                val borderBrush = style.border.brush(country.bounds)
                for (outline in country.outlines) {
                    drawPath(outline, borderBrush, style = stroke)
                }
            }
        }

        // Microstates and small island nations are Point features with no shape to
        // fill: they are dots drawn outside the matrix, sized on the map with a
        // screen-space floor, so they stay visible — and tappable — at every zoom
        // level, as on iOS.
        val dotRadius = projection.dotRadius(sizes.dotRadiusPx, scale)
        for (country in countries) {
            if (!country.isPointCountry) continue
            val coord = country.pointCoordinate ?: continue
            val (x, y) = projection.transform(
                x = projection.viewX(coord.lon),
                y = projection.viewY(coord.lat),
                scale = scale,
                offsetX = offset.x,
                offsetY = offset.y,
            )
            val frame = marking?.takeIf { country.name == mark?.country }
            drawMicrostateDot(
                center = Offset(x, y),
                style = styleOf(country.name),
                radius = dotRadius * (frame?.dotScale ?: 1f),
                flood = frame?.floods?.lastOrNull(),
            )
        }

        // The capital seals mark the selected country only — each of its
        // capitals — as on the globe.
        val selected = scene.selectedCountry?.takeIf { scene.showsCapital }
        val capitals = selected?.let { name -> countries.firstOrNull { it.name == name }?.capitals }.orEmpty()
        for (capital in capitals) {
            val (x, y) = projection.transform(
                x = projection.viewX(capital.lon),
                y = projection.viewY(capital.lat),
                scale = scale,
                offsetX = offset.x,
                offsetY = offset.y,
            )
            drawCapitalSeal(Offset(x, y), starPath, sizes)
        }
    }
}

