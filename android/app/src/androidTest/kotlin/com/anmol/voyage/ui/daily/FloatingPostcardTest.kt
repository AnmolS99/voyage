package com.anmol.voyage.ui.daily

import android.graphics.Bitmap
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.unit.dp
import androidx.core.graphics.createBitmap
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class FloatingPostcardTest {
    @get:Rule
    val compose = createComposeRule()

    @Test
    fun draggingTheCardLeavesThePageStill() {
        val scroll = ScrollState(0)
        // The card never stops hovering, so the clock is driven by hand.
        compose.mainClock.autoAdvance = false
        compose.setContent {
            Column(Modifier.fillMaxWidth().verticalScroll(scroll).padding(20.dp)) {
                FloatingPostcard(createBitmap(1080, 1350, Bitmap.Config.ARGB_8888), "postcard", Modifier.width(240.dp))
                Spacer(Modifier.fillMaxWidth().height(2000.dp).testTag("page"))
            }
        }
        compose.mainClock.advanceTimeBy(100)
        compose.onNodeWithContentDescription("postcard").performTouchInput { swipeUp() }
        compose.mainClock.advanceTimeBy(500)
        assertEquals(0, scroll.value)

        compose.onNodeWithTag("page").performTouchInput { swipeUp(startY = 400f, endY = 100f) }
        compose.mainClock.advanceTimeBy(500)
        assertTrue(scroll.value > 0)
    }
}
