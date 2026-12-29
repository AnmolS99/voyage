package com.anmol.voyage.ui.visits

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import com.anmol.voyage.state.VisitDraft
import org.junit.Assert.assertEquals
import org.junit.Test

/** Mirrors iOS's `VisitTests.testPhotosFillTheCard`. */
class VisitCardLayoutTest {

    @Test
    fun `photos fill the card`() {
        for (count in 1..VisitDraft.PHOTO_LIMIT) {
            val slots = VisitCardLayout.slots(count)
            assertEquals(count, slots.size)
            assertEquals(VisitCardLayout.size.width, slots.maxOf { it.right }, 0.01f)
            assertEquals(VisitCardLayout.size.height, slots.maxOf { it.bottom }, 0.01f)
        }
        assertEquals(1, VisitCardLayout.slots(0).size)
    }

    @Test
    fun `the question names the country`() {
        assertEquals("Japan", withArticle("Japan"))
        assertEquals("the Netherlands", withArticle("Netherlands"))
        assertEquals("the Bahamas", withArticle("The Bahamas"))
    }

    @Test
    fun `the tapped photo grows over the others`() {
        val pager = Size(400f, 430f)
        assertEquals(VisitCardLayout.slots(3)[2], VisitCardLayout.photo(2, 3, position = 2f, pager, progress = 0f))
        assertEquals(Rect(Offset.Zero, pager), VisitCardLayout.photo(2, 3, position = 2f, pager, progress = 1f))
        // Halfway, the cover still fills the top beneath it; open, it is a page to the left.
        assertEquals(Offset.Zero, VisitCardLayout.photo(0, 3, position = 2f, pager, progress = 0.5f).topLeft)
        assertEquals(-806f, VisitCardLayout.photo(0, 3, position = 2f, pager, progress = 1f).left, 0.01f)
    }
}
