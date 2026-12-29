package com.anmol.voyage.ui.visits

import androidx.compose.animation.AnimatedContent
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.anmol.voyage.R
import com.anmol.voyage.state.Visit
import com.anmol.voyage.ui.theme.VoyagePalette

/**
 * The row on top of the country's card: it asks when you were there, and then
 * says the visit is saved — iOS's `VisitPrompt`.
 *
 * @param saved the visit just saved, if there is one.
 */
@Composable
internal fun VisitPrompt(
    country: String,
    saved: Visit?,
    onAdd: () -> Unit,
    onEdit: (Visit) -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier.heightIn(min = 44.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        AnimatedContent(
            targetState = saved,
            transitionSpec = { fadeIn() togetherWith fadeOut() using null },
            contentAlignment = Alignment.CenterStart,
            contentKey = { it != null },
            modifier = Modifier.weight(1f),
            label = "visit prompt",
        ) { visit ->
            if (visit == null) {
                VisitQuestion(country)
            } else {
                Column(modifier = Modifier.semantics(mergeDescendants = true) { }) {
                    QuestionText(stringResource(R.string.visit_saved))
                    Text(
                        visit.period,
                        style = textStyle(14),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
        OrangePill(
            text = stringResource(if (saved == null) R.string.visit_prompt_action else R.string.visit_edit_action),
            label = stringResource(if (saved == null) R.string.visit_add else R.string.visit_edit),
            height = 36.dp,
            onClick = { if (saved == null) onAdd() else onEdit(saved) },
        )
    }
}

@Composable
internal fun OrangePill(text: String, label: String, height: Dp, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .height(height)
            .clip(CircleShape)
            .background(VoyagePalette.buttonColor)
            .clickable(role = Role.Button, onClick = onClick)
            .semantics { contentDescription = label }
            .padding(horizontal = 16.dp),
        contentAlignment = Alignment.Center,
    ) { Text(text, style = textStyle(15, FontWeight.SemiBold), color = Color.White, maxLines = 1) }
}

/** The question with the country in it, or without for a name too long for the line. */
@Composable
internal fun VisitQuestion(country: String) {
    val full = stringResource(R.string.visit_prompt_country, withArticle(country))
    val style = displayStyle(QUESTION_SIZE)
    val measurer = rememberTextMeasurer()
    BoxWithConstraints {
        val fits = remember(full, style, constraints.maxWidth) {
            measurer.measure(full, style, maxLines = 1, softWrap = false).size.width <= constraints.maxWidth
        }
        QuestionText(if (fits) full else stringResource(R.string.visit_prompt))
    }
}

@Composable
private fun QuestionText(text: String) {
    Text(text, style = displayStyle(QUESTION_SIZE), color = MaterialTheme.colorScheme.onSurface, maxLines = 1)
}

private const val QUESTION_SIZE = 19
