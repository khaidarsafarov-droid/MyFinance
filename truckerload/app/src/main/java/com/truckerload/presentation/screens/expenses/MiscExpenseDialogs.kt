@file:Suppress("ktlint")

package com.truckerload.presentation.screens.expenses

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.platform.LocalLocale
import com.truckerload.presentation.components.formKeyboard
import com.truckerload.presentation.components.formKeyboardActions
import com.truckerload.presentation.components.blurGate
import com.truckerload.presentation.components.errorSupport
import com.truckerload.presentation.components.rememberBlurGate
import com.truckerload.utils.FieldErrors
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.truckerload.R
import com.truckerload.domain.expense.MiscExpenseFields
import com.truckerload.presentation.components.TlButton
import com.truckerload.presentation.components.TlTextButton
import com.truckerload.presentation.components.dialogAboveIme
import com.truckerload.presentation.components.dialogBodyScroll
import com.truckerload.presentation.screens.add.JournalDatePickerDialog
import com.truckerload.presentation.theme.AppTextFieldDefaults
import com.truckerload.presentation.theme.LocalTruckColors
import com.truckerload.utils.formatIsoDateForDisplay
import com.truckerload.utils.dateStringToUtcDatePickerMillis
import com.truckerload.utils.utcDatePickerMillisToDateString

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MiscExpenseEditorDialog(
    editor: MiscExpenseEditorState,
    isSaving: Boolean,
    onDismiss: () -> Unit,
    onChange: ((MiscExpenseEditorState) -> MiscExpenseEditorState) -> Unit,
    onSave: () -> Unit,
    onDelete: () -> Unit,
) {
    val tc = LocalTruckColors.current
    val locale = LocalLocale.current.platformLocale
    val fieldColors = AppTextFieldDefaults.outlined()
    var showDatePicker by remember { mutableStateOf(false) }
    val amountGate = rememberBlurGate()
    val amountFocus = remember { FocusRequester() }
    val amountError = FieldErrors.amountRes(editor.amountText)
    val showAmountError = amountGate.visibleRes(
        amountError,
        editor.error == MiscExpenseFields.Error.AMOUNT,
    )
    LaunchedEffect(editor.error) {
        if (editor.error == MiscExpenseFields.Error.AMOUNT) {
            runCatching { amountFocus.requestFocus() }
        }
    }
    val isEdit = editor.id > 0

    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = Modifier.dialogAboveIme(),
        containerColor = tc.CardBackground,
        title = {
            Text(
                text = stringResource(
                    if (isEdit) R.string.misc_expense_edit_title else R.string.misc_expense_add,
                ),
                color = tc.TextPrimary,
            )
        },
        text = {
            Column(
                modifier = Modifier.dialogBodyScroll(),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                OutlinedTextField(
                    value = editor.amountText,
                    onValueChange = { value ->
                        onChange {
                            it.copy(amountText = value.filter { ch -> ch.isDigit() || ch == '.' || ch == ',' })
                        }
                    },
                    label = { Text(stringResource(R.string.misc_expense_amount)) },
                    keyboardOptions = formKeyboard(KeyboardType.Decimal),
                    keyboardActions = formKeyboardActions(),
                    modifier = Modifier
                        .fillMaxWidth()
                        .focusRequester(amountFocus)
                        .blurGate(amountGate),
                    singleLine = true,
                    isError = showAmountError != null,
                    supportingText = errorSupport(showAmountError),
                    colors = fieldColors,
                )
                OutlinedTextField(
                    value = editor.description,
                    onValueChange = { value -> onChange { it.copy(description = value) } },
                    label = { Text(stringResource(R.string.misc_expense_description)) },
                    placeholder = { Text(stringResource(R.string.misc_expense_description_hint)) },
                    keyboardOptions = formKeyboard(KeyboardType.Text, done = true),
                    keyboardActions = formKeyboardActions(
                        onDone = { if (amountError == null && editor.description.isNotBlank()) onSave() },
                    ),
                    modifier = Modifier.fillMaxWidth(),
                    minLines = 2,
                    maxLines = 5,
                    isError = editor.error == MiscExpenseFields.Error.DESCRIPTION,
                    supportingText = errorSupport(
                        R.string.misc_expense_error_description.takeIf {
                            editor.error == MiscExpenseFields.Error.DESCRIPTION
                        },
                    ),
                    colors = fieldColors,
                )
                MiscExpenseReceiptAttachSection(
                    receiptPhotoPath = editor.receiptPhotoPath,
                    initialReceiptPhotoPath = editor.initialReceiptPhotoPath,
                    enabled = !isSaving,
                    onReceiptPathChange = { path ->
                        onChange { it.copy(receiptPhotoPath = path) }
                    },
                )
                OutlinedTextField(
                    value = formatIsoDateForDisplay(editor.dateIso, locale),
                    onValueChange = {},
                    readOnly = true,
                    label = { Text(stringResource(R.string.misc_expense_date)) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { showDatePicker = true },
                    trailingIcon = {
                        TlTextButton(onClick = { showDatePicker = true }) {
                            Text(stringResource(R.string.common_edit))
                        }
                    },
                    isError = editor.error == MiscExpenseFields.Error.DATE,
                    supportingText = errorSupport(
                        R.string.misc_expense_error_date.takeIf {
                            editor.error == MiscExpenseFields.Error.DATE
                        },
                    ),
                    colors = fieldColors,
                )
                editor.actionErrorRes?.let { res ->
                    Text(
                        text = stringResource(res),
                        color = tc.AccentExpense,
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
            }
        },
        confirmButton = {
            TlButton(onClick = onSave, enabled = !isSaving) {
                Text(stringResource(R.string.common_save))
            }
        },
        dismissButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                if (isEdit) {
                    TlTextButton(onClick = onDelete, enabled = !isSaving) {
                        Text(
                            text = stringResource(R.string.common_delete),
                            color = tc.AccentExpense,
                        )
                    }
                }
                TlTextButton(onClick = onDismiss, enabled = !isSaving) {
                    Text(stringResource(R.string.common_cancel))
                }
            }
        },
    )

    if (showDatePicker) {
        val initial = dateStringToUtcDatePickerMillis(editor.dateIso)
            ?: System.currentTimeMillis()
        JournalDatePickerDialog(
            recordedAtMillis = System.currentTimeMillis(),
            initialDateMillis = initial,
            onDismiss = { showDatePicker = false },
            onConfirm = { utcMillis ->
                onChange { it.copy(dateIso = utcDatePickerMillisToDateString(utcMillis)) }
            },
        )
    }
}

@Composable
fun MiscExpenseDeleteConfirmDialog(
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
) {
    val tc = LocalTruckColors.current
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = tc.CardBackground,
        title = {
            Text(stringResource(R.string.misc_expense_delete_title), color = tc.TextPrimary)
        },
        text = {
            Text(stringResource(R.string.misc_expense_delete_message), color = tc.TextSecondary)
        },
        confirmButton = {
            TlButton(
                onClick = onConfirm,
                colors = ButtonDefaults.buttonColors(
                    containerColor = tc.Danger,
                    contentColor = Color.White,
                ),
            ) {
                Text(stringResource(R.string.common_delete))
            }
        },
        dismissButton = {
            TlTextButton(onClick = onDismiss) {
                Text(stringResource(R.string.common_cancel))
            }
        },
    )
}

internal fun isoToDisplayDate(iso: String, locale: java.util.Locale = java.util.Locale.getDefault()): String =
    formatIsoDateForDisplay(iso, locale)
