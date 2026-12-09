@file:Suppress("ktlint")

package com.truckerload.presentation.screens.settings

import com.truckerload.presentation.icons.AppIcons

import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.truckerload.R
import com.truckerload.data.backup.BackupSchema
import com.truckerload.presentation.components.TlButton as Button
import com.truckerload.presentation.components.TlOutlinedButton as OutlinedButton
import com.truckerload.domain.premium.PremiumFeature
import com.truckerload.presentation.premium.PremiumLockedCard
import com.truckerload.presentation.premium.PremiumPaywallOverlay
import com.truckerload.presentation.premium.rememberPremiumAccess
import com.truckerload.presentation.theme.BentoGlassSection
import com.truckerload.presentation.theme.LocalTruckColors
import com.truckerload.utils.BackupService
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

@Composable
@Suppress("LongMethod")
fun SettingsDataSection(settingsViewModel: SettingsViewModel) {
    val tc = LocalTruckColors.current
    val context = LocalContext.current
    val resources = LocalResources.current
    val exportState by settingsViewModel.exportState.collectAsStateWithLifecycle()
    val premium by rememberPremiumAccess().status.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    var exportedFile by remember { mutableStateOf<File?>(null) }
    var showExportActions by remember { mutableStateOf(false) }
    var backupBusy by remember { mutableStateOf(false) }
    var showExportPaywall by remember { mutableStateOf(false) }
    val restoreViewModel: BackupRestoreViewModel = hiltViewModel()
    val restorePrompt by restoreViewModel.prompt.collectAsStateWithLifecycle()
    val restoreBusy = restorePrompt is BackupRestoreViewModel.Prompt.Reading ||
        restorePrompt is BackupRestoreViewModel.Prompt.Running

    val restoreLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri != null) restoreViewModel.preview(uri)
    }

    LaunchedEffect(restorePrompt) {
        val finished = restorePrompt as? BackupRestoreViewModel.Prompt.Finished ?: return@LaunchedEffect
        Toast.makeText(context, finished.message, Toast.LENGTH_LONG).show()
        restoreViewModel.dismiss()
    }

    LaunchedEffect(exportState) {
        when (val state = exportState) {
            is SettingsViewModel.ExportState.Success -> {
                exportedFile = state.file
                showExportActions = true
                Toast.makeText(
                    context,
                    resources.getString(R.string.export_loads_success, state.file.name),
                    Toast.LENGTH_LONG,
                ).show()
                settingsViewModel.resetExportState()
            }

            is SettingsViewModel.ExportState.Error -> {
                val message = when (state.message) {
                    SettingsViewModel.ERROR_NO_LOADS -> resources.getString(R.string.no_loads_to_export)
                    else -> resources.getString(R.string.export_loads_error, state.message)
                }
                Toast.makeText(context, message, Toast.LENGTH_LONG).show()
                settingsViewModel.resetExportState()
            }

            else -> Unit
        }
    }

    BentoGlassSection(
        title = stringResource(R.string.settings_data_title),
        subtitle = stringResource(R.string.settings_backup_desc),
    ) {
        if (exportState is SettingsViewModel.ExportState.Loading) {
            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            Text(
                text = stringResource(R.string.exporting_loads),
                style = MaterialTheme.typography.bodySmall,
                color = tc.TextSecondary,
            )
        }
        if (backupBusy || restoreBusy) {
            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            Text(
                text = stringResource(
                    if (restoreBusy) {
                        R.string.settings_backup_restoring
                    } else {
                        R.string.settings_backup_working
                    },
                ),
                style = MaterialTheme.typography.bodySmall,
                color = tc.TextSecondary,
            )
        }
        if (!premium.allows(PremiumFeature.EXPORT)) {
            PremiumLockedCard(PremiumFeature.EXPORT)
        }
        val exportAllowed = premium.allows(PremiumFeature.EXPORT)
        Button(
            onClick = {
                if (exportAllowed) {
                    settingsViewModel.exportCsv()
                } else {
                    showExportPaywall = true
                }
            },
            enabled = exportState !is SettingsViewModel.ExportState.Loading &&
                !backupBusy && !restoreBusy,
            modifier = Modifier
                .fillMaxWidth()
                .height(52.dp)
                .semantics {
                    contentDescription = resources.getString(
                        if (exportAllowed) {
                            R.string.settings_cd_export_csv
                        } else {
                            R.string.settings_cd_export_csv_locked
                        },
                    )
                },
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center,
            ) {
                Icon(
                    imageVector = if (exportAllowed) AppIcons.TableChart else AppIcons.Lock,
                    contentDescription = null,
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(stringResource(R.string.export_csv))
            }
        }
        if (showExportPaywall) {
            PremiumPaywallOverlay(feature = PremiumFeature.EXPORT, onDismiss = { showExportPaywall = false })
        }
        Button(
            onClick = {
                if (backupBusy || restoreBusy) return@Button
                scope.launch {
                    backupBusy = true
                    val result = withContext(Dispatchers.IO) {
                        BackupService.createManualBackup(context)
                    }
                    backupBusy = false
                    result?.let {
                        val message = if (it.emptyJournal) {
                            resources.getString(
                                R.string.settings_backup_saved_empty,
                                it.save.displayPath,
                            )
                        } else {
                            resources.getString(
                                R.string.settings_backup_saved,
                                it.loadCount,
                                it.save.displayPath,
                            )
                        }
                        Toast.makeText(context, message, Toast.LENGTH_LONG).show()
                        BackupService.shareBackupFile(context, it.save.uri, it.mimeType)
                    } ?: Toast.makeText(
                        context,
                        resources.getString(R.string.settings_backup_error),
                        Toast.LENGTH_LONG,
                    ).show()
                }
            },
            enabled = !backupBusy && !restoreBusy &&
                exportState !is SettingsViewModel.ExportState.Loading,
            modifier = Modifier.fillMaxWidth().height(52.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center,
            ) {
                Icon(AppIcons.Backup, contentDescription = stringResource(R.string.settings_backup_create))
                Spacer(modifier = Modifier.width(8.dp))
                Text(stringResource(R.string.settings_backup_create))
            }
        }
        OutlinedButton(
            onClick = { restoreLauncher.launch(BackupSchema.RESTORE_OPEN_MIME_TYPES) },
            enabled = !backupBusy && !restoreBusy,
            modifier = Modifier.fillMaxWidth().height(48.dp),
        ) {
            Text(stringResource(R.string.settings_backup_restore))
        }
        Text(
            text = stringResource(R.string.settings_backup_restore_hint),
            style = MaterialTheme.typography.labelSmall,
            color = tc.TextSecondary,
        )
    }

    val ready = restorePrompt as? BackupRestoreViewModel.Prompt.Ready
    if (ready != null) {
        RestorePreviewDialog(
            preview = ready.preview,
            onConfirm = { restoreViewModel.confirm() },
            onDismiss = { restoreViewModel.dismiss() },
        )
    }
    if (restorePrompt is BackupRestoreViewModel.Prompt.Unbound) {
        RestoreUnboundDialog(
            onConfirm = { restoreViewModel.confirm(allowUnbound = true) },
            onDismiss = { restoreViewModel.dismiss() },
        )
    }

    val exportTarget = exportedFile
    if (showExportActions && exportTarget != null) {
        AlertDialog(
            onDismissRequest = {
                showExportActions = false
                exportedFile = null
            },
            title = { Text(stringResource(R.string.export_actions_title), color = tc.TextPrimary) },
            text = {
                Text(
                    stringResource(R.string.export_loads_success, exportTarget.name),
                    color = tc.TextSecondary,
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        settingsViewModel.openExportsFolder(exportTarget, context)
                        showExportActions = false
                        exportedFile = null
                    },
                ) {
                    Text(stringResource(R.string.open_folder))
                }
            },
            dismissButton = {
                OutlinedButton(
                    onClick = {
                        showExportActions = false
                        exportedFile = null
                    },
                ) {
                    Text(stringResource(R.string.common_ok))
                }
            },
        )
    }
}
