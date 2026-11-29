package com.anmol.voyage.ui.theme

import android.provider.Settings
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext

/**
 * Whether the user has turned animations off, Android's nearest to iOS's
 * Reduce Motion. Compose already skips most motion then; screens with their own
 * motion (the countries dock, the account setup's game badges) drop it too, as
 * iOS does.
 */
@Composable
fun rememberReduceMotion(): Boolean {
    val resolver = LocalContext.current.contentResolver
    return remember(resolver) {
        Settings.Global.getFloat(resolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f
    }
}
