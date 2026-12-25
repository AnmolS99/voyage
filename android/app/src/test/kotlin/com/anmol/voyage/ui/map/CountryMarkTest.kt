package com.anmol.voyage.ui.map

import androidx.compose.ui.graphics.Color
import com.anmol.voyage.data.Capital
import com.anmol.voyage.data.GeoJsonCountry
import com.anmol.voyage.data.Ring
import com.anmol.voyage.ui.theme.VoyagePalette
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** iOS `CountryMarkTests` pins the same timings. */
class CountryMarkTest {

    private val plain = MapShading.Solid(Color.Black)
    private val visited = MapShading.Solid(VoyagePalette.visited)

    private fun nanos(seconds: Double) = (seconds * 1e9).toLong()

    private fun mark(
        color: Color?,
        from: MapShading = plain,
        to: MapShading = visited,
        interrupting: CountryMark? = null,
        at: Double = 0.0,
        extent: Float? = null,
    ) = CountryMark("Norway", extent, color, from, to, interrupting, nanos(at))

    @Test
    fun `the flood spreads, holds and settles into the border`() {
        val mark = mark(VoyagePalette.visited)
        assertEquals(0.7f, mark.duration, 1e-5f)

        val first = mark.frame(nanos(0.0))
        assertEquals(0f, first.floods.last().alpha(0f), 0f)
        assertEquals(plain, first.border)

        val halfway = mark.frame(nanos(0.1)).floods.last()
        assertTrue(halfway.alpha(0f) > halfway.alpha(1f))

        val covered = mark.frame(nanos(0.4))
        assertEquals(1f, covered.floods.last().alpha(1f), 1e-5f)
        assertEquals(visited, covered.border)

        assertEquals(0f, mark.frame(nanos(0.701)).floods.last().opacity, 1e-5f)
        assertFalse(mark.isFinished(nanos(0.69)))
        assertTrue(mark.isFinished(nanos(0.701)))
    }

    @Test
    fun `large countries flood at one speed`() {
        fun traveled(extent: Float) =
            mark(VoyagePalette.visited, extent = extent).frame(nanos(0.2)).floods.last().reach * extent
        assertEquals(traveled(0.6f), traveled(1.03f), 1e-5f)
        assertEquals(0.653f, mark(VoyagePalette.visited, extent = 1.03f).spreadSeconds, 0.001f)
        assertEquals(0.35f, mark(VoyagePalette.visited, extent = 0.1f).spreadSeconds, 0f)
    }

    @Test
    fun `land beyond the main landmass lights up with its edge`() {
        val flood = CountryMark.Flood(VoyagePalette.visited, reach = 1.1f, opacity = 1f)
        assertEquals(flood.alpha(1f), flood.alpha(5f), 0f)
    }

    @Test
    fun `gradient stops follow the alpha`() {
        for (reach in listOf(0f, 0.1f, 0.6f, 1.1f, 1.3f)) {
            val flood = CountryMark.Flood(VoyagePalette.visited, reach, opacity = 0.8f)
            for ((a, b) in flood.stops.zipWithNext()) {
                assertTrue(a.first <= b.first)
                assertEquals(flood.alpha((a.first + b.first) / 2), (a.second + b.second) / 2, 1e-5f)
            }
        }
    }

    @Test
    fun `removing only fades`() {
        val removal = mark(null, from = visited, to = plain)
        assertEquals(0.15f, removal.duration, 0f)
        assertTrue(removal.frame(nanos(0.0)).floods.isEmpty())
        assertEquals(visited, removal.frame(nanos(0.0)).border)
        assertEquals(plain, removal.frame(nanos(0.151)).border)
    }

    @Test
    fun `an interrupted mark carries on from what was shown`() {
        val visit = mark(VoyagePalette.visited)
        val shown = visit.frame(nanos(0.3))
        val removal = mark(null, from = visited, to = plain, interrupting = visit, at = 0.3)
        assertEquals(shown.floods, removal.frame(nanos(0.3)).floods)
        assertEquals(shown.border, removal.frame(nanos(0.3)).border)
        assertTrue(removal.frame(nanos(0.451)).floods.isEmpty())

        val wish = mark(VoyagePalette.wishlist, visited, MapShading.VisitedWishlist, visit, at = 0.3)
        assertEquals(
            listOf(VoyagePalette.visited, VoyagePalette.wishlist),
            wish.frame(nanos(0.3)).floods.map { it.color },
        )

        assertNull(mark(null, interrupting = visit, at = 1.0).residual)
    }

    @Test
    fun `reduced motion fades in place`() {
        val frame = mark(VoyagePalette.visited).frame(nanos(0.1), calm = true)
        val flood = frame.floods.last()
        assertEquals(flood.alpha(0f), flood.alpha(1f), 1e-5f)
        assertTrue(flood.opacity < 1f)
        assertEquals(1f, frame.dotScale, 0f)
    }

    @Test
    fun `overseas land does not stretch the flood`() {
        fun square(west: Double, south: Double, size: Double) = Ring(
            doubleArrayOf(west, south, west + size, south, west + size, south + size, west, south + size, west, south),
        )
        val country = GeoJsonCountry(
            name = "Test", isoCode = null, continent = null,
            capital = Capital("Middle", lat = 5.0, lon = 5.0), otherCapitals = emptyList(),
            polygons = listOf(square(-60.0, 0.0, 3.0), square(0.0, 0.0, 10.0)), holes = emptyList(),
            isPointCountry = false, pointCoordinate = null,
        )
        assertEquals(7.07f, CountryMarkShape.of(country)!!.extentDegrees, 0.01f)
    }
}
