package com.anmol.voyage.ui

import android.os.Build
import android.view.Window
import android.view.WindowManager
import androidx.annotation.RequiresApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.TouchApp
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import androidx.core.view.WindowCompat
import com.anmol.voyage.R
import java.util.function.Consumer
import kotlin.math.roundToInt

/**
 * A full-window dialog that floats [content] on a dark scrim, blurred where the
 * device allows it. Tapping the scrim dismisses, as does the system back gesture.
 *
 * @param visibility how much of the dialog shows, from 0 to 1, so a caller can
 *   fade it out: the window itself closes without an animation.
 */
@Composable
fun SpotlightDialog(
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    visibility: () -> Float = { 1f },
    content: @Composable BoxScope.() -> Unit,
) {
    Dialog(
        onDismissRequest = onDismiss,
        // Behind the system bars, as the app itself draws: a dialog otherwise
        // stops at the status bar, leaving the screen behind undimmed above it.
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
    ) {
        EdgeToEdgeDialogWindow(darkIcons = false)

        val blurred = dialogBackgroundBlur(BLUR_RADIUS, visibility)

        // The scrim is dark whatever the theme, so the text on it is light in both.
        CompositionLocalProvider(LocalContentColor provides ON_SCRIM) {
            Box(
                modifier = modifier
                    .graphicsLayer { alpha = visibility() }
                    .fillMaxSize()
                    .background(
                        MaterialTheme.colorScheme.scrim.copy(
                            alpha = if (blurred) SCRIM_OVER_BLUR_ALPHA else SCRIM_ALPHA,
                        ),
                    )
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClickLabel = stringResource(R.string.close),
                        onClick = onDismiss,
                    ),
                contentAlignment = Alignment.Center,
                content = content,
            )
        }
    }
}

@Composable
fun DragToSpinHint(modifier: Modifier = Modifier) {
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Icon(
            imageVector = Icons.Rounded.TouchApp,
            contentDescription = null,
            tint = ON_SCRIM_MUTED,
            modifier = Modifier.size(16.dp),
        )
        Text(
            text = stringResource(R.string.drag_to_spin),
            style = MaterialTheme.typography.labelLarge,
            color = ON_SCRIM_MUTED,
        )
    }
}

/**
 * Asks the platform to blur whatever is behind this dialog, and reports whether
 * it is actually blurring.
 *
 * Cross-window blur exists from API 31 but is not a given even there: it is off
 * on devices that cannot afford it, and the system switches it off at runtime
 * for battery saver. So this listens rather than asking once — the answer can
 * change while the dialog is open, and the scrim behind it has to thicken the
 * moment it does.
 */
@Composable
private fun dialogBackgroundBlur(radius: Dp, visibility: () -> Float): Boolean {
    val view = LocalView.current
    val radiusPx = with(LocalDensity.current) { radius.roundToPx() }
    var blurring by remember { mutableStateOf(false) }

    LaunchedEffect(view, radiusPx) {
        val window = (view.parent as? DialogWindowProvider)?.window
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S || window == null) return@LaunchedEffect
        snapshotFlow { (radiusPx * visibility()).roundToInt() }.collect { window.blurBehind(it) }
    }

    DisposableEffect(view) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S || view.parent !is DialogWindowProvider) {
            return@DisposableEffect onDispose { }
        }

        // Called immediately with the current state, and again on every change.
        val windowManager = view.context.getSystemService(WindowManager::class.java)
        val listener = Consumer<Boolean> { enabled -> blurring = enabled }
        windowManager.addCrossWindowBlurEnabledListener(listener)
        onDispose { windowManager.removeCrossWindowBlurEnabledListener(listener) }
    }

    return blurring
}

/**
 * Lets this dialog's window reach into the status bar and display cutout, with
 * the bars themselves transparent and their icons light unless [darkIcons].
 * `decorFitsSystemWindows = false` alone lays the content out under the bars
 * but leaves the cutout band, and on older releases the bars' own color, to
 * the platform.
 */
@Composable
internal fun EdgeToEdgeDialogWindow(darkIcons: Boolean) {
    val view = LocalView.current
    DisposableEffect(view, darkIcons) {
        val window = (view.parent as? DialogWindowProvider)?.window
        if (window != null) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                window.attributes = window.attributes.apply {
                    layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
                }
            } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                window.attributes = window.attributes.apply {
                    layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
                }
            }
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.VANILLA_ICE_CREAM) {
                // Edge-to-edge from API 35 on; before it the bars keep a color.
                @Suppress("DEPRECATION")
                window.statusBarColor = android.graphics.Color.TRANSPARENT
                @Suppress("DEPRECATION")
                window.navigationBarColor = android.graphics.Color.TRANSPARENT
            }
            WindowCompat.getInsetsController(window, view).apply {
                isAppearanceLightStatusBars = darkIcons
                isAppearanceLightNavigationBars = darkIcons
            }
        }
        onDispose { }
    }
}

@RequiresApi(Build.VERSION_CODES.S)
private fun Window.blurBehind(radiusPx: Int) {
    addFlags(WindowManager.LayoutParams.FLAG_BLUR_BEHIND)
    // The params have to be handed back for the change to take effect.
    attributes = attributes.apply { blurBehindRadius = radiusPx }
}

private val BLUR_RADIUS = 32.dp

/** Without a blur, dark enough that the screen behind stops competing with the text. */
private const val SCRIM_ALPHA = 0.72f

/** The same scrim over a blur, which is already doing most of the separating. */
private const val SCRIM_OVER_BLUR_ALPHA = 0.4f

private val ON_SCRIM = Color.White

internal val ON_SCRIM_MUTED = Color.White.copy(alpha = 0.72f)
