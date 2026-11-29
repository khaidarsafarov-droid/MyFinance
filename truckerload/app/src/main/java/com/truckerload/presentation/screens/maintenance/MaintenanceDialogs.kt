package com.truckerload.presentation.screens.maintenance

import com.truckerload.presentation.icons.AppIcons

import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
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
    val tc = LocalTruckColors.current
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(8.dp),
        ) {
            AsyncImage(
                model = File(path),
                contentDescription = stringResource(R.string.maintenance_receipt_photo),
                modifier = Modifier
                    .fillMaxSize()
                    .align(Alignment.Center),
                contentScale = ContentScale.Fit,
            )
            IconButton(
                onClick = onDismiss,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(8.dp),
            ) {
                Icon(
                    AppIcons.Close,
                    contentDescription = stringResource(R.string.common_cancel),
                    tint = tc.TextPrimary,
                )
            }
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
        DatePicker(state = state)
    }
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

    else -> stringResource(R.string.common_save_failed)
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
