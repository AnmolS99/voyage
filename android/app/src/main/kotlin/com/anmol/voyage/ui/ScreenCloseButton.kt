package com.anmol.voyage.ui

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.anmol.voyage.R

/** The round ✕ at the top left that closes every full-screen page — iOS's `CloseToolbarItem`. */
@Composable
fun ScreenCloseButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    contentDescription: String = stringResource(R.string.close),
) {
    FilledTonalIconButton(onClick = onClick, modifier = modifier) {
        Icon(Icons.Rounded.Close, contentDescription = contentDescription)
    }
}
