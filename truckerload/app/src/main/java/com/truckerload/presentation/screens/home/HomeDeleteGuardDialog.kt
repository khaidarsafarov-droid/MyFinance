package com.truckerload.presentation.screens.home

import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import com.truckerload.R
import com.truckerload.presentation.theme.LocalTruckColors
import com.truckerload.presentation.components.TlTextButton as TextButton

/** Asks before deleting a load that has attached documents or an open dispute. */
@Composable
internal fun HomeDeleteGuardDialog(guard: DeleteGuardRequest, onConfirm: () -> Unit, onDismiss: () -> Unit) {
    val tc = LocalTruckColors.current
    val body = when {
        guard.documentCount > 0 -> pluralStringResource(
            R.plurals.home_delete_guard_documents,
            guard.documentCount,
            guard.documentCount,
        )

        else -> stringResource(R.string.home_delete_guard_dispute)
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.home_delete_guard_title), color = tc.TextPrimary) },
        text = { Text(body, color = tc.TextSecondary) },
        confirmButton = {
            TextButton(onClick = onConfirm) { Text(stringResource(R.string.common_delete)) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.common_cancel)) }
        },
    )
}
