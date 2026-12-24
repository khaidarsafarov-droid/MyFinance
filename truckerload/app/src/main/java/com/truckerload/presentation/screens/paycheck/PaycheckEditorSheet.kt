package com.truckerload.presentation.screens.paycheck

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.truckerload.R
import com.truckerload.presentation.components.TlButton
import com.truckerload.presentation.components.TlModalBottomSheet
import com.truckerload.presentation.components.TlOutlinedButton
import com.truckerload.presentation.components.TlTextButton
import com.truckerload.presentation.components.errorSupport
import com.truckerload.presentation.components.formKeyboard
import com.truckerload.presentation.components.rememberSheetDiscardGuard
import com.truckerload.presentation.components.rememberSnapshotDirty
import com.truckerload.presentation.screens.add.JournalDatePickerDialog
import com.truckerload.presentation.theme.AppTextFieldDefaults
import com.truckerload.presentation.theme.LocalTruckColors
import com.truckerload.utils.dateStringToUtcDatePickerMillis
import com.truckerload.utils.formatDateForDisplay
import com.truckerload.utils.formatIsoDate

/** Edit sheet: net, gross, deductions, miles, pay date, company, notes and the original file. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PaycheckEditorSheet(
    editor: PaycheckEditorState,
    isSaving: Boolean,
    controller: PaycheckEditorActions,
    onOpenFile: () -> Unit,
    onAttachFile: () -> Unit,
) {
    val tc = LocalTruckColors.current
    var showDatePicker by remember { mutableStateOf(false) }
    if (showDatePicker) {
        JournalDatePickerDialog(
            recordedAtMillis = editor.depositDate,
            initialDateMillis = dateStringToUtcDatePickerMillis(formatIsoDate(editor.depositDate))
                ?: editor.depositDate,
            onDismiss = { showDatePicker = false },
            onConfirm = controller::setDepositDay,
        )
    }
    // Unsaved edits: swipe down, scrim tap, system Back and Cancel ask "Discard changes?" first.
    val isDirty = rememberSnapshotDirty(editor.formSnapshot())
    val guard = rememberSheetDiscardGuard(isDirty = isDirty, onDismiss = controller::dismiss)
    TlModalBottomSheet(
        onDismissRequest = guard::requestClose,
        sheetState = guard.sheetState,
        containerColor = tc.CardBackground,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .imePadding()
                .padding(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            EditorAmounts(editor, controller)
            TlOutlinedButton(
                onClick = { showDatePicker = true },
                enabled = !isSaving,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(stringResource(R.string.paycheck_pay_date_value, formatDateForDisplay(editor.depositDate)))
            }
            EditorFile(editor, isSaving, onOpenFile, onAttachFile)
            EditorButtons(isSaving, controller, onCancel = guard::requestClose)
        }
    }
}

@Composable
private fun EditorAmounts(editor: PaycheckEditorState, controller: PaycheckEditorActions) {
    val tc = LocalTruckColors.current
    Text(
        text = stringResource(R.string.paycheck_edit_title),
        style = MaterialTheme.typography.titleLarge,
        color = tc.TextPrimary,
    )
    Text(
        text = stringResource(
            R.string.paycheck_edit_week,
            editor.paycheck.weekNumber,
            paycheckWeekTitle(editor.paycheck),
        ),
        style = MaterialTheme.typography.bodySmall,
        color = tc.TextSecondary,
    )
    OutlinedTextField(
        value = editor.netText,
        onValueChange = { value -> controller.update { it.copy(netText = value) } },
        label = { Text(stringResource(R.string.paycheck_net_amount)) },
        keyboardOptions = formKeyboard(KeyboardType.Decimal),
        modifier = Modifier.fillMaxWidth(),
        singleLine = true,
        shape = RoundedCornerShape(14.dp),
        isError = editor.error != null,
        supportingText = errorSupport(R.string.common_amount_must_be_positive.takeIf { editor.error != null }),
        colors = AppTextFieldDefaults.outlined(),
    )
    PaycheckDetailInputs(details = editor.details, error = editor.detailError, onChange = controller::updateDetails)
}

@Composable
private fun EditorFile(editor: PaycheckEditorState, isSaving: Boolean, onOpen: () -> Unit, onAttach: () -> Unit) {
    val tc = LocalTruckColors.current
    editor.sourceFileName?.takeIf { it.isNotBlank() }?.let { name ->
        Text(
            text = name,
            style = MaterialTheme.typography.bodySmall,
            color = if (editor.fileAvailable) tc.AccentPrimary else tc.TextSecondary,
        )
    }
    if (editor.fileAvailable) {
        TlOutlinedButton(onClick = onOpen, enabled = !isSaving, modifier = Modifier.fillMaxWidth()) {
            Text(stringResource(R.string.paycheck_open_file))
        }
    }
    if (editor.showFileMissing) {
        Text(
            text = stringResource(R.string.paycheck_file_missing),
            style = MaterialTheme.typography.bodySmall,
            color = tc.TextSecondary,
        )
    }
    TlOutlinedButton(onClick = onAttach, enabled = !isSaving, modifier = Modifier.fillMaxWidth()) {
        Text(stringResource(R.string.paycheck_attach_file))
    }
    if (editor.attachFailed) {
        Text(
            text = stringResource(R.string.paycheck_attach_failed),
            color = tc.AccentExpense,
            style = MaterialTheme.typography.bodySmall,
        )
    }
    editor.actionErrorRes?.let { res ->
        Text(stringResource(res), color = tc.AccentExpense, style = MaterialTheme.typography.bodySmall)
    }
}

@Composable
private fun EditorButtons(isSaving: Boolean, controller: PaycheckEditorActions, onCancel: () -> Unit) {
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        TlTextButton(onClick = onCancel, enabled = !isSaving, modifier = Modifier.weight(1f)) {
            Text(stringResource(R.string.common_cancel))
        }
        TlButton(onClick = { controller.save() }, enabled = !isSaving, modifier = Modifier.weight(1f)) {
            Text(stringResource(R.string.common_save))
        }
    }
}
