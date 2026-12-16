package com.truckerload.presentation.screens.add

import android.content.Context
import android.text.format.DateFormat
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDefaults
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DatePickerState
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.TimePickerState
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLocale
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.truckerload.R
import com.truckerload.presentation.components.TlButton
import com.truckerload.presentation.components.TlOutlinedButton
import com.truckerload.presentation.components.dialogBodyMaxHeightDp
import com.truckerload.presentation.theme.LocalTruckColors
import com.truckerload.presentation.theme.midnightTimePickerColors
import com.truckerload.sync.ExactAlarmAccess
import com.truckerload.sync.LoadAlarmPlanner
import com.truckerload.sync.LoadAlarmTimeFormat
import java.time.ZoneId
import java.util.Calendar
import java.util.TimeZone

@Composable
fun AddLoadAlarmOfferDialog(
    tripId: String,
    pickupMillis: Long,
    availablePresets: List<LoadAlarmPlanner.Preset>,
    onPreset: (LoadAlarmPlanner.Preset) -> Unit,
    onCustom: () -> Unit,
    onDismiss: () -> Unit,
) {
    val tc = LocalTruckColors.current
    val context = LocalContext.current
    val is24Hour = DateFormat.is24HourFormat(context)
    val zone = remember { ZoneId.systemDefault() }
    val locale = LocalLocale.current.platformLocale
    val pickupLabel = remember(pickupMillis, is24Hour, locale) {
        LoadAlarmTimeFormat.format(pickupMillis, zone, locale, is24Hour)
    }
    val message = if (tripId.isNotBlank()) {
        stringResource(R.string.load_alarm_offer_message, tripId, pickupLabel)
    } else {
        stringResource(R.string.load_alarm_offer_message_no_trip, pickupLabel)
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = tc.CardBackground,
        titleContentColor = tc.TextPrimary,
        textContentColor = tc.TextPrimary,
        title = { Text(stringResource(R.string.load_alarm_offer_title)) },
        text = {
            Column(
                modifier = Modifier.dialogScroll(),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(message)
                availablePresets.forEach { preset ->
                    PresetButton(preset, pickupMillis, is24Hour, zone, onPreset)
                }
                TextButton(onClick = onCustom, modifier = Modifier.fillMaxWidth()) {
                    Text(stringResource(R.string.load_alarm_option_custom))
                }
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.load_alarm_skip))
            }
        },
    )
}

@Composable
private fun PresetButton(
    preset: LoadAlarmPlanner.Preset,
    pickupMillis: Long,
    is24Hour: Boolean,
    zone: ZoneId,
    onPreset: (LoadAlarmPlanner.Preset) -> Unit,
) {
    val name = when (preset) {
        LoadAlarmPlanner.Preset.TWO_HOURS -> stringResource(R.string.load_alarm_option_2h)
        LoadAlarmPlanner.Preset.ONE_HOUR -> stringResource(R.string.load_alarm_option_1h)
    }
    val alarmAt = LoadAlarmPlanner.triggerAt(pickupMillis, preset.hoursBefore)
    val locale = LocalLocale.current.platformLocale
    val alarmLabel = remember(alarmAt, is24Hour, locale) {
        LoadAlarmTimeFormat.format(alarmAt, zone, locale, is24Hour)
    }
    // Full-width 48 dp buttons are easy to hit in a moving cab; 2 h is the suggested one (7#17).
    val label = stringResource(R.string.load_alarm_option_with_time, name, alarmLabel)
    val buttonModifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
    if (preset == LoadAlarmPlanner.Preset.TWO_HOURS) {
        TlButton(onClick = { onPreset(preset) }, modifier = buttonModifier) { Text(label) }
    } else {
        TlOutlinedButton(onClick = { onPreset(preset) }, modifier = buttonModifier) { Text(label) }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
@Suppress("MaxLineLength")
fun AddLoadCustomAlarmPickerDialog(pickupMillis: Long, error: String?, onConfirm: (Long) -> Unit, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val is24Hour = DateFormat.is24HourFormat(context)
    val zone = remember { ZoneId.systemDefault() }
    val defaultTrigger = remember(pickupMillis) { defaultTriggerMillis(pickupMillis) }
    val cal = remember(defaultTrigger) {
        Calendar.getInstance().apply { timeInMillis = defaultTrigger }
    }
    var step by rememberSaveable(pickupMillis) { mutableIntStateOf(0) }
    var selectedDateUtcMillis by rememberSaveable(pickupMillis) {
        mutableLongStateOf(
            dateOnlyUtcMillis(
                cal.get(Calendar.YEAR),
                cal.get(Calendar.MONTH),
                cal.get(Calendar.DAY_OF_MONTH),
            ),
        )
    }
    val dateState = rememberDatePickerState(initialSelectedDateMillis = selectedDateUtcMillis)
    val timeState = rememberTimePickerState(
        initialHour = cal.get(Calendar.HOUR_OF_DAY),
        initialMinute = cal.get(Calendar.MINUTE),
        is24Hour = is24Hour,
    )
    if (step == 0) {
        CustomAlarmDateDialog(
            dateState = dateState,
            onConfirm = {
                selectedDateUtcMillis = dateState.selectedDateMillis ?: selectedDateUtcMillis
                step = 1
            },
            onDismiss = onDismiss,
        )
    } else {
        CustomAlarmTimeDialog(
            zone = zone,
            is24Hour = is24Hour,
            selectedDateUtcMillis = selectedDateUtcMillis,
            timeState = timeState,
            error = error,
            onConfirm = onConfirm,
            onBack = { step = 0 },
            onDismiss = onDismiss,
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CustomAlarmDateDialog(dateState: DatePickerState, onConfirm: () -> Unit, onDismiss: () -> Unit) {
    val tc = LocalTruckColors.current
    DatePickerDialog(
        onDismissRequest = onDismiss,
        colors = DatePickerDefaults.colors(containerColor = tc.CardBackground),
        confirmButton = {
            TextButton(onClick = onConfirm) { Text(stringResource(R.string.common_ok)) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.common_cancel)) }
        },
    ) {
        DatePicker(state = dateState, modifier = Modifier.dialogScroll())
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CustomAlarmTimeDialog(
    zone: ZoneId,
    is24Hour: Boolean,
    selectedDateUtcMillis: Long,
    timeState: TimePickerState,
    error: String?,
    onConfirm: (Long) -> Unit,
    onBack: () -> Unit,
    onDismiss: () -> Unit,
) {
    val tc = LocalTruckColors.current
    val alarmAt = combineDateAndTime(selectedDateUtcMillis, timeState.hour, timeState.minute)
    val alarmLabel = LoadAlarmTimeFormat.format(
        alarmAt,
        zone,
        LocalLocale.current.platformLocale,
        is24Hour,
    )
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = tc.CardBackground,
        titleContentColor = tc.TextPrimary,
        textContentColor = tc.TextPrimary,
        title = { Text(stringResource(R.string.load_alarm_custom_time_title)) },
        text = {
            Column(modifier = Modifier.dialogScroll()) {
                Text(stringResource(R.string.load_alarm_at_time, alarmLabel))
                TimePicker(state = timeState, colors = midnightTimePickerColors())
                error?.let { AlarmErrorText(it) }
            }
        },
        confirmButton = {
            TextButton(onClick = { onConfirm(alarmAt) }) {
                Text(stringResource(R.string.load_alarm_set))
            }
        },
        dismissButton = {
            TextButton(onClick = onBack) { Text(stringResource(R.string.common_cancel)) }
        },
    )
}

@Composable
private fun AlarmErrorText(message: String) {
    Text(
        message,
        color = LocalTruckColors.current.AccentExpense,
        style = MaterialTheme.typography.bodySmall,
        modifier = Modifier.padding(top = 8.dp),
    )
}

@Composable
fun AddLoadExactAlarmDeniedDialog(onOpenSettings: () -> Unit, onDismiss: () -> Unit) {
    val tc = LocalTruckColors.current
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = tc.CardBackground,
        titleContentColor = tc.TextPrimary,
        textContentColor = tc.TextPrimary,
        title = { Text(stringResource(R.string.load_alarm_exact_denied_title)) },
        text = { Text(stringResource(R.string.load_alarm_exact_denied_body)) },
        confirmButton = {
            TextButton(onClick = onOpenSettings) {
                Text(stringResource(R.string.load_alarm_exact_denied_settings))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.common_cancel)) }
        },
    )
}

/** Opens the system exact-alarm screen. Returns false when the screen cannot start. */
fun openExactAlarmSettings(context: Context): Boolean = ExactAlarmAccess.openSettings(context)

@Composable
private fun Modifier.dialogScroll(): Modifier {
    val heightPx = LocalWindowInfo.current.containerSize.height
    val heightDp = with(LocalDensity.current) { heightPx.toDp().value }.toInt()
    val maxHeight = dialogBodyMaxHeightDp(heightDp).dp
    return this.heightIn(max = maxHeight).verticalScroll(rememberScrollState())
}

private fun defaultTriggerMillis(pickupMillis: Long): Long {
    val soonest = System.currentTimeMillis() + MINUTE_MS
    val latest = pickupMillis - MINUTE_MS
    return (pickupMillis - LoadAlarmPlanner.HOUR_MS * 2).coerceAtLeast(soonest).coerceAtMost(latest)
}

private fun dateOnlyUtcMillis(year: Int, monthZeroBased: Int, day: Int): Long {
    val utc = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply {
        clear()
        set(year, monthZeroBased, day, 0, 0, 0)
        set(Calendar.MILLISECOND, 0)
    }
    return utc.timeInMillis
}

private fun combineDateAndTime(dateUtcMillis: Long, hour: Int, minute: Int): Long {
    val utc = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply { timeInMillis = dateUtcMillis }
    val local = Calendar.getInstance().apply {
        set(utc.get(Calendar.YEAR), utc.get(Calendar.MONTH), utc.get(Calendar.DAY_OF_MONTH), hour, minute, 0)
        set(Calendar.MILLISECOND, 0)
    }
    return local.timeInMillis
}

private const val MINUTE_MS = 60_000L
