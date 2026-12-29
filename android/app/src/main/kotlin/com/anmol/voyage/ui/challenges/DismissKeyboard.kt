package com.anmol.voyage.ui.challenges

import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusManager
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.input.pointer.pointerInput

/**
 * A tap here that nothing inside takes — not a button, a suggestion or the
 * field itself, nor a scroll — drops [focusManager]'s focus, which puts the
 * keyboard away. Android's Done key submits a guess and keeps the keyboard up,
 * so this is how a guess field is left.
 */
fun Modifier.dismissKeyboardOnTap(focusManager: FocusManager): Modifier =
    pointerInput(focusManager) { detectTapGestures { focusManager.clearFocus() } }

/**
 * Focuses the field when its page first opens, but not again when the page comes back
 * after a rotation or another tab.
 */
@Composable
fun KeyboardOnOpening(focusRequester: FocusRequester, enabled: Boolean) {
    var hasOpened by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        // Guarded because the request can race a sheet's entry animation.
        if (enabled && !hasOpened) runCatching { focusRequester.requestFocus() }
        hasOpened = true
    }
}
