@file:Suppress("ktlint")

package com.truckerload.presentation.screens.settings

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.provider.Settings
import android.widget.Toast
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.core.net.toUri
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.truckerload.R
import com.truckerload.domain.notifications.QuietHours
import com.truckerload.presentation.components.TlTextButton
import com.truckerload.presentation.theme.LocalTruckColors
import com.truckerload.presentation.utils.openAppNotificationSettings

@Composable
fun NotificationSettingsSection(notifyMissingWeek: Boolean, notifyMaintenance: Boolean, modifier: Modifier = Modifier) {
    val prefs: SettingsPreferencesViewModel = hiltViewModel()

    Column(modifier = modifier) {
        SettingsSwitchRow(
            icon = com.truckerload.presentation.icons.AppIcons.Notifications,
            title = stringResource(R.string.settings_notify_missing_week),
            subtitle = stringResource(R.string.settings_notify_missing_subtitle),
            checked = notifyMissingWeek,
            onCheckedChange = prefs::setNotifyMissingWeek,
        )
        SettingsSwitchRow(
            icon = com.truckerload.presentation.icons.AppIcons.Build,
            title = stringResource(R.string.settings_notify_maintenance),
            subtitle = stringResource(R.string.settings_notify_maint_subtitle),
            checked = notifyMaintenance,
            onCheckedChange = prefs::setNotifyMaintenance,
        )
        val context = LocalContext.current
        val failed = stringResource(R.string.settings_open_system_notifications_failed)
        TlTextButton(
            onClick = {
                if (!openAppNotificationSettings(context)) {
                    Toast.makeText(context, failed, Toast.LENGTH_LONG).show()
                }
            },
        ) {
            Text(
                text = stringResource(R.string.settings_open_system_notifications),
                color = LocalTruckColors.current.AccentPrimary,
            )
        }
    }
}

@Composable
internal fun QuietHoursEditor(quietHoursEnabled: Boolean, quietHoursStart: Int, quietHoursEnd: Int) {
    val prefs: SettingsPreferencesViewModel = hiltViewModel()
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var notificationsAllowed by remember { mutableStateOf(areNotificationsAllowed(context)) }
    DisposableEffect(lifecycleOwner, context) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                notificationsAllowed = areNotificationsAllowed(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp)) {
        if (!notificationsAllowed) {
            QuietHoursNotificationsOffWarning(context)
        }
        SettingsSwitchRow(
            icon = com.truckerload.presentation.icons.AppIcons.Schedule,
            title = stringResource(R.string.settings_quiet_hours_title),
            subtitle = stringResource(R.string.settings_quiet_hours_desc),
            checked = quietHoursEnabled,
            onCheckedChange = prefs::setQuietHoursEnabled,
        )
        if (quietHoursEnabled) {
            QuietTimeRow(
                label = stringResource(R.string.settings_quiet_hours_start),
                stored = quietHoursStart,
                onChange = prefs::setQuietHoursStart,
            )
            QuietTimeRow(
                label = stringResource(R.string.settings_quiet_hours_end),
                stored = quietHoursEnd,
                onChange = prefs::setQuietHoursEnd,
            )
        }
    }
}

@Composable
private fun QuietHoursNotificationsOffWarning(context: Context) {
    val openFailed = stringResource(R.string.settings_notifications_open_failed)
    Text(
        text = stringResource(R.string.settings_quiet_hours_notifications_off),
        color = LocalTruckColors.current.TextSecondary,
        style = MaterialTheme.typography.bodySmall,
        modifier = Modifier
            .fillMaxWidth()
            .clickable {
                val intent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
                        putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
                    }
                } else {
                    Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                        data = "package:${context.packageName}".toUri()
                    }
                }
                intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                runCatching { context.startActivity(intent) }.onFailure {
                    Toast.makeText(context, openFailed, Toast.LENGTH_SHORT).show()
                }
            }
            .padding(horizontal = 14.dp, vertical = 8.dp),
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun QuietTimeRow(label: String, stored: Int, onChange: (Int) -> Unit) {
    val tc = LocalTruckColors.current
    var showPicker by remember { mutableStateOf(false) }
    val minutes = QuietHours.toMinutes(stored)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { showPicker = true }
            .padding(horizontal = 14.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(label, color = tc.TextPrimary, style = MaterialTheme.typography.bodySmall)
        Text(
            text = QuietHours.label(stored),
            color = tc.AccentPrimary,
            style = MaterialTheme.typography.labelLarge.copy(fontFeatureSettings = "tnum"),
        )
    }
    if (showPicker) {
        val timeState = rememberTimePickerState(
            initialHour = minutes / 60,
            initialMinute = minutes % 60,
            is24Hour = true,
        )
        AlertDialog(
            onDismissRequest = { showPicker = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        onChange(timeState.hour * QuietHours.MINUTES_PER_HOUR + timeState.minute)
                        showPicker = false
                    },
                ) { Text(stringResource(R.string.common_ok)) }
            },
            dismissButton = {
                TextButton(onClick = { showPicker = false }) {
                    Text(stringResource(R.string.common_cancel))
                }
            },
            text = { TimePicker(state = timeState) },
        )
    }
}

private fun areNotificationsAllowed(context: android.content.Context): Boolean {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return true
    return ContextCompat.checkSelfPermission(
        context,
        Manifest.permission.POST_NOTIFICATIONS,
    ) == PackageManager.PERMISSION_GRANTED
}
