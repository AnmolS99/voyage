package com.anmol.voyage.ui.map

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import com.anmol.voyage.data.GeoJsonCountry
import com.anmol.voyage.data.LatLon
import com.anmol.voyage.data.Ring
import com.anmol.voyage.globe.PolygonTriangulator
import kotlin.math.PI
import kotlin.math.hypot
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * The selected country lighting up as it is marked: its color floods out from
 * the capital, holds, then fades and leaves the border. Removing a mark only
 * fades. Drawn by the globe and the map, and the same as iOS's `CountryMark`.
 *
 * Times are in nanoseconds on the frame clock, durations in seconds.
 *
 * @param extent the country's [CountryMarkShape.extentChord], null for a dot.
 * @property color null when a mark was removed.
 */
class CountryMark(
    val country: String,
    extent: Float?,
    val color: Color?,
    fromBorder: MapShading,
    val toBorder: MapShading,
    interrupting: CountryMark?,
    private val startNanos: Long,
) {
    private val interrupted: Frame? =
        interrupting?.takeIf { it.country == country && !it.isFinished(startNanos) }?.frame(startNanos)
    val fromBorder: MapShading = interrupted?.border ?: fromBorder

    /** What an interrupted mark had on screen, fading out under this one. */
    val residual: Flood? = interrupted?.floods?.lastOrNull()

    /** @property reach how far the front has come, in extents. The country is covered at `1 + EDGE`. */
    data class Flood(val color: Color, val reach: Float, val opacity: Float) {

        /** Land beyond the main landmass lights up with its far edge. */
        fun alpha(distance: Float): Float =
            ((reach - distance.coerceAtMost(1f)) / EDGE).coerceIn(0f, 1f) * opacity

        /** [alpha] as the stops of a radial gradient one extent wide. */
        val stops: List<Pair<Float, Float>>
            get() = listOf(0f, (reach - EDGE).coerceIn(0f, 1f), reach.coerceAtMost(1f), 1f).map { it to alpha(it) }

        /** A microstate's flood is a disc: its radius, as a share of the dot's. */
        val dotRadius: Float get() = reach.coerceAtMost(1f) * opacity
    }

    /** @property floods bottom to top. */
    data class Frame(val floods: List<Flood>, val border: MapShading, val dotScale: Float)

    val spreadSeconds: Float = maxOf(MIN_SPREAD_SECONDS, (1f + EDGE) * (extent ?: 0f) / SPREAD_SPEED)

    val duration: Float = if (color == null) REMOVAL_SECONDS else spreadSeconds + HOLD_SECONDS + SETTLE_SECONDS

    private fun elapsed(nanos: Long): Float = ((nanos - startNanos) / 1e9f).coerceAtLeast(0f)

    fun isFinished(nanos: Long): Boolean = elapsed(nanos) >= duration

    /** [calm], for reduced motion, fades the color in place. */
    fun frame(nanos: Long, calm: Boolean = false): Frame {
        val elapsed = elapsed(nanos)
        val covered = 1f + EDGE
        val fading = residual?.takeIf { elapsed < REMOVAL_SECONDS }?.let {
            it.copy(
                reach = if (calm) covered else it.reach,
                opacity = it.opacity * (1f - elapsed / REMOVAL_SECONDS),
            )
        }
        if (color == null) {
            return Frame(listOfNotNull(fading), fromBorder.blended(toBorder, elapsed / REMOVAL_SECONDS), dotScale = 1f)
        }

        val spread = (elapsed / spreadSeconds).coerceAtMost(1f)
        val fadeIn = easeOut((elapsed / MIN_SPREAD_SECONDS).coerceAtMost(1f))
        val settle = ((elapsed - spreadSeconds - HOLD_SECONDS) / SETTLE_SECONDS).coerceIn(0f, 1f)
        val flood = Flood(
            color = color,
            reach = if (calm) covered else covered * spread,
            opacity = (if (calm) fadeIn else 1f) * (1f - easeOut(settle)),
        )
        return Frame(
            floods = listOfNotNull(fading, flood),
            border = fromBorder.blended(toBorder, (elapsed - spreadSeconds + BORDER_SECONDS) / BORDER_SECONDS),
            dotScale = if (calm) 1f else 1f + DOT_PULSE * sin(PI.toFloat() * spread),
        )
    }

    companion object {
        /** How fast the front crosses the globe, in chords of the unit sphere per second. */
        const val SPREAD_SPEED = 2.05f

        /** Small countries take this long, or theirs would be over in a blink. */
        const val MIN_SPREAD_SECONDS = 0.35f
        const val HOLD_SECONDS = 0.1f
        const val SETTLE_SECONDS = 0.25f
        const val REMOVAL_SECONDS = 0.15f
        const val BORDER_SECONDS = 0.15f

        /** Width of the flood's soft front, as a share of the country's extent. */
        const val EDGE = 0.3f
        const val DOT_PULSE = 0.35f

        private fun easeOut(progress: Float): Float {
            val left = 1f - progress
            return 1f - left * left * left
        }

        /** This border on its way to [other]. The gradient swaps halfway. */
        private fun MapShading.blended(other: MapShading, progress: Float): MapShading = when {
            progress <= 0f -> this
            progress >= 1f -> other
            this is MapShading.Solid && other is MapShading.Solid -> MapShading.Solid(lerp(color, other.color, progress))
            else -> if (progress < 0.5f) this else other
        }
    }
}

/**
 * Where a country's flood starts and how far it has to go: to the main
 * landmass's farthest point, in map degrees and as a chord of the unit globe.
 */
class CountryMarkShape private constructor(val origin: LatLon, val extentDegrees: Float, val extentChord: Float) {

    companion object {

        /** Null for a country with no shape, which is drawn as a dot. */
        fun of(country: GeoJsonCountry): CountryMarkShape? {
            // Overseas land is left out, or French Guiana would set the pace for France.
            val main = country.polygons.maxByOrNull { Box(it).area } ?: return null
            val origin = country.capital?.let { LatLon(it.lat, it.lon) } ?: Box(main).center
            val center = PolygonTriangulator.latLonToSphere(origin.lat, origin.lon, 1f)

            var degrees = 0.0
            var chord = 0f
            for (i in 0 until main.size) {
                degrees = maxOf(degrees, hypot(main.lon(i) - origin.lon, main.lat(i) - origin.lat))
                val p = PolygonTriangulator.latLonToSphere(main.lat(i), main.lon(i), 1f)
                val dx = p.x - center.x
                val dy = p.y - center.y
                val dz = p.z - center.z
                chord = maxOf(chord, sqrt(dx * dx + dy * dy + dz * dz))
            }
            if (degrees <= 0.0 || chord <= 0f) return null
            return CountryMarkShape(origin, degrees.toFloat(), chord)
        }
    }

    private class Box(ring: Ring) {
        private val lons = (0 until ring.size).map(ring::lon)
        private val lats = (0 until ring.size).map(ring::lat)
        val area = if (ring.size == 0) 0.0 else (lons.max() - lons.min()) * (lats.max() - lats.min())
        val center get() = LatLon((lats.min() + lats.max()) / 2, (lons.min() + lons.max()) / 2)
    }
}
