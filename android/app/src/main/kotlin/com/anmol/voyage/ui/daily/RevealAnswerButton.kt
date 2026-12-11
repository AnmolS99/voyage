package com.anmol.voyage.ui.daily

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import com.anmol.voyage.R
import com.anmol.voyage.ui.challenges.ConfirmDialog

/** "Gave up after 3 guesses", or before any just "Gave up" — iOS's `DailyStrings.gaveUpAfter`. */
@Composable
internal fun gaveUpText(guesses: Int): String =
    if (guesses == 0) stringResource(R.string.daily_gave_up) else pluralStringResource(R.plurals.daily_gave_up_after, guesses, guesses)

/** Ends a daily game unsolved, once the player confirms it — iOS's `RevealAnswerButton`. */
@Composable
internal fun RevealAnswerButton(onReveal: () -> Unit, modifier: Modifier = Modifier) {
    var confirming by remember { mutableStateOf(false) }
    TextButton(onClick = { confirming = true }, modifier = modifier.fillMaxWidth()) {
        Text(stringResource(R.string.daily_reveal_answer), color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
    if (confirming) {
        ConfirmDialog(
            title = R.string.daily_reveal_title,
            message = R.string.daily_reveal_message,
            confirm = R.string.daily_reveal_answer,
            onConfirm = {
                confirming = false
                onReveal()
            },
            onDismiss = { confirming = false },
            dismiss = R.string.daily_keep_playing,
        )
    }
}
