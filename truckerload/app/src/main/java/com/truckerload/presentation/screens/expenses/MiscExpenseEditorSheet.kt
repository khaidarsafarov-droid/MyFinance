@file:Suppress("MaxLineLength")

package com.truckerload.presentation.screens.expenses

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLocale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.truckerload.R
import com.truckerload.domain.expense.MiscExpenseFields
import com.truckerload.domain.finance.ExpenseCategory
import com.truckerload.domain.finance.ReimbStatus
import com.truckerload.presentation.components.TlButton
import com.truckerload.presentation.components.TlModalBottomSheet
import com.truckerload.presentation.components.TlTextButton
import com.truckerload.presentation.components.errorSupport
import com.truckerload.presentation.components.formKeyboard
import com.truckerload.presentation.components.rememberSheetDiscardGuard
import com.truckerload.presentation.components.rememberSnapshotDirty
import com.truckerload.presentation.screens.add.JournalDatePickerDialog
import com.truckerload.presentation.theme.AppTextFieldDefaults
import com.truckerload.presentation.theme.LocalTruckColors
import com.truckerload.utils.dateStringToUtcDatePickerMillis
import com.truckerload.utils.formatIsoDateForDisplay
import com.truckerload.utils.utcDatePickerMillisToDateString

/** Add / Edit expense: a full-height sheet (same on iOS). */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Suppress("LongMethod") // One form, top to bottom.
@Composable
fun MiscExpenseEditorSheet(
    editor: MiscExpenseEditorState,
    loadOptions: List<ExpenseLoadOption>,
    isSaving: Boolean,
    onDismiss: () -> Unit,
    onChange: ((MiscExpenseEditorState) -> MiscExpenseEditorState) -> Unit,
    onSave: () -> Unit,
    onDelete: () -> Unit,
    onViewReceipt: (String) -> Unit,
) {
    val tc = LocalTruckColors.current
    val locale = LocalLocale.current.platformLocale
    val fieldColors = AppTextFieldDefaults.outlined()
    var showDatePicker by remember { mutableStateOf(false) }
    val isEdit = editor.id > 0
    // Unsaved edits: swipe down, scrim tap, system Back and Cancel ask "Discard changes?" first.
    val isDirty = rememberSnapshotDirty(editor.formSnapshot())
    val guard = rememberSheetDiscardGuard(isDirty = isDirty, onDismiss = onDismiss)
    TlModalBottomSheet(
        onDismissRequest = guard::requestClose,
        sheetState = guard.sheetState,
        containerColor = tc.CardBackground,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight()
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = stringResource(if (isEdit) R.string.misc_expense_edit_title else R.string.misc_expense_add),
                style = MaterialTheme.typography.titleLarge,
                color = tc.TextPrimary,
            )
            OutlinedTextField(
                value = editor.amountText,
                onValueChange = { value ->
                    onChange { it.copy(amountText = value.filter { ch -> ch.isDigit() || ch == '.' || ch == ',' }) }
                },
                label = { Text(stringResource(R.string.misc_expense_amount)) },
                keyboardOptions = formKeyboard(KeyboardType.Decimal),
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                isError = editor.error == MiscExpenseFields.Error.AMOUNT,
                supportingText = errorSupport(R.string.expense_error_amount.takeIf { editor.error == MiscExpenseFields.Error.AMOUNT }),
                colors = fieldColors,
            )
            Text(stringResource(R.string.expense_category), style = MaterialTheme.typography.labelLarge, color = tc.TextSecondary)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ExpenseCategory.entries.forEach { cat ->
                    FilterChip(
                        selected = editor.category == cat,
                        onClick = { onChange { it.copy(category = cat) } },
                        label = { Text(stringResource(cat.labelRes())) },
                        colors = goldChipColors(),
                    )
                }
            }
            if (editor.error == MiscExpenseFields.Error.CATEGORY) {
                Text(stringResource(R.string.expense_error_category), color = tc.AccentExpense, style = MaterialTheme.typography.bodySmall)
            }
            if (editor.category == ExpenseCategory.SUPPLIES) {
                Text(stringResource(R.string.expense_supplies_hint), color = tc.TextSecondary, style = MaterialTheme.typography.bodySmall)
            }
            OutlinedTextField(
                value = editor.description,
                onValueChange = { value -> onChange { it.copy(description = value) } },
                label = {
                    Text(
                        stringResource(
                            if (editor.category ==
                                ExpenseCategory.OTHER
                            ) {
                                R.string.misc_expense_description
                            } else {
                                R.string.expense_description_optional
                            },
                        ),
                    )
                },
                placeholder = { Text(stringResource(R.string.misc_expense_description_hint)) },
                keyboardOptions = formKeyboard(KeyboardType.Text, done = true),
                modifier = Modifier.fillMaxWidth(),
                minLines = 2,
                maxLines = 5,
                isError = editor.error == MiscExpenseFields.Error.DESCRIPTION,
                supportingText = errorSupport(
                    R.string.misc_expense_error_description.takeIf { editor.error == MiscExpenseFields.Error.DESCRIPTION },
                ),
                colors = fieldColors,
            )
            OutlinedTextField(
                value = formatIsoDateForDisplay(editor.dateIso, locale),
                onValueChange = {},
                readOnly = true,
                label = { Text(stringResource(R.string.misc_expense_date)) },
                modifier = Modifier.fillMaxWidth().clickable { showDatePicker = true },
                trailingIcon = {
                    TlTextButton(onClick = { showDatePicker = true }) { Text(stringResource(R.string.common_edit)) }
                },
                isError = editor.error == MiscExpenseFields.Error.DATE,
                supportingText = errorSupport(R.string.misc_expense_error_date.takeIf { editor.error == MiscExpenseFields.Error.DATE }),
                colors = fieldColors,
            )
            Text(stringResource(R.string.expense_status), style = MaterialTheme.typography.labelLarge, color = tc.TextSecondary)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.horizontalScroll(rememberScrollState())) {
                ReimbStatus.entries.forEach { status ->
                    FilterChip(
                        selected = editor.reimbStatus == status,
                        onClick = { onChange { it.copy(reimbStatus = status) } },
                        label = { Text(stringResource(status.labelRes())) },
                        colors = goldChipColors(),
                    )
                }
            }
            LoadPicker(editor.loadId, loadOptions) { id -> onChange { it.copy(loadId = id) } }
            MiscExpenseReceiptAttachSection(
                receiptPhotoPath = editor.receiptPhotoPath,
                initialReceiptPhotoPath = editor.initialReceiptPhotoPath,
                enabled = !isSaving,
                onReceiptPathChange = { path -> onChange { it.copy(receiptPhotoPath = path) } },
                onView = onViewReceipt,
            )
            editor.actionErrorRes?.let { res ->
                Text(stringResource(res), color = tc.AccentExpense, style = MaterialTheme.typography.bodyMedium)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                if (isEdit) {
                    TlTextButton(onClick = onDelete, enabled = !isSaving) {
                        Text(stringResource(R.string.common_delete), color = tc.AccentExpense)
                    }
                }
                TlTextButton(onClick = guard::requestClose, enabled = !isSaving, modifier = Modifier.weight(1f)) {
                    Text(stringResource(R.string.common_cancel))
                }
                TlButton(onClick = onSave, enabled = !isSaving) { Text(stringResource(R.string.common_save)) }
            }
        }
    }
    if (showDatePicker) {
        JournalDatePickerDialog(
            recordedAtMillis = System.currentTimeMillis(),
            initialDateMillis = dateStringToUtcDatePickerMillis(editor.dateIso) ?: System.currentTimeMillis(),
            onDismiss = { showDatePicker = false },
            onConfirm = { utcMillis -> onChange { it.copy(dateIso = utcDatePickerMillisToDateString(utcMillis)) } },
        )
    }
}

/** Optional "Attach to load": recent loads by trip id, or none. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun LoadPicker(selected: String?, options: List<ExpenseLoadOption>, onSelect: (String?) -> Unit) {
    val tc = LocalTruckColors.current
    var expanded by remember { mutableStateOf(false) }
    val current = options.firstOrNull { it.id == selected }
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(stringResource(R.string.expense_attach_load), style = MaterialTheme.typography.labelLarge, color = tc.TextSecondary)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(
                selected = selected == null,
                onClick = { onSelect(null) },
                label = { Text(stringResource(R.string.expense_no_load)) },
                colors = goldChipColors(),
            )
            if (current != null) {
                FilterChip(selected = true, onClick = { expanded = true }, label = { Text(current.tripId) }, colors = goldChipColors())
            }
            TlTextButton(onClick = { expanded = !expanded }) { Text(stringResource(R.string.expense_choose_load)) }
        }
        if (expanded) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                options.take(VISIBLE_LOADS).forEach { option ->
                    FilterChip(
                        selected = option.id == selected,
                        onClick = {
                            onSelect(option.id)
                            expanded = false
                        },
                        label = { Text("${option.tripId} · ${option.dateIso.drop(DATE_MONTH_START)}") },
                        colors = goldChipColors(),
                    )
                }
            }
        }
    }
}

private const val VISIBLE_LOADS = 20
private const val DATE_MONTH_START = 5
