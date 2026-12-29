package com.anmol.voyage.ui.visits

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.anmol.voyage.R
import com.anmol.voyage.state.VisitDraft
import com.anmol.voyage.ui.EdgeToEdgeDialogWindow
import com.anmol.voyage.ui.ScreenCloseButton
import com.anmol.voyage.ui.theme.VoyagePalette
import com.anmol.voyage.ui.theme.readableWidth
import kotlinx.serialization.json.Json

/** Keeps a half-written visit through rotation and the photo picker. */
internal val VisitDraftSaver = Saver<VisitDraft?, String>(
    save = { draft -> draft?.let { Json.encodeToString(VisitDraft.serializer(), it) } },
    restore = { Json.decodeFromString(VisitDraft.serializer(), it) },
)

/** The page that adds or edits a visit from Explore — iOS's `VisitEditorView`. */
@Composable
internal fun VisitEditor(
    draft: VisitDraft,
    flag: String,
    isDark: Boolean,
    onEdit: ((VisitDraft) -> VisitDraft) -> Unit,
    onSave: () -> Unit,
    onDelete: () -> Unit,
    onDismiss: () -> Unit,
) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
    ) {
        EdgeToEdgeDialogWindow(darkIcons = !isDark)
        Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            Column(modifier = Modifier.safeDrawingPadding()) {
                ScreenCloseButton(onClick = onDismiss, modifier = Modifier.padding(start = 12.dp, top = 8.dp))
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        .padding(vertical = 12.dp)
                        .readableWidth(),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Text(
                        text = "$flag ${draft.country}",
                        style = MaterialTheme.typography.headlineSmall,
                        modifier = Modifier.padding(horizontal = FORM_INSET).semantics { heading() },
                    )
                    VisitForm(draft, onEdit, onSave)
                    if (!draft.isNew) DeleteButton(onDelete)
                }
            }
        }
    }
}

@Composable
private fun DeleteButton(onDelete: () -> Unit) {
    var confirming by rememberSaveable { mutableStateOf(false) }
    TextButton(onClick = { confirming = true }, modifier = Modifier.fillMaxWidth()) {
        Text(stringResource(R.string.visit_delete), color = VoyagePalette.challengeWrong)
    }
    if (!confirming) return
    AlertDialog(
        onDismissRequest = { confirming = false },
        title = { Text(stringResource(R.string.visit_delete_title)) },
        text = { Text(stringResource(R.string.visit_delete_message)) },
        confirmButton = {
            TextButton(onClick = onDelete) {
                Text(stringResource(R.string.visit_delete_confirm), color = VoyagePalette.challengeWrong)
            }
        },
        dismissButton = {
            TextButton(onClick = { confirming = false }) { Text(stringResource(R.string.settings_cancel)) }
        },
    )
}
