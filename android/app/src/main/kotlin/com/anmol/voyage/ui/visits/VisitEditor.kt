package com.anmol.voyage.ui.visits

import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.safeDrawingPadding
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
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.anmol.voyage.R
import com.anmol.voyage.state.VisitDraft
import com.anmol.voyage.ui.EdgeToEdgeDialogWindow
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
    isDark: Boolean,
    onEdit: ((VisitDraft) -> VisitDraft) -> Unit,
    onSave: () -> Unit,
    onDelete: () -> Unit,
    onDismiss: () -> Unit,
) {
    var confirmingDelete by rememberSaveable { mutableStateOf(false) }
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
    ) {
        EdgeToEdgeDialogWindow(darkIcons = !isDark)
        Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            BoxWithConstraints(modifier = Modifier.safeDrawingPadding().readableWidth()) {
                VisitForm(
                    draft = draft,
                    onEdit = onEdit,
                    maxHeight = maxHeight,
                    onClose = onDismiss,
                    onSave = onSave,
                    onDelete = if (draft.isNew) null else ({ confirmingDelete = true }),
                )
            }
        }
        if (confirmingDelete) ConfirmDelete(onDelete, onDismiss = { confirmingDelete = false })
    }
}

@Composable
private fun ConfirmDelete(onDelete: () -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.visit_delete_title)) },
        text = { Text(stringResource(R.string.visit_delete_message)) },
        confirmButton = {
            TextButton(onClick = onDelete) {
                Text(stringResource(R.string.visit_delete_confirm), color = VoyagePalette.challengeWrong)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.settings_cancel)) }
        },
    )
}
