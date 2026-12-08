package com.truckerload.presentation.screens.add

import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.truckerload.R
import com.truckerload.presentation.components.TlTextButton
import com.truckerload.presentation.theme.LocalTruckColors

/** Asks before a paste or manual save replaces a load that already has this Trip ID. */
@Composable
internal fun AddLoadExistingTripDialog(onConfirm: () -> Unit, onDismiss: () -> Unit) {
    val tc = LocalTruckColors.current
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = tc.CardBackground,
        title = {
            Text(
                text = stringResource(R.string.add_load_existing_trip_title),
                color = tc.TextPrimary,
            )
        },
        text = {
            Text(
                text = stringResource(R.string.add_load_existing_trip_message),
                color = tc.TextSecondary,
            )
        },
        confirmButton = {
            TlTextButton(onClick = onConfirm) {
                Text(
                    text = stringResource(R.string.add_load_existing_trip_update),
                    color = tc.TextGold,
                )
            }
        },
        dismissButton = {
            TlTextButton(onClick = onDismiss) {
                Text(
                    text = stringResource(R.string.common_cancel),
                    color = tc.TextSecondary,
                )
            }
        },
    )
}
