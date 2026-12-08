@file:Suppress("ktlint")

package com.truckerload.presentation.screens.maintenance

import com.truckerload.presentation.icons.AppIcons

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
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
import com.truckerload.presentation.components.TlButton as Button
import com.truckerload.presentation.components.TlOutlinedButton as OutlinedButton
import com.truckerload.presentation.components.TlTextButton as TextButton
import com.truckerload.presentation.components.dialogAboveIme
import com.truckerload.presentation.components.dialogBodyScroll
import com.truckerload.presentation.theme.AppFilterChip
import com.truckerload.presentation.theme.AppTextFieldDefaults
import com.truckerload.presentation.theme.LocalTruckColors
import java.io.File
import java.util.Locale

@Suppress("LongMethod")
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun AddArchiveDialog(
    draft: ArchiveDraft,
    isSaving: Boolean,
    isProcessingPhoto: Boolean,
    errorKey: String?,
    onDismiss: () -> Unit,
    onChange: ((ArchiveDraft) -> ArchiveDraft) -> Unit,
    onSave: () -> Unit,
    onScanPhoto: () -> Unit,
    onPreviewPhoto: (String) -> Unit = {},
) {
    val tc = LocalTruckColors.current
    var showDatePicker by remember { mutableStateOf(false) }
    val fieldColors = AppTextFieldDefaults.outlined(androidx.compose.material3.MaterialTheme.colorScheme.onSurface)
    val total = String.format(Locale.US, "%,.2f", draft.lineTotal())

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = tc.CardBackground,
    ) {
        Column(
            modifier = Modifier
                .dialogBodyScroll()
                .padding(horizontal = 16.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(
                stringResource(
                    if (draft.editingIds.isEmpty()) {
                        R.string.maintenance_add_archive_title
                    } else {
                        R.string.maintenance_edit_archive_title
                    },
                ),
                color = tc.TextPrimary,
            )
                Text(
                    text = stringResource(R.string.maintenance_edit_receipt_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = tc.TextSecondary,
                )
                if (isProcessingPhoto) {
                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                    Text(
                        text = stringResource(R.string.maintenance_ocr_processing),
                        style = MaterialTheme.typography.bodySmall,
                        color = tc.TextSecondary,
                    )
                }
                if (!draft.photoPath.isNullOrBlank()) {
                    val photo = draft.photoPath
                    AsyncImage(
                        model = File(photo),
                        contentDescription = stringResource(R.string.maintenance_receipt_photo),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(140.dp)
                            .clip(MaterialTheme.shapes.medium)
                            .clickable { onPreviewPhoto(photo) },
                        contentScale = ContentScale.Fit,
                    )
                }
                OutlinedButton(onClick = onScanPhoto, modifier = Modifier.fillMaxWidth()) {
                    Icon(AppIcons.CameraAlt, contentDescription = null)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        stringResource(
                            if (draft.photoPath.isNullOrBlank()) {
                                R.string.maintenance_scan_receipt
                            } else {
                                R.string.maintenance_retake_photo
                            },
                        ),
                    )
                }
                OutlinedTextField(
                    value = draft.serviceName,
                    onValueChange = { value -> onChange { it.copy(serviceName = value) } },
                    label = { Text(stringResource(R.string.maintenance_archive_service)) },
                    placeholder = { Text(stringResource(R.string.maintenance_archive_service_hint)) },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    colors = fieldColors,
                )
                OutlinedTextField(
                    value = draft.serviceDate,
                    onValueChange = {},
                    readOnly = true,
                    label = { Text(stringResource(R.string.maintenance_archive_when)) },
                    modifier = Modifier.fillMaxWidth(),
                    trailingIcon = {
                        TextButton(onClick = { showDatePicker = true }) {
                            Text(stringResource(R.string.common_edit))
                        }
                    },
                    colors = fieldColors,
                )
                draft.lines.forEachIndexed { index, line ->
                    ServiceLineRow(
                        line = line,
                        showRemove = draft.lines.size > 1,
                        fieldColors = fieldColors,
                        descriptionError = errorKey == "empty_description" || errorKey == "empty_lines",
                        amountError = errorKey == "invalid_amount",
                        onDescription = { value ->
                            onChange { draft ->
                                draft.copy(lines = draft.lines.mapIndexed { i, item ->
                                    if (i == index) item.copy(description = value) else item
                                })
                            }
                        },
                        onAmount = { value ->
                            onChange { draft ->
                                draft.copy(lines = draft.lines.mapIndexed { i, item ->
                                    if (i == index) {
                                        item.copy(amount = value.filter { ch -> ch.isDigit() || ch == '.' || ch == ',' })
                                    } else {
                                        item
                                    }
                                })
                            }
                        },
                        onRemove = {
                            onChange { draft ->
                                val next = draft.lines.filterIndexed { i, _ -> i != index }
                                draft.copy(lines = next.ifEmpty { listOf(ArchiveLineDraft()) })
                            }
                        },
                    )
                }
                OutlinedButton(
                    onClick = { onChange { it.copy(lines = it.lines + ArchiveLineDraft()) } },
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Icon(AppIcons.Add, contentDescription = null)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(stringResource(R.string.maintenance_add_line))
                }
                Text(
                    text = stringResource(R.string.maintenance_lines_total, total),
                    style = MaterialTheme.typography.titleMedium,
                    color = tc.AccentExpense,
                )
                Row(
                    modifier = Modifier.horizontalScroll(androidx.compose.foundation.rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    MaintenancePreset.entries.forEach { preset ->
                        val presetTitle = stringResource(preset.titleRes)
                        AppFilterChip(
                            selected = draft.category == preset.category,
                            onClick = {
                                onChange { it.copy(category = preset.category, serviceName = presetTitle) }
                            },
                            label = { Text(stringResource(preset.titleRes)) },
                        )
                    }
                }
                OutlinedTextField(
                    value = draft.notes,
                    onValueChange = { value -> onChange { it.copy(notes = value) } },
                    label = { Text(stringResource(R.string.maintenance_notes)) },
                    modifier = Modifier.fillMaxWidth(),
                    colors = fieldColors,
                )
                OutlinedTextField(
                    value = draft.odometer,
                    onValueChange = { value ->
                        onChange { it.copy(odometer = value.filter { ch -> ch.isDigit() || ch == '.' || ch == ',' }) }
                    },
                    label = { Text(stringResource(R.string.maintenance_visit_odometer)) },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    colors = fieldColors,
                )
                errorKey?.let { key ->
                    Text(errorText(key), color = tc.AccentExpense, style = MaterialTheme.typography.bodySmall)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TextButton(onClick = onDismiss, modifier = Modifier.weight(1f)) {
                        Text(stringResource(R.string.common_cancel))
                    }
                    Button(
                        onClick = onSave,
                        enabled = !isSaving && !isProcessingPhoto,
                        modifier = Modifier.weight(1f),
                    ) {
                        Text(stringResource(R.string.common_save))
                    }
                }
            }
    }
    if (showDatePicker) {
        IsoDatePickerDialog(
            initial = draft.serviceDate,
            onDismiss = { showDatePicker = false },
            onConfirm = { date ->
                onChange { it.copy(serviceDate = date) }
                showDatePicker = false
            },
        )
    }
}

private const val NAME_WEIGHT = 1.5f
private const val PRICE_WEIGHT = 0.9f

@Composable
private fun ServiceLineRow(
    line: ArchiveLineDraft,
    showRemove: Boolean,
    fieldColors: androidx.compose.material3.TextFieldColors,
    descriptionError: Boolean,
    amountError: Boolean,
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
            modifier = Modifier.weight(NAME_WEIGHT),
            singleLine = true,
            isError = descriptionError && line.description.isBlank(),
            colors = fieldColors,
        )
        OutlinedTextField(
            value = line.amount,
            onValueChange = onAmount,
            label = { Text(stringResource(R.string.maintenance_line_price)) },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            modifier = Modifier.weight(PRICE_WEIGHT),
            singleLine = true,
            isError = amountError && (line.parsedAmount() == null || (line.parsedAmount() ?: 0.0) < 0.0),
            colors = fieldColors,
        )
        if (showRemove) {
            IconButton(onClick = onRemove) {
                Icon(
                    AppIcons.Delete,
                    contentDescription = stringResource(R.string.common_delete),
                    tint = tc.TextSecondary,
                )
            }
        }
    }
}
