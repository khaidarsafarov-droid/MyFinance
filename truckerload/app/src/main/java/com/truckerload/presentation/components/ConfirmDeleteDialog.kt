package com.truckerload.presentation.components

import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.truckerload.R
import com.truckerload.presentation.theme.LocalTruckColors

/**
 * Shared "are you sure?" dialog for one-tap delete buttons (audit G5-01/04, G2-12).
 * Midnight & Gold card colours; Cancel and tapping outside never delete.
 * Callers keep the pending item in a ViewModel so the dialog survives rotation.
 */
@Composable
fun ConfirmDeleteDialog(
    title: String,
    message: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
    confirmLabel: String = stringResource(R.string.common_delete),
) {
    val tc = LocalTruckColors.current
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = tc.CardBackground,
        title = { Text(title, color = tc.TextPrimary) },
        text = { Text(message, color = tc.TextSecondary) },
        confirmButton = {
            TlTextButton(onClick = onConfirm) { Text(confirmLabel, color = tc.AccentExpense) }
        },
        dismissButton = {
            TlTextButton(onClick = onDismiss) { Text(stringResource(R.string.common_cancel)) }
        },
    )
}
