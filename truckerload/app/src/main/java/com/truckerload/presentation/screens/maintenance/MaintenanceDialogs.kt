package com.truckerload.presentation.screens.maintenance

import com.truckerload.presentation.components.OverlayCloseButton
import com.truckerload.presentation.icons.AppIcons

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.foundation.gestures.rememberTransformableState
import androidx.compose.foundation.gestures.transformable
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage
import com.truckerload.R
import com.truckerload.presentation.components.TlOutlinedButton as OutlinedButton
import com.truckerload.presentation.components.TlTextButton as TextButton
import com.truckerload.presentation.theme.LocalTruckColors
import java.io.File
import com.truckerload.utils.dateStringToUtcDatePickerMillis
import com.truckerload.utils.utcDatePickerMillisToDateString
import java.time.LocalDate
import java.time.format.DateTimeFormatter

private const val MIN_ZOOM = 1f
private const val MAX_ZOOM = 6f

@Composable
internal fun ReceiptSourceDialog(
    onDismiss: () -> Unit,
    onCamera: () -> Unit,
    onGallery: () -> Unit,
) {
    val tc = LocalTruckColors.current
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = tc.CardBackground,
        title = {
            Text(stringResource(R.string.maintenance_scan_source_title), color = tc.TextPrimary)
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = stringResource(R.string.maintenance_scan_source_hint),
                    color = tc.TextSecondary,
                    style = MaterialTheme.typography.bodyMedium,
                )
                OutlinedButton(onClick = onCamera, modifier = Modifier.fillMaxWidth()) {
                    Icon(AppIcons.CameraAlt, contentDescription = null)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(stringResource(R.string.camera))
                }
                OutlinedButton(onClick = onGallery, modifier = Modifier.fillMaxWidth()) {
                    Icon(AppIcons.PhotoLibrary, contentDescription = null)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(stringResource(R.string.profile_photo_from_gallery))
                }
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.common_cancel))
            }
        },
    )
}

@Composable
internal fun ReceiptPhotoViewerDialog(
    path: String,
    onDismiss: () -> Unit,
) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false,
        ),
    ) {
        var scale by remember { mutableFloatStateOf(1f) }
        var offset by remember { mutableStateOf(Offset.Zero) }
        val transform = rememberTransformableState { zoom, pan, _ ->
            scale = (scale * zoom).coerceIn(MIN_ZOOM, MAX_ZOOM)
            offset += pan
        }
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black)
                .padding(8.dp),
        ) {
            AsyncImage(
                model = File(path),
                contentDescription = stringResource(R.string.maintenance_receipt_photo),
                modifier = Modifier
                    .fillMaxSize()
                    .align(Alignment.Center)
                    .transformable(transform)
                    .graphicsLayer(
                        scaleX = scale,
                        scaleY = scale,
                        translationX = offset.x,
                        translationY = offset.y,
                    ),
                contentScale = ContentScale.Fit,
            )
            OverlayCloseButton(
                onClick = onDismiss,
                modifier = Modifier.align(Alignment.TopEnd),
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun IsoDatePickerDialog(
    initial: String,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit,
) {
    val tc = LocalTruckColors.current
    val initialMillis = isoDatePickerInitialMillis(initial)
    val state = rememberDatePickerState(initialSelectedDateMillis = initialMillis)
    DatePickerDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(onClick = {
                val millis = state.selectedDateMillis ?: return@TextButton
                onConfirm(utcDatePickerMillisToDateString(millis))
            }) {
                Text(stringResource(R.string.common_save))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.common_cancel))
            }
        },
        colors = androidx.compose.material3.DatePickerDefaults.colors(containerColor = tc.CardBackground),
    ) {
        DatePicker(
            state = state,
            colors = maintenanceDatePickerColors(),
        )
    }
}

@Composable
private fun maintenanceDatePickerColors(): androidx.compose.material3.DatePickerColors {
    val tc = LocalTruckColors.current
    return androidx.compose.material3.DatePickerDefaults.colors(
        containerColor = tc.CardBackground,
        titleContentColor = tc.TextPrimary,
        headlineContentColor = tc.TextPrimary,
        weekdayContentColor = tc.TextSecondary,
        subheadContentColor = tc.TextSecondary,
        yearContentColor = tc.TextPrimary,
        currentYearContentColor = tc.AccentPrimary,
        selectedYearContentColor = tc.OnAccent,
        selectedYearContainerColor = tc.AccentPrimary,
        dayContentColor = tc.TextPrimary,
        selectedDayContentColor = tc.OnAccent,
        selectedDayContainerColor = tc.AccentPrimary,
        todayContentColor = tc.AccentPrimary,
        todayDateBorderColor = tc.AccentPrimary,
    )
}

@Composable
internal fun errorText(key: String): String = when (key) {
    "empty_title" -> stringResource(R.string.maintenance_error_empty_title)

    "invalid_interval" -> stringResource(
        if (com.truckerload.domain.units.DisplayUnits.isMetric) {
            R.string.maintenance_error_interval_km
        } else {
            R.string.maintenance_error_interval
        },
    )

    "invalid_odometer" -> stringResource(
        if (com.truckerload.domain.units.DisplayUnits.isMetric) {
            R.string.maintenance_error_odometer_km
        } else {
            R.string.maintenance_error_odometer
        },
    )

    "invalid_due_date" -> stringResource(R.string.maintenance_error_due_date)

    "invalid_repeat" -> stringResource(R.string.maintenance_error_repeat)

    "empty_description" -> stringResource(R.string.maintenance_error_description)

    "invalid_amount" -> stringResource(R.string.maintenance_error_amount)

    "empty_lines" -> stringResource(R.string.maintenance_error_empty_lines)

    "photo_failed" -> stringResource(R.string.maintenance_error_photo)

    else -> stringResource(R.string.common_save_failed)
}

@Composable
internal fun MaintenanceDoneDialog(
    pending: MaintenancePendingDone,
    isSaving: Boolean,
    errorKey: String?,
    onOdometerChange: (String) -> Unit,
    onDone: () -> Unit,
    onLogVisit: () -> Unit,
    onDismiss: () -> Unit,
) {
    val tc = LocalTruckColors.current
    val metric = com.truckerload.domain.units.DisplayUnits.isMetric
    AlertDialog(
        onDismissRequest = { if (!isSaving) onDismiss() },
        containerColor = tc.CardBackground,
        title = { Text(stringResource(R.string.maintenance_done_title), color = tc.TextPrimary) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = stringResource(R.string.maintenance_done_body, pending.title),
                    color = tc.TextSecondary,
                    style = MaterialTheme.typography.bodyMedium,
                )
                androidx.compose.material3.OutlinedTextField(
                    value = pending.odometerText,
                    onValueChange = onOdometerChange,
                    label = {
                        Text(
                            stringResource(
                                if (metric) {
                                    R.string.maintenance_done_odometer_km
                                } else {
                                    R.string.maintenance_done_odometer
                                },
                            ),
                        )
                    },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    colors = com.truckerload.presentation.theme.AppTextFieldDefaults.outlined(),
                )
                errorKey?.let { key ->
                    Text(errorText(key), color = tc.AccentExpense, style = MaterialTheme.typography.bodySmall)
                }
            }
        },
        confirmButton = {
            Column {
                TextButton(onClick = onLogVisit, enabled = !isSaving) {
                    Text(stringResource(R.string.maintenance_done_log))
                }
                TextButton(onClick = onDone, enabled = !isSaving) {
                    Text(stringResource(R.string.maintenance_mark_done))
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, enabled = !isSaving) {
                Text(stringResource(R.string.common_cancel))
            }
        },
    )
}

/**
 * Material3 DatePicker works in UTC-midnight millis. Reading them in the phone's zone shifted
 * every picked maintenance date one day back in the US (audit G5-02/03). When [initial] is empty
 * or broken we fall back to the phone's *local* today: raw System.currentTimeMillis() is already
 * "tomorrow" in UTC after ~7 PM Eastern.
 */
internal fun isoDatePickerInitialMillis(initial: String, today: LocalDate = LocalDate.now()): Long =
    dateStringToUtcDatePickerMillis(initial)
        ?: dateStringToUtcDatePickerMillis(today.format(DateTimeFormatter.ISO_LOCAL_DATE))
        ?: 0L
