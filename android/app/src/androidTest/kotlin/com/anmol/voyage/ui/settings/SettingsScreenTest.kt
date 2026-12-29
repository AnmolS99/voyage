package com.anmol.voyage.ui.settings

import android.app.Activity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.UriHandler
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.platform.app.InstrumentationRegistry
import com.anmol.voyage.R
import com.anmol.voyage.state.GlobeStyle
import com.anmol.voyage.store.PurchaseOutcome
import com.anmol.voyage.store.StyleStore
import com.anmol.voyage.state.ThemeMode
import com.anmol.voyage.state.VoyageState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

/**
 * The Settings tab driven as a user would: the theme's segments, the globe
 * style through its preview, the reset behind its dialog, and the rate and
 * privacy policy links.
 */
class SettingsScreenTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private val state = VoyageState()
    private val styles = FakeStyleStore()

    private fun string(id: Int): String =
        InstrumentationRegistry.getInstrumentation().targetContext.getString(id)

    private fun showSettings() {
        composeTestRule.setContent { SettingsScreen(state = state, styles = styles) }
        // The saved state loads on the main thread; a choice made before it lands
        // would be overwritten by the defaults.
        composeTestRule.waitUntil { state.isLoaded }
    }

    private fun open(style: GlobeStyle) {
        composeTestRule.onNodeWithTag(styleOptionTag(style)).performScrollTo().performClick()
        composeTestRule.waitForIdle()
    }

    @Test
    fun usingAPreviewedStyleSelectsItAndClosesThePreview() {
        showSettings()

        open(GlobeStyle.Natural)
        assertEquals(GlobeStyle.Realistic, state.globeStyle)
        composeTestRule.onNodeWithTag(USE_STYLE_TAG).performClick()
        composeTestRule.waitForIdle()

        assertEquals(GlobeStyle.Natural, state.globeStyle)
        composeTestRule.onNodeWithTag(USE_STYLE_TAG).assertDoesNotExist()
        composeTestRule.onNodeWithTag(styleOptionTag(GlobeStyle.Natural)).assertIsSelected()
        composeTestRule.onNodeWithTag(styleOptionTag(GlobeStyle.Realistic)).assertIsNotSelected()
    }

    @Test
    fun closingAPreviewKeepsTheStyle() {
        showSettings()

        open(GlobeStyle.Stylized)
        composeTestRule.onNodeWithText(string(R.string.close)).performClick()
        composeTestRule.waitForIdle()

        assertEquals(GlobeStyle.Realistic, state.globeStyle)
        composeTestRule.onNodeWithTag(USE_STYLE_TAG).assertDoesNotExist()
    }

    @Test
    fun previewingTheCurrentStyleOffersNothingToUse() {
        showSettings()

        open(GlobeStyle.Realistic)

        composeTestRule.onNodeWithText(string(R.string.style_current)).assertIsDisplayed()
        composeTestRule.onNodeWithTag(USE_STYLE_TAG).assertDoesNotExist()
    }

    @Test
    fun aPaidStyleIsUsedOnlyOnceBought() {
        showSettings()

        open(GlobeStyle.Antique)
        composeTestRule.onNodeWithTag(USE_STYLE_TAG).assertDoesNotExist()
        styles.outcome = PurchaseOutcome.Cancelled
        composeTestRule.onNodeWithTag(BUY_STYLE_TAG).performClick()
        composeTestRule.waitForIdle()
        assertEquals(GlobeStyle.Realistic, state.globeStyle)

        styles.outcome = PurchaseOutcome.Unlocked
        composeTestRule.onNodeWithTag(BUY_STYLE_TAG).performClick()
        composeTestRule.waitForIdle()
        assertEquals(GlobeStyle.Antique, state.globeStyle)
        composeTestRule.onNodeWithTag(BUY_STYLE_TAG).assertDoesNotExist()
    }

    @Test
    fun theTerrainSwitchTurnsShadingOffAndOnAgain() {
        showSettings()
        assertTrue(state.showsTerrain)

        composeTestRule.onNodeWithTag(TERRAIN_TAG).performScrollTo().performClick()
        composeTestRule.runOnIdle { assertEquals(false, state.showsTerrain) }

        composeTestRule.onNodeWithTag(TERRAIN_TAG).performClick()
        composeTestRule.runOnIdle { assertTrue(state.showsTerrain) }
    }

    @Test
    fun choosingAThemeSetsItAndMarksItSelected() {
        showSettings()

        composeTestRule.onNodeWithTag(themeOptionTag(ThemeMode.Daylight)).assertIsSelected()
        composeTestRule.onNodeWithTag(themeOptionTag(ThemeMode.Dark)).performClick()

        assertEquals(ThemeMode.Dark, state.themeMode)
        composeTestRule.onNodeWithTag(themeOptionTag(ThemeMode.Dark)).assertIsSelected()
        composeTestRule.onNodeWithTag(themeOptionTag(ThemeMode.Daylight)).assertIsNotSelected()
    }

    @Test
    fun resettingAfterConfirmingClearsWhatWasMarked() {
        showSettings()
        composeTestRule.runOnIdle {
            state.addVisit("France")
            state.addToWishlist("Japan")
            state.setGlobeStyle(GlobeStyle.Natural)
        }

        composeTestRule.onNodeWithTag(RESET_TAG).performScrollTo().performClick()
        composeTestRule.onNodeWithTag(RESET_CONFIRM_TAG).performClick()
        composeTestRule.waitForIdle()

        assertTrue(state.visitedCountries.isEmpty())
        assertTrue(state.wishlistCountries.isEmpty())
        // Preferences are not data, as on iOS.
        assertEquals(GlobeStyle.Natural, state.globeStyle)
        composeTestRule.onNodeWithTag(RESET_CONFIRM_TAG).assertDoesNotExist()
    }

    @Test
    fun cancellingTheResetKeepsEverything() {
        showSettings()
        composeTestRule.runOnIdle { state.addVisit("France") }

        composeTestRule.onNodeWithTag(RESET_TAG).performScrollTo().performClick()
        composeTestRule.onNodeWithText(
            string(R.string.settings_cancel),
        ).performClick()
        composeTestRule.waitForIdle()

        assertEquals(setOf("France"), state.visitedCountries)
        composeTestRule.onNodeWithTag(RESET_CONFIRM_TAG).assertDoesNotExist()
    }

    @Test
    fun thePrivacyPolicyRowOpensThePolicy() {
        val opened = mutableListOf<String>()
        val uriHandler = object : UriHandler {
            override fun openUri(uri: String) {
                opened += uri
            }
        }
        composeTestRule.setContent {
            CompositionLocalProvider(LocalUriHandler provides uriHandler) { SettingsScreen(state = state) }
        }

        composeTestRule.onNodeWithTag(PRIVACY_POLICY_TAG).performScrollTo().performClick()

        assertEquals(listOf(PRIVACY_POLICY_URL), opened)
    }

    @Test
    fun theRateRowOpensThePlayStore() {
        val opened = mutableListOf<String>()
        val uriHandler = object : UriHandler {
            override fun openUri(uri: String) {
                opened += uri
            }
        }
        composeTestRule.setContent {
            CompositionLocalProvider(LocalUriHandler provides uriHandler) { SettingsScreen(state = state) }
        }

        composeTestRule.onNodeWithTag(RATE_APP_TAG).performScrollTo().performClick()

        assertEquals(listOf(PLAY_STORE_APP_URI), opened)
    }

    @Test
    fun withoutThePlayStoreTheRateRowOpensTheWebPage() {
        val opened = mutableListOf<String>()
        val uriHandler = object : UriHandler {
            override fun openUri(uri: String) {
                // What Compose's handler throws when no app takes the link.
                require(!uri.startsWith("market:")) { "No app for $uri" }
                opened += uri
            }
        }
        composeTestRule.setContent {
            CompositionLocalProvider(LocalUriHandler provides uriHandler) { SettingsScreen(state = state) }
        }

        composeTestRule.onNodeWithTag(RATE_APP_TAG).performScrollTo().performClick()

        assertEquals(listOf(PLAY_STORE_WEB_URL), opened)
    }
}

private class FakeStyleStore : StyleStore {
    var outcome = PurchaseOutcome.Cancelled
    override var owned by mutableStateOf<Set<GlobeStyle>?>(emptySet())
    override val prices = mapOf(GlobeStyle.Antique to "$1.99")

    override suspend fun loadPrices() = Unit

    override suspend fun buy(activity: Activity, style: GlobeStyle): PurchaseOutcome {
        if (outcome == PurchaseOutcome.Unlocked) owned = setOf(style)
        return outcome
    }
}
