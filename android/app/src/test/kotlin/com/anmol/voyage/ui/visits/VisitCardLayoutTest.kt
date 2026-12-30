package com.anmol.voyage.ui.visits

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import com.anmol.voyage.state.VisitDraft
import org.junit.Assert.assertEquals
import org.junit.Test

/** Mirrors the card's tests in iOS's `VisitTests`. */
class VisitCardLayoutTest {

    @Test
    fun `photos fill the card`() {
        for (count in 1..VisitDraft.PHOTO_LIMIT) {
            val slots = VisitCardLayout.slots(count, VisitCardLayout.size)
            assertEquals(count, slots.size)
            assertEquals(VisitCardLayout.size.width, slots.maxOf { it.right }, 0.01f)
            assertEquals(VisitCardLayout.size.height, slots.maxOf { it.bottom }, 0.01f)
        }
        assertEquals(1, VisitCardLayout.slots(0, VisitCardLayout.size).size)
    }

    @Test
    fun `the question names the country`() {
        assertEquals("Japan", withArticle("Japan"))
        assertEquals("the Netherlands", withArticle("Netherlands"))
        assertEquals("the Bahamas", withArticle("The Bahamas"))
    }

    @Test
    fun `the tapped photo grows over the others`() {
        val size = Size(400f, 800f)
        fun photo(index: Int, progress: Float) = VisitCardLayout.photo(index, 3, position = 2f, size, progress)
        assertEquals(VisitCardLayout.slots(3, size)[2], photo(2, 0f))
        assertEquals(Rect(0f, 0f, 400f, 528f), photo(2, 1f))
        // Halfway, the cover still fills the top beneath it; open, it is a page to the left.
        assertEquals(Offset.Zero, photo(0, 0.5f).topLeft)
        assertEquals(-806f, photo(0, 1f).left, 0.01f)
    }

    @Test
    fun `the card on show follows the scroll`() {
        assertEquals(0, VisitCardLayout.onShow(scrolled = -30f, count = 3, end = 520f))
        assertEquals(1, VisitCardLayout.onShow(scrolled = 294f, count = 3, end = 520f))
        assertEquals(1, VisitCardLayout.onShow(scrolled = 226f, count = 2, end = 226f))
        assertEquals(1f, VisitCardLayout.scale(0f))
        assertEquals(0.95f, VisitCardLayout.scale(2f))
        assertEquals(-13f, VisitCardLayout.drift(2f))
    }

    @Test
    fun `the open year is level with the buttons`() {
        val middle = VisitCardLayout.openYearTop(insetTop = 60f) + VisitCardLayout.YEAR_SIZE * VisitCardLayout.OPEN_YEAR_SCALE / 2
        assertEquals(VisitCardLayout.buttonsTop(insetTop = 60f) + VisitCardLayout.BUTTON_SIZE / 2, middle, 0.01f)
    }
}
