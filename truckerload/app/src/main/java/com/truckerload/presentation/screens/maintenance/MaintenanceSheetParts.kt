@file:Suppress("ktlint")

package com.truckerload.presentation.screens.maintenance

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import com.truckerload.presentation.components.TlModalBottomSheet
import com.truckerload.presentation.components.rememberSheetDiscardGuard
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextFieldColors
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.truckerload.R
import com.truckerload.domain.units.DisplayUnits
import com.truckerload.domain.units.MeasurementUnits
import com.truckerload.presentation.components.PdfFirstPageThumb
import com.truckerload.presentation.components.isPdfAttachment
import com.truckerload.presentation.components.TlButton as Button
import com.truckerload.presentation.components.TlOutlinedButton as OutlinedButton
import com.truckerload.presentation.components.TlTextButton as TextButton
import com.truckerload.presentation.components.formKeyboard
import com.truckerload.presentation.components.formKeyboardActions
import com.truckerload.presentation.icons.AppIcons
import com.truckerload.presentation.theme.AppTextFieldDefaults
import com.truckerload.presentation.theme.LocalTruckColors
import java.io.File
import java.util.Locale

/** Bottom sheet for every Maintenance form (same as the iOS sheets): title, body, Cancel / Save. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun MaintenanceFormSheet(
    title: String,
    isSaving: Boolean,
    onDismiss: () -> Unit,
    onSave: () -> Unit,
    saveLabel: String = stringResource(R.string.common_save),
    /** True when the form differs from how it opened: closing then asks "Discard changes?" first. */
    isDirty: Boolean = false,
    content: @Composable ColumnScope.() -> Unit,
) {
    val tc = LocalTruckColors.current
    // Swipe down, scrim tap, system Back and Cancel all go through the guard while [isDirty].
    val guard = rememberSheetDiscardGuard(isDirty = isDirty, onDismiss = onDismiss)
    TlModalBottomSheet(
        onDismissRequest = guard::requestClose,
        sheetState = guard.sheetState,
        containerColor = tc.CardBackground,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .imePadding()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 16.dp),
        ) {
            Text(title, style = MaterialTheme.typography.titleLarge, color = tc.TextPrimary)
            Spacer(Modifier.size(12.dp))
            Column(
                modifier = Modifier
                    .weight(1f, fill = false)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                content = content,
            )
            Spacer(Modifier.size(12.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.End),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TextButton(onClick = guard::requestClose) { Text(stringResource(R.string.common_cancel)) }
                Button(onClick = onSave, enabled = !isSaving) { Text(saveLabel) }
            }
        }
    }
}

@Composable
internal fun MaintenanceTextField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    placeholder: String? = null,
    keyboardType: KeyboardType = KeyboardType.Text,
    supporting: String? = null,
    colors: TextFieldColors = AppTextFieldDefaults.outlined(),
) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        label = { Text(label) },
        placeholder = placeholder?.let { { Text(it) } },
        supportingText = supporting?.let { { Text(it) } },
        keyboardOptions = formKeyboard(keyboardType, done = true),
        keyboardActions = formKeyboardActions(),
        modifier = modifier.fillMaxWidth(),
        singleLine = true,
        colors = colors,
    )
}

/** Read-only date row with a "Change" button that opens the date picker. */
@Composable
internal fun MaintenanceDateField(
    label: String,
    value: String,
    onPick: (String) -> Unit,
    modifier: Modifier = Modifier,
    placeholder: String? = null,
) {
    var open by remember { mutableStateOf(false) }
    OutlinedTextField(
        value = value,
        onValueChange = {},
        readOnly = true,
        label = { Text(label) },
        placeholder = placeholder?.let { { Text(it) } },
        modifier = modifier.fillMaxWidth(),
        trailingIcon = {
            TextButton(onClick = { open = true }) { Text(stringResource(R.string.common_edit)) }
        },
        colors = AppTextFieldDefaults.outlined(),
    )
    if (open) {
        IsoDatePickerDialog(
            initial = value,
            onDismiss = { open = false },
            onConfirm = { date ->
                onPick(date)
                open = false
            },
        )
    }
}

/** Line items: description + price per row, "Add line". Reused by the visit and "Done" sheets. */
@Composable
internal fun LineItemsEditor(
    lines: List<ArchiveLineDraft>,
    onLines: (List<ArchiveLineDraft>) -> Unit,
    allowEmpty: Boolean = false,
) {
    val fieldColors = AppTextFieldDefaults.outlined()
    lines.forEachIndexed { index, line ->
        ServiceLineRow(
            line = line,
            showRemove = allowEmpty || lines.size > 1,
            fieldColors = fieldColors,
            onDescription = { value ->
                onLines(lines.mapIndexed { i, item -> if (i == index) item.copy(description = value) else item })
            },
            onAmount = { value ->
                val clean = value.filter { ch -> ch.isDigit() || ch == '.' || ch == ',' }
                onLines(lines.mapIndexed { i, item -> if (i == index) item.copy(amount = clean) else item })
            },
            onRemove = {
                val next = lines.filterIndexed { i, _ -> i != index }
                onLines(if (allowEmpty) next else next.ifEmpty { listOf(ArchiveLineDraft()) })
            },
        )
    }
    OutlinedButton(onClick = { onLines(lines + ArchiveLineDraft()) }, modifier = Modifier.fillMaxWidth()) {
        Icon(AppIcons.Add, contentDescription = null)
        Spacer(modifier = Modifier.width(8.dp))
        Text(stringResource(R.string.maintenance_add_line))
    }
}

@Composable
private fun ServiceLineRow(
    line: ArchiveLineDraft,
    showRemove: Boolean,
    fieldColors: TextFieldColors,
    onDescription: (String) -> Unit,
    onAmount: (String) -> Unit,
    onRemove: () -> Unit,
) {
    val tc = LocalTruckColors.current
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        OutlinedTextField(
            value = line.description,
            onValueChange = onDescription,
            label = { Text(stringResource(R.string.maintenance_line_name)) },
            modifier = Modifier.weight(1f),
            singleLine = true,
            colors = fieldColors,
        )
        OutlinedTextField(
            value = line.amount,
            onValueChange = onAmount,
            label = { Text(stringResource(R.string.maintenance_line_price)) },
            keyboardOptions = formKeyboard(KeyboardType.Decimal, done = true),
            keyboardActions = formKeyboardActions(),
            modifier = Modifier.weight(1f),
            singleLine = true,
            colors = fieldColors,
        )
        if (showRemove) {
            IconButton(onClick = onRemove) {
                Icon(
                    AppIcons.Close,
                    contentDescription = stringResource(R.string.common_delete),
                    tint = tc.TextSecondary,
                )
            }
        }
    }
}

/** Pictures chosen while a form is open. They are saved with the visit. */
@Composable
internal fun DraftPhotos(
    paths: List<String>,
    onAddPhoto: () -> Unit,
    onRemovePhoto: (String) -> Unit,
) {
    val tc = LocalTruckColors.current
    if (paths.isNotEmpty()) {
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            itemsIndexed(paths, key = { _, path -> path }) { index, path ->
                Box {
                    val thumbMod = Modifier
                        .size(72.dp)
                        .clip(MaterialTheme.shapes.medium)
                    if (isPdfAttachment(path)) {
                        PdfFirstPageThumb(
                            path = path,
                            contentDescription = stringResource(R.string.maintenance_photo_thumb, index + 1),
                            modifier = thumbMod,
                        )
                    } else {
                    AsyncImage(
                        model = File(path),
                        contentDescription = stringResource(R.string.maintenance_photo_thumb, index + 1),
                        modifier = thumbMod,
                        contentScale = ContentScale.Crop,
                    )
                    }
                    IconButton(
                        onClick = { onRemovePhoto(path) },
                        modifier = Modifier.align(Alignment.TopEnd).size(28.dp),
                    ) {
                        Icon(
                            AppIcons.Close,
                            contentDescription = stringResource(R.string.maintenance_remove_photo),
                            tint = tc.AccentExpense,
                        )
                    }
                }
            }
        }
    }
    OutlinedButton(onClick = onAddPhoto, modifier = Modifier.fillMaxWidth()) {
        Icon(AppIcons.CameraAlt, contentDescription = null)
        Spacer(modifier = Modifier.width(8.dp))
        Text(stringResource(R.string.maintenance_add_photos))
    }
}

/** "427,150 mi" (or km when the app shows kilometers). [miles] is always stored miles. */
@Composable
internal fun distanceText(miles: Number): String {
    val metric = DisplayUnits.isMetric
    val shown = String.format(Locale.US, "%,.0f", MeasurementUnits.displayDistance(miles.toDouble(), metric))
    return stringResource(if (metric) R.string.maintenance_distance_km else R.string.maintenance_distance_mi, shown)
}

/** Label for an odometer field in the display unit. */
@Composable
internal fun odometerLabel(): String = stringResource(
    if (DisplayUnits.isMetric) R.string.maintenance_odometer_field_km else R.string.maintenance_odometer_field,
)

private const val CENTS_PER_DOLLAR = 100.0

internal fun money(cents: Long): String = String.format(Locale.US, "$%,.2f", cents / CENTS_PER_DOLLAR)
