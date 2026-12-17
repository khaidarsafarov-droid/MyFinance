package com.truckerload.presentation.components

import android.text.format.DateFormat
import android.util.Log
import android.widget.Toast
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import com.truckerload.R
import com.truckerload.data.backup.BackupRestoreErrors
import com.truckerload.data.preferences.SettingsDataStore
import com.truckerload.data.repository.LoadRepository
import com.truckerload.utils.BackupService
import com.truckerload.widget.WidgetDataUpdater
import com.truckerload.widget.WidgetUpdateWorker
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import com.truckerload.presentation.components.TlTextButton as TextButton

private const val TAG = "BackupRestore"

@Composable
fun AutoRestoreDialog(loadRepository: LoadRepository) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val settingsDataStore = remember { SettingsDataStore(context) }
    var ui by remember { mutableStateOf<AutoRestoreUi>(AutoRestoreUi.Hidden) }
    var backupTime by remember { mutableStateOf<Long?>(null) }
    // Back / outside tap hides the offer for this launch only (survives rotation, not a restart).
    var hiddenThisLaunch by rememberSaveable { mutableStateOf(false) }

    fun apply(step: AutoRestoreFlow.Step) {
        ui = step.ui
        if (step.ui == AutoRestoreUi.Hidden && !step.markFirstRunDone) hiddenThisLaunch = true
        if (step.markFirstRunDone) scope.launch { settingsDataStore.markFirstRunComplete() }
    }

    LaunchedEffect(loadRepository) {
        if (hiddenThisLaunch || !settingsDataStore.isFirstRunOnce()) return@LaunchedEffect
        val hasLoads = loadRepository.getAllLoadsOnce().isNotEmpty()
        // Only offer a backup that actually decodes; a torn newest file must not hide older good ones.
        val intact = withContext(Dispatchers.IO) { BackupService.getLatestRestorableAutoBackup(context) }
        if (AutoRestoreFlow.shouldOffer(firstRun = true, hasLoads = hasLoads, intact = intact != null)) {
            backupTime = intact?.lastModified()
            ui = AutoRestoreUi.Offer()
            Log.d(TAG, "First run: intact auto-backup found, showing restore dialog")
        }
    }

    fun restore() {
        apply(AutoRestoreFlow.onRestoreStarted())
        scope.launch {
            val result = BackupService.restoreLatestAutoBackup(context)
            result.onSuccess { loadCount ->
                WidgetDataUpdater.updateWidgetData(context)
                WidgetUpdateWorker.refreshNow(context)
                val message = context.getString(R.string.auto_restore_success, loadCount)
                Toast.makeText(context, message, Toast.LENGTH_LONG).show()
            }
            val error = result.exceptionOrNull()?.let { e ->
                Log.e(TAG, "Restore failed: ${e.message}", e)
                context.getString(R.string.auto_restore_failed, BackupRestoreErrors.userMessage(context, e))
            }
            apply(AutoRestoreFlow.onRestoreFinished(error))
        }
    }

    val current = ui
    if (current == AutoRestoreUi.Hidden) return
    val restoring = current == AutoRestoreUi.Restoring

    AlertDialog(
        onDismissRequest = { if (!restoring) apply(AutoRestoreFlow.onDismissed()) },
        properties = DialogProperties(dismissOnBackPress = !restoring, dismissOnClickOutside = false),
        title = { Text(stringResource(R.string.auto_restore_title)) },
        text = { AutoRestoreBody(current, backupTime) },
        confirmButton = {
            TextButton(onClick = { restore() }, enabled = !restoring) {
                Text(stringResource(R.string.auto_restore_confirm))
            }
        },
        dismissButton = {
            TextButton(onClick = { apply(AutoRestoreFlow.onSkip()) }, enabled = !restoring) {
                Text(stringResource(R.string.auto_restore_dismiss))
            }
        },
    )
}

@Composable
private fun AutoRestoreBody(ui: AutoRestoreUi, backupTime: Long?) {
    val context = LocalContext.current
    Column {
        if (ui == AutoRestoreUi.Restoring) {
            Text(stringResource(R.string.auto_restore_in_progress))
            return@Column
        }
        Text(stringResource(R.string.auto_restore_message))
        backupTime?.let { time ->
            Spacer(Modifier.height(8.dp))
            val formatted = DateFormat.getMediumDateFormat(context).format(time) + " " +
                DateFormat.getTimeFormat(context).format(time)
            Text(
                stringResource(R.string.auto_restore_backup_date, formatted),
                style = MaterialTheme.typography.bodySmall,
            )
        }
        (ui as? AutoRestoreUi.Offer)?.error?.let { error ->
            Spacer(Modifier.height(8.dp))
            Text(error, color = MaterialTheme.colorScheme.error)
        }
    }
}
