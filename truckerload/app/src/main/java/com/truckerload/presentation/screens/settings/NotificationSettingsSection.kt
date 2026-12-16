@file:Suppress("ktlint")

package com.truckerload.presentation.screens.settings

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.text.format.DateFormat
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.fillMaxSize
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
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLocale
import androidx.core.app.NotificationManagerCompat
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.truckerload.R
import com.truckerload.data.preferences.GoalPlanPrefs
import com.truckerload.domain.notifications.QuietHours
import com.truckerload.presentation.components.TlTextButton
import com.truckerload.presentation.notifications.rememberNotificationPermissionAsk
import com.truckerload.presentation.theme.LocalTruckColors
import com.truckerload.presentation.theme.midnightTimePickerColors
import com.truckerload.presentation.utils.openAppNotificationSettings
import com.truckerload.sync.LoadAlarmTimeFormat

@Composable
fun NotificationSettingsSection(notifyMissingWeek: Boolean, notifyMaintenance: Boolean, modifier: Modifier = Modifier) {
    val prefs: SettingsPreferencesViewModel = hiltViewModel()

    val openNotifications = rememberOpenNotificationSettings()
    val askNotifications = rememberNotificationPermissionAsk()
    val context = LocalContext.current
    val goalPrefs = remember { GoalPlanPrefs(context) }
    val goalNudges by goalPrefs.nudgesEnabled.collectAsStateWithLifecycle()
    Column(modifier = modifier.fillMaxWidth()) {
        SettingsSwitchRow(
            icon = com.truckerload.presentation.icons.AppIcons.Notifications,
            title = stringResource(R.string.settings_notify_missing_week),
            subtitle = stringResource(R.string.settings_notify_missing_subtitle),
            checked = notifyMissingWeek,
            onCheckedChange = { on ->
                prefs.setNotifyMissingWeek(on)
                if (on) askNotifications()
            },
        )
        // Goal pushes live with the other reminders, not only in the goal form (7#12).
        SettingsSwitchRow(
            icon = com.truckerload.presentation.icons.AppIcons.Flag,
            title = stringResource(R.string.goal_nudge_toggle),
            subtitle = stringResource(R.string.goal_nudge_toggle_hint),
            checked = goalNudges,
            onCheckedChange = { on ->
                goalPrefs.setNudgesEnabled(on)
                if (on) askNotifications()
            },
        )
        SettingsSwitchRow(
            icon = com.truckerload.presentation.icons.AppIcons.Build,
            title = stringResource(R.string.settings_notify_maintenance),
            subtitle = stringResource(R.string.settings_notify_maint_subtitle),
            checked = notifyMaintenance,
            onCheckedChange = prefs::setNotifyMaintenance,
        )
        TlTextButton(onClick = openNotifications) {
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

    val openNotifications = rememberOpenNotificationSettings()
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(LocalTruckColors.current.Background)
            .padding(horizontal = 8.dp),
    ) {
        if (!notificationsAllowed) {
            QuietHoursNotificationsOffWarning(onOpen = openNotifications)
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
private fun QuietHoursNotificationsOffWarning(onOpen: () -> Unit) {
    Text(
        text = stringResource(R.string.settings_quiet_hours_notifications_off),
        color = LocalTruckColors.current.TextSecondary,
        style = MaterialTheme.typography.bodySmall,
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onOpen)
            .padding(horizontal = 14.dp, vertical = 8.dp),
    )
}

@Composable
private fun rememberOpenNotificationSettings(): () -> Unit {
    val context = LocalContext.current
    val failed = stringResource(R.string.settings_open_system_notifications_failed)
    val launcher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted ->
        val enabled = NotificationManagerCompat.from(context).areNotificationsEnabled()
        if (!granted || !enabled) {
            if (!openAppNotificationSettings(context)) {
                Toast.makeText(context, failed, Toast.LENGTH_LONG).show()
            }
        }
    }
    return {
        if (
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            needsPostNotificationsRequest(context)
        ) {
            launcher.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else if (!openAppNotificationSettings(context)) {
            Toast.makeText(context, failed, Toast.LENGTH_LONG).show()
        }
    }
}

private fun needsPostNotificationsRequest(context: Context): Boolean {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return false
    val granted = ContextCompat.checkSelfPermission(
        context,
        Manifest.permission.POST_NOTIFICATIONS,
    )
    return granted != PackageManager.PERMISSION_GRANTED
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun QuietTimeRow(label: String, stored: Int, onChange: (Int) -> Unit) {
    val tc = LocalTruckColors.current
    val context = LocalContext.current
    val is24Hour = DateFormat.is24HourFormat(context)
    val locale = LocalLocale.current.platformLocale
    var showPicker by remember { mutableStateOf(false) }
    val minutes = QuietHours.toMinutes(stored)
    val clock = LoadAlarmTimeFormat.formatMinutes(minutes, is24Hour, locale)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { showPicker = true }
            .padding(horizontal = 14.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(label, color = tc.TextPrimary, style = MaterialTheme.typography.bodySmall)
        Text(
            text = clock,
            color = tc.AccentPrimary,
            style = MaterialTheme.typography.labelLarge.copy(fontFeatureSettings = "tnum"),
        )
    }
    if (showPicker) {
        val timeState = rememberTimePickerState(
            initialHour = minutes / 60,
            initialMinute = minutes % 60,
            is24Hour = is24Hour,
        )
        AlertDialog(
            onDismissRequest = { showPicker = false },
            containerColor = tc.CardBackground,
            titleContentColor = tc.TextPrimary,
            textContentColor = tc.TextPrimary,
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
            text = { TimePicker(state = timeState, colors = midnightTimePickerColors()) },
        )
    }
}

private fun areNotificationsAllowed(context: Context): Boolean {
    val enabled = NotificationManagerCompat.from(context).areNotificationsEnabled()
    if (!enabled || Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return enabled
    return ContextCompat.checkSelfPermission(
        context,
        Manifest.permission.POST_NOTIFICATIONS,
    ) == PackageManager.PERMISSION_GRANTED
}
