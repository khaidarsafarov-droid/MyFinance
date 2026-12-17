package com.truckerload.presentation.screens.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.truckerload.R
import com.truckerload.data.backup.BackupRestorePreview
import com.truckerload.presentation.theme.LocalSemanticColors
import java.text.DateFormat
import java.util.Date
import com.truckerload.presentation.components.TlButton as Button
import com.truckerload.presentation.components.TlOutlinedButton as OutlinedButton

@Composable
fun RestorePreviewDialog(preview: BackupRestorePreview, onConfirm: () -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.backup_restore_confirm_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    stringResource(
                        R.string.backup_restore_preview_body,
                        preview.loads,
                        preview.paychecks,
                        preview.diesel,
                    ),
                )
                RestorePreviewFacts(preview)
            }
        },
        confirmButton = {
            Button(onClick = onConfirm) {
                Text(stringResource(R.string.backup_restore_confirm_action))
            }
        },
        dismissButton = {
            OutlinedButton(onClick = onDismiss) {
                Text(stringResource(android.R.string.cancel))
            }
        },
    )
}

@Composable
fun RestoreUnboundDialog(onConfirm: () -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.backup_restore_confirm_title)) },
        text = { Text(stringResource(R.string.backup_restore_unbound_account)) },
        confirmButton = {
            Button(onClick = onConfirm) {
                Text(stringResource(R.string.backup_restore_unbound_confirm))
            }
        },
        dismissButton = {
            OutlinedButton(onClick = onDismiss) {
                Text(stringResource(android.R.string.cancel))
            }
        },
    )
}

/** Backup date, whether photos ride along, and a red warning when this phone has newer edits (5#7). */
@Composable
private fun RestorePreviewFacts(preview: BackupRestorePreview) {
    if (preview.exportedAtMillis > 0) {
        val stamp = remember(preview.exportedAtMillis) {
            DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(Date(preview.exportedAtMillis))
        }
        Text(stringResource(R.string.backup_restore_preview_date, stamp), style = MaterialTheme.typography.bodySmall)
    }
    if (preview.archive) {
        Text(stringResource(R.string.backup_restore_preview_media), style = MaterialTheme.typography.bodySmall)
    }
    if (preview.localNewer) {
        Text(
            text = stringResource(R.string.backup_restore_local_newer),
            color = LocalSemanticColors.current.danger,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.SemiBold,
        )
    }
}
