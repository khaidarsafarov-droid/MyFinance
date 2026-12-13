package com.truckerload.presentation.screens.settings

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLocale
import androidx.compose.ui.res.stringResource
import com.truckerload.R
import com.truckerload.presentation.icons.AppIcons
import com.truckerload.utils.AutoBackupPreference
import com.truckerload.utils.AutoBackupStatus
import com.truckerload.utils.BackupService
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private data class AutoBackupLookup(val done: Boolean, val newestMillis: Long?)

/** Settings → Data: auto-backup switch with the time of the newest on-device copy. */
@Composable
internal fun AutoBackupSettingsRow(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val locale = LocalLocale.current.platformLocale
    var enabled by remember { mutableStateOf(AutoBackupPreference.isEnabled(context)) }
    val lookup by produceState(AutoBackupLookup(done = false, newestMillis = null), enabled) {
        val newest = withContext(Dispatchers.IO) {
            runCatching { AutoBackupPreference.newestCopyMillis(context) }.getOrNull()
        }
        value = AutoBackupLookup(done = true, newestMillis = newest)
    }
    val subtitle = when (val status = AutoBackupStatus.resolve(enabled, lookup.done, lookup.newestMillis)) {
        AutoBackupStatus.On -> stringResource(R.string.settings_auto_backup_on)

        AutoBackupStatus.Off -> stringResource(R.string.settings_auto_backup_off)

        AutoBackupStatus.NoCopyYet -> stringResource(R.string.settings_auto_backup_none)

        is AutoBackupStatus.LastCopy -> stringResource(
            R.string.settings_auto_backup_last,
            AutoBackupStatus.formatTime(status.millis, locale),
        )
    }
    SettingsSwitchRow(
        icon = AppIcons.History,
        title = stringResource(R.string.settings_auto_backup_title),
        subtitle = subtitle,
        checked = enabled,
        onCheckedChange = { value ->
            AutoBackupPreference.setEnabled(context, value)
            enabled = value
            if (value) BackupService.scheduleCreateAutoBackup(context)
        },
        modifier = modifier,
    )
}
