package com.truckerload.presentation.screens.camera

import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import com.truckerload.R
import com.truckerload.presentation.theme.LocalTruckColors

/** Cancel on a camera session with unsaved shots always asks first (free camera too). */
@Composable
internal fun DiscardUnsavedPhotosDialog(count: Int, onDiscard: () -> Unit, onKeepEditing: () -> Unit) {
    val tc = LocalTruckColors.current
    AlertDialog(
        modifier = Modifier.testTag("camera_discard_unsaved"),
        onDismissRequest = onKeepEditing,
        title = { Text(stringResource(R.string.camera_discard_unsaved_title, count)) },
        text = { Text(stringResource(R.string.camera_discard_unsaved_message)) },
        confirmButton = {
            TextButton(onClick = onDiscard) {
                Text(stringResource(R.string.camera_discard_action), color = tc.AccentExpense)
            }
        },
        dismissButton = {
            TextButton(onClick = onKeepEditing) {
                Text(stringResource(R.string.camera_keep_editing))
            }
        },
    )
}
