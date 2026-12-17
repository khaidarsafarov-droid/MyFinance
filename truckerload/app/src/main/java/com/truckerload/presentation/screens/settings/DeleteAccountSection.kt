package com.truckerload.presentation.screens.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.truckerload.R
import com.truckerload.presentation.components.TlButton as Button
import com.truckerload.presentation.components.TlOutlinedButton as OutlinedButton
import com.truckerload.presentation.icons.AppIcons
import com.truckerload.presentation.theme.LocalSemanticColors
import com.truckerload.presentation.theme.LocalTruckColors
import com.truckerload.utils.BackupService

private enum class DeleteStep {
    None,
    Backup,
    Confirm,
}

@Composable
@Suppress("LongMethod")
fun DeleteAccountSection() {
    val viewModel: DeleteAccountViewModel = hiltViewModel()
    val busy by viewModel.busy.collectAsStateWithLifecycle()
    val outcome by viewModel.outcome.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val resources = LocalResources.current
    val showMessage = LocalSettingsMessage.current
    // Own key: the Data sheet and the delete step must not both react to one backup.
    val backupViewModel: ManualBackupViewModel = hiltViewModel(key = "delete_step_backup")
    val backupBusy by backupViewModel.busy.collectAsStateWithLifecycle()
    val backupOutcome by backupViewModel.outcome.collectAsStateWithLifecycle()
    var step by remember { mutableStateOf(DeleteStep.None) }
    var backupFailed by remember { mutableStateOf(false) }

    LaunchedEffect(backupOutcome) {
        when (val current = backupOutcome) {
            null -> return@LaunchedEffect

            ManualBackupViewModel.Outcome.Failed -> backupFailed = true

            is ManualBackupViewModel.Outcome.Saved ->
                BackupService.shareBackupFile(context, current.result.save.uri, current.result.mimeType)
        }
        backupViewModel.consume()
    }

    LaunchedEffect(outcome) {
        val current = outcome ?: return@LaunchedEffect
        if (current == DeleteAccountOutcome.Succeeded) step = DeleteStep.None
        showMessage(
            resources.getString(
                if (current == DeleteAccountOutcome.Succeeded) {
                    R.string.settings_delete_account_success
                } else {
                    R.string.settings_delete_account_error
                },
            ),
        )
        viewModel.consumeOutcome()
    }

    SettingsCard {
        SettingsNavRow(
            icon = AppIcons.DeleteForever,
            title = stringResource(R.string.settings_delete_account_title),
            subtitle = stringResource(R.string.settings_delete_subtitle),
            onClick = { if (!busy) step = DeleteStep.Backup },
            danger = true,
        )
    }
    if (step == DeleteStep.Backup) {
        DeleteBackupStepDialog(
            busy = busy || backupBusy,
            backupFailed = backupFailed,
            onBackupNow = {
                backupFailed = false
                backupViewModel.create()
            },
            onContinue = { step = DeleteStep.Confirm },
            onDismiss = {
                if (!busy && !backupBusy) {
                    step = DeleteStep.None
                    backupFailed = false
                }
            },
        )
    }
    if (step == DeleteStep.Confirm) {
        DeleteConfirmDialog(
            busy = busy,
            onDelete = viewModel::deleteAccount,
            onDismiss = { if (!busy) step = DeleteStep.None },
        )
    }
}

@Composable
private fun DeleteBackupStepDialog(
    busy: Boolean,
    backupFailed: Boolean,
    onBackupNow: () -> Unit,
    onContinue: () -> Unit,
    onDismiss: () -> Unit,
) {
    val tc = LocalTruckColors.current
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(stringResource(R.string.settings_delete_backup_step_title), color = tc.TextPrimary)
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(stringResource(R.string.settings_delete_backup_step_message), color = tc.TextSecondary)
                // The safe step is the bright gold one; moving on to delete is secondary (4#6).
                Button(enabled = !busy, onClick = onBackupNow, modifier = Modifier.fillMaxWidth()) {
                    if (busy) {
                        CircularProgressIndicator(modifier = Modifier.size(size = 18.dp), strokeWidth = 2.dp)
                        Spacer(Modifier.width(width = 8.dp))
                    }
                    Text(stringResource(R.string.settings_delete_backup_now))
                }
                if (backupFailed) {
                    Text(
                        text = stringResource(R.string.settings_backup_error),
                        color = LocalSemanticColors.current.danger,
                    )
                }
            }
        },
        confirmButton = {
            OutlinedButton(enabled = !busy, onClick = onContinue) {
                Text(stringResource(R.string.settings_delete_backup_step_continue))
            }
        },
        dismissButton = {
            OutlinedButton(enabled = !busy, onClick = onDismiss) {
                Text(stringResource(R.string.common_cancel))
            }
        },
    )
}

@Composable
private fun DeleteConfirmDialog(busy: Boolean, onDelete: () -> Unit, onDismiss: () -> Unit) {
    val tc = LocalTruckColors.current
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(stringResource(R.string.settings_delete_account_confirm_title), color = tc.TextPrimary)
        },
        text = {
            Text(stringResource(R.string.settings_delete_account_confirm_message), color = tc.TextSecondary)
        },
        confirmButton = {
            Button(
                enabled = !busy,
                colors = ButtonDefaults.buttonColors(
                    containerColor = LocalSemanticColors.current.danger,
                    contentColor = Color.White,
                ),
                onClick = onDelete,
            ) {
                if (busy) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(size = 18.dp),
                        strokeWidth = 2.dp,
                        color = Color.White,
                    )
                    Spacer(Modifier.width(width = 8.dp))
                }
                Text(stringResource(R.string.settings_delete_account_button))
            }
        },
        dismissButton = {
            OutlinedButton(enabled = !busy, onClick = onDismiss) {
                Text(stringResource(R.string.common_cancel))
            }
        },
    )
}
