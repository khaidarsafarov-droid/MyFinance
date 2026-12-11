package com.truckerload.presentation.screens.scanner

import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.truckerload.R
import com.truckerload.presentation.components.TlButton
import com.truckerload.presentation.components.TlTextButton
import com.truckerload.presentation.theme.LocalTruckColors

@Composable
internal fun ScanLeaveDialog(onSave: () -> Unit, onExitWithoutSaving: () -> Unit, onDismiss: () -> Unit) {
    val tc = LocalTruckColors.current
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = tc.CardBackground,
        titleContentColor = tc.TextPrimary,
        textContentColor = tc.TextSecondary,
        title = { Text(stringResource(R.string.scan_back_save_title), color = tc.TextPrimary) },
        text = { Text(stringResource(R.string.scan_back_save_body), color = tc.TextSecondary) },
        confirmButton = {
            TlButton(onClick = onSave) {
                Text(stringResource(R.string.scan_back_save_action))
            }
        },
        dismissButton = {
            TlTextButton(onClick = onExitWithoutSaving) {
                Text(stringResource(R.string.scan_back_exit))
            }
        },
    )
}
