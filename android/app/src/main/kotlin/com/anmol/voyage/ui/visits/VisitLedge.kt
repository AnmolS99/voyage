package com.anmol.voyage.ui.visits

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.CalendarToday
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.anmol.voyage.R
import com.anmol.voyage.state.VisitDraft
import com.anmol.voyage.ui.theme.Fold
import com.anmol.voyage.ui.theme.VoyagePalette
import com.anmol.voyage.ui.theme.isDarkSurface
import com.anmol.voyage.ui.theme.rememberLastNonNull

internal sealed interface VisitLedgeMode {
    data object Ask : VisitLedgeMode
    data object Form : VisitLedgeMode
    data class Saved(val cover: String?) : VisitLedgeMode
}

internal val LEDGE_HEADER_HEIGHT = 46.dp

/**
 * The strip behind the dock's card: it asks when you were there, grows into the
 * form, and folds back to say the visit is saved — iOS's `VisitLedge`.
 *
 * @param mode null while there is nothing to ask.
 * @param tuck how far the strip reaches in behind the card, which is also its
 *   own corner radius.
 */
@Composable
internal fun VisitLedge(
    mode: VisitLedgeMode?,
    country: String,
    draft: VisitDraft?,
    tuck: Dp,
    showsHeader: Boolean,
    maxFormHeight: Dp,
    onAdd: () -> Unit,
    onEdit: ((VisitDraft) -> VisitDraft) -> Unit,
    onSave: () -> Unit,
    onClose: () -> Unit,
    onSee: () -> Unit,
) {
    // Still drawn while the strip or the form folds away.
    val shown = rememberLastNonNull(mode)
    val shownDraft = rememberLastNonNull(draft)
    val isForm = mode == VisitLedgeMode.Form
    val focus = LocalFocusManager.current
    LaunchedEffect(isForm) { if (!isForm) focus.clearFocus() }

    Fold(
        open = mode != null,
        collapsed = tuck,
        // The strip rises just after the button that called it.
        openDelayMillis = 90,
        modifier = Modifier
            .clip(RoundedCornerShape(topStart = tuck, topEnd = tuck))
            .background(VoyagePalette.dockLedge(isDarkSurface())),
    ) {
        Column(modifier = Modifier.pointerInput(Unit) { awaitPointerEventScope { while (true) awaitPointerEvent() } }) {
            Fold(open = showsHeader) {
                if (shown != null) Header(shown, country, onClick = if (shown is VisitLedgeMode.Saved) onSee else onAdd, onClose = onClose)
            }
            Fold(open = isForm) {
                if (shownDraft != null) {
                    key(shownDraft.id) {
                        Column(modifier = Modifier.heightIn(max = maxFormHeight).verticalScroll(rememberScrollState())) {
                            VisitForm(shownDraft, onEdit, onSave)
                        }
                    }
                }
            }
            Spacer(Modifier.height(tuck))
        }
    }
}

@Composable
private fun Header(mode: VisitLedgeMode, country: String, onClick: () -> Unit, onClose: () -> Unit) {
    val isForm = mode == VisitLedgeMode.Form
    val isSaved = mode is VisitLedgeMode.Saved
    val formShown by animateFloatAsState(if (isForm) 1f else 0f)
    Box(contentAlignment = Alignment.CenterEnd) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(LEDGE_HEADER_HEIGHT)
                .clickable(enabled = !isForm, role = Role.Button, onClick = onClick)
                .padding(start = 16.dp, end = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(9.dp),
        ) {
            HeaderIcon(mode)
            AnimatedContent(
                targetState = isSaved,
                transitionSpec = { fadeIn() togetherWith fadeOut() using null },
                modifier = Modifier.weight(1f),
                label = "ledge title",
            ) { saved ->
                if (saved) Title(stringResource(R.string.visit_saved)) else Question(country)
            }
            Row(modifier = Modifier.graphicsLayer { alpha = 1 - formShown }, verticalAlignment = Alignment.CenterVertically) {
                Text(
                    stringResource(if (isSaved) R.string.visit_see else R.string.visit_prompt_action),
                    style = textStyle(15, FontWeight.SemiBold),
                    color = visitAccent(),
                    maxLines = 1,
                )
                Icon(
                    Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                    contentDescription = null,
                    tint = visitAccent(),
                    modifier = Modifier.size(20.dp),
                )
            }
        }
        if (isForm) {
            val label = stringResource(R.string.close)
            Box(
                modifier = Modifier
                    .padding(end = 5.dp)
                    .graphicsLayer { alpha = formShown }
                    .size(44.dp)
                    .clip(CircleShape)
                    .clickable(role = Role.Button, onClick = onClose)
                    .semantics { contentDescription = label }
                    .padding(7.dp)
                    .background(subtleFill(), CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    Icons.Rounded.Close,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(17.dp),
                )
            }
        }
    }
}

/** Names the country, unless the name is too long for the strip. */
@Composable
private fun Question(country: String) {
    val full = stringResource(R.string.visit_prompt_country, withArticle(country))
    val style = displayStyle(TITLE_SIZE)
    val measurer = rememberTextMeasurer()
    BoxWithConstraints {
        val fits = remember(full, style, constraints.maxWidth) {
            measurer.measure(full, style, maxLines = 1, softWrap = false).size.width <= constraints.maxWidth
        }
        Title(if (fits) full else stringResource(R.string.visit_prompt))
    }
}

@Composable
private fun Title(text: String) {
    Text(text, style = displayStyle(TITLE_SIZE), color = MaterialTheme.colorScheme.onSurface, maxLines = 1)
}

private const val TITLE_SIZE = 17

@Composable
private fun HeaderIcon(mode: VisitLedgeMode) {
    Box(modifier = Modifier.size(26.dp), contentAlignment = Alignment.Center) {
        val cover = (mode as? VisitLedgeMode.Saved)?.cover
        if (cover != null) {
            VisitPhoto(cover, Modifier.clip(RoundedCornerShape(8.dp)))
        } else {
            Icon(
                if (mode is VisitLedgeMode.Saved) Icons.Rounded.CheckCircle else Icons.Rounded.CalendarToday,
                contentDescription = null,
                tint = visitAccent(),
                modifier = Modifier.size(20.dp),
            )
        }
    }
}
