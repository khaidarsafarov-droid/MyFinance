package com.truckerload.presentation.screens.expenses

import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import com.truckerload.R
import com.truckerload.presentation.components.TlButton
import com.truckerload.presentation.components.TlTextButton
import com.truckerload.presentation.theme.LocalTruckColors
import com.truckerload.utils.formatIsoDateForDisplay

/** Confirm before the soft delete (then a short Undo window). */
@Composable
fun MiscExpenseDeleteConfirmDialog(onDismiss: () -> Unit, onConfirm: () -> Unit) {
    val tc = LocalTruckColors.current
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = tc.CardBackground,
        title = { Text(stringResource(R.string.misc_expense_delete_title), color = tc.TextPrimary) },
        text = { Text(stringResource(R.string.expense_delete_message_undo), color = tc.TextSecondary) },
        confirmButton = {
            TlButton(
                onClick = onConfirm,
                colors = ButtonDefaults.buttonColors(containerColor = tc.Danger, contentColor = Color.White),
            ) {
                Text(stringResource(R.string.common_delete))
            }
        },
        dismissButton = {
            TlTextButton(onClick = onDismiss) { Text(stringResource(R.string.common_cancel)) }
        },
    )
}

internal fun isoToDisplayDate(iso: String, locale: java.util.Locale = java.util.Locale.getDefault()): String =
    formatIsoDateForDisplay(iso, locale)
