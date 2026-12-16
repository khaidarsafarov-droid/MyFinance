@file:Suppress("ktlint")

package com.truckerload.presentation.screens.settings

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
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
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.truckerload.R
import com.truckerload.data.backup.BackupSchema
import com.truckerload.presentation.icons.AppIcons
import com.truckerload.presentation.theme.BentoGlassSection
import com.truckerload.presentation.theme.LocalSemanticColors
import com.truckerload.presentation.theme.LocalTruckColors
import com.truckerload.utils.BackupService
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import com.truckerload.presentation.components.TlButton as Button
import com.truckerload.presentation.components.TlOutlinedButton as OutlinedButton

/** Inline result line inside the backup sheet (a snackbar would sit behind the sheet). */
private data class DataSheetNotice(val text: String, val error: Boolean)

/**
 * Settings → Backup sheet: create a full backup file and restore one.
 * CSV export is a separate Settings row that exports directly.
 */
@Composable
@Suppress("LongMethod")
fun SettingsDataSection() {
    val tc = LocalTruckColors.current
    val context = LocalContext.current
    val resources = LocalResources.current
    val scope = rememberCoroutineScope()
    var backupBusy by remember { mutableStateOf(false) }
    var notice by remember { mutableStateOf<DataSheetNotice?>(null) }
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
        // Restore failures get the danger colour, not the plain notice style (5#10).
        notice = DataSheetNotice(finished.message, error = finished.isError)
        restoreViewModel.dismiss()
    }

    BentoGlassSection(
        title = stringResource(R.string.settings_data_title),
        subtitle = stringResource(R.string.settings_backup_desc),
    ) {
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
        notice?.let { current ->
            Text(
                text = current.text,
                style = MaterialTheme.typography.bodyMedium,
                color = if (current.error) LocalSemanticColors.current.danger else tc.TextPrimary,
                modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
            )
        }
        Button(
            onClick = {
                if (backupBusy || restoreBusy) return@Button
                scope.launch {
                    backupBusy = true
                    notice = null
                    val result = withContext(Dispatchers.IO) {
                        BackupService.createManualBackup(context)
                    }
                    backupBusy = false
                    notice = if (result == null) {
                        DataSheetNotice(resources.getString(R.string.settings_backup_error), error = true)
                    } else {
                        BackupService.shareBackupFile(context, result.save.uri, result.mimeType)
                        val message = if (result.emptyJournal) {
                            resources.getString(R.string.settings_backup_saved_empty, result.save.displayPath)
                        } else {
                            resources.getString(
                                R.string.settings_backup_saved,
                                result.loadCount,
                                result.save.displayPath,
                            )
                        }
                        DataSheetNotice(message, error = false)
                    }
                }
            },
            enabled = !backupBusy && !restoreBusy,
            modifier = Modifier.fillMaxWidth().height(52.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center,
            ) {
                // Decorative: the button text already says what it does (no TalkBack double read).
                Icon(AppIcons.Backup, contentDescription = null)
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
}
