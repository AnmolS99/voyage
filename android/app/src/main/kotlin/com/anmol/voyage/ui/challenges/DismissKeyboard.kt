package com.anmol.voyage.ui.challenges

import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusManager
import androidx.compose.ui.input.pointer.pointerInput

/**
 * A tap here that nothing inside takes — not a button, a suggestion or the
 * field itself, nor a scroll — drops [focusManager]'s focus, which puts the
 * keyboard away. Android's Done key submits a guess and keeps the keyboard up,
 * so this is how a guess field is left.
 */
fun Modifier.dismissKeyboardOnTap(focusManager: FocusManager): Modifier =
    pointerInput(focusManager) { detectTapGestures { focusManager.clearFocus() } }
