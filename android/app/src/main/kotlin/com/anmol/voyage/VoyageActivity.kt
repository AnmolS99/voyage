package com.anmol.voyage

import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.lifecycle.ViewModelProvider
import com.anmol.voyage.account.OnlineServices
import com.anmol.voyage.daily.DailyLink
import com.anmol.voyage.state.VoyageState
import com.anmol.voyage.store.PlayStyleStore
import com.anmol.voyage.ui.settings.LauncherIcon
import com.anmol.voyage.ui.theme.VoyageTheme
import com.anmol.voyage.ui.theme.isDarkNow

class VoyageActivity : ComponentActivity() {

    private val voyageState: VoyageState by lazy {
        ViewModelProvider(this, VoyageState.Factory).get(VoyageState::class.java)
    }

    /** Set by the link shared results end with, until [VoyageApp] has answered it. */
    private var dailyRequest by mutableStateOf<DailyLink?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        // Splash Screen API (backported to API 26 by core-splashscreen).
        val splashScreen = installSplashScreen()
        // Saved state decides the theme, so holding the splash until it is read
        // is what keeps a cold start from flashing the wrong one. The read is a
        // single small file; the flag is set even if it fails, so this cannot
        // wedge the launch.
        splashScreen.setKeepOnScreenCondition { !voyageState.isLoaded }
        // Draw behind the system bars; every screen consumes insets itself.
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        // A recreated activity still holds the intent it has already answered.
        if (savedInstanceState == null) handleLink(intent)

        setContent {
            val darkTheme = voyageState.themeMode.isDarkNow()
            // The user's choice can disagree with the system's, and the system
            // bar icons follow the app, not the system.
            LaunchedEffect(darkTheme) {
                enableEdgeToEdge(
                    statusBarStyle = SystemBarStyle.auto(
                        Color.TRANSPARENT,
                        Color.TRANSPARENT,
                    ) { darkTheme },
                    navigationBarStyle = SystemBarStyle.auto(
                        LIGHT_NAV_BAR_SCRIM,
                        DARK_NAV_BAR_SCRIM,
                    ) { darkTheme },
                )
            }

            VoyageTheme(darkTheme = darkTheme) {
                VoyageApp(
                    state = voyageState,
                    dailyRequest = dailyRequest,
                    onDailyRequestHandled = { dailyRequest = null },
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleLink(intent)
    }

    private fun handleLink(intent: Intent) {
        DailyLink.parse(intent.dataString)?.let { dailyRequest = it }
    }

    override fun onStart() {
        super.onStart()
        OnlineServices.instance.appBecameActive()
        PlayStyleStore.instance.refresh()
    }

    override fun onStop() {
        super.onStop()
        // Swapping the launcher alias closes the screen it opened, so a new
        // app icon waits until voyage is out of sight. Not on rotation, which
        // stops the activity only to recreate it.
        if (!isChangingConfigurations) LauncherIcon.applyPending(this)
    }

    private companion object {
        // Scrims drawn behind three-button navigation only, from the AndroidX
        // edge-to-edge guidance; gesture navigation stays fully transparent.
        val LIGHT_NAV_BAR_SCRIM = Color.argb(0xe6, 0xff, 0xff, 0xff)
        val DARK_NAV_BAR_SCRIM = Color.argb(0x80, 0x1b, 0x1b, 0x1b)
    }
}
