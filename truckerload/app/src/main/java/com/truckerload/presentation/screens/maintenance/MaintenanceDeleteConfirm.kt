package com.truckerload.presentation.screens.maintenance

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.truckerload.R
import com.truckerload.presentation.components.ConfirmDeleteDialog

/** "Delete / Cancel" for a maintenance reminder or service visit (audit G5-01/04). */
@Composable
internal fun MaintenanceDeleteConfirm(pending: MaintenancePendingDelete, onConfirm: () -> Unit, onDismiss: () -> Unit) {
    val (title, message) = when (pending) {
        is MaintenancePendingDelete.Task -> stringResource(R.string.maintenance_delete_task_title) to
            if (pending.title.isBlank()) {
                stringResource(R.string.maintenance_delete_task_message)
            } else {
                stringResource(R.string.maintenance_delete_task_message_named, pending.title)
            }

        is MaintenancePendingDelete.Visit -> stringResource(R.string.maintenance_delete_visit_title) to
            if (pending.hasReceipt) {
                stringResource(R.string.maintenance_delete_visit_message)
            } else {
                stringResource(R.string.maintenance_delete_visit_message_no_photo)
            }

        is MaintenancePendingDelete.Photo -> stringResource(R.string.maintenance_photo_delete_title) to
            stringResource(R.string.maintenance_photo_delete_message)
    }
    ConfirmDeleteDialog(title = title, message = message, onConfirm = onConfirm, onDismiss = onDismiss)
}
