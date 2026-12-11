package com.truckerload.presentation.screens.paycheck

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.truckerload.R
import com.truckerload.domain.paycheck.PaycheckDetailFields
import com.truckerload.presentation.components.errorSupport
import com.truckerload.presentation.components.formKeyboard
import com.truckerload.presentation.theme.AppTextFieldDefaults
import com.truckerload.presentation.theme.UiDimens

/**
 * Optional statement fields shared by the add screen and the edit sheet: gross, deductions,
 * miles, company and notes. The same fields exist on iOS.
 */
@Composable
fun PaycheckDetailInputs(
    details: PaycheckDetailFields,
    error: PaycheckDetailFields.Field?,
    onChange: ((PaycheckDetailFields) -> PaycheckDetailFields) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            PaycheckField(
                value = details.gross,
                label = stringResource(R.string.paycheck_field_gross),
                keyboard = KeyboardType.Decimal,
                isError = error == PaycheckDetailFields.Field.GROSS,
                onValueChange = { v -> onChange { it.copy(gross = v) } },
                modifier = Modifier.weight(1f),
            )
            PaycheckField(
                value = details.deductions,
                label = stringResource(R.string.paycheck_field_deductions),
                keyboard = KeyboardType.Decimal,
                isError = error == PaycheckDetailFields.Field.DEDUCTIONS,
                onValueChange = { v -> onChange { it.copy(deductions = v) } },
                modifier = Modifier.weight(1f),
            )
        }
        PaycheckField(
            value = details.miles,
            label = stringResource(R.string.paycheck_field_miles),
            keyboard = KeyboardType.Decimal,
            isError = error == PaycheckDetailFields.Field.MILES,
            onValueChange = { v -> onChange { it.copy(miles = v) } },
            modifier = Modifier.fillMaxWidth(),
        )
        PaycheckField(
            value = details.company,
            label = stringResource(R.string.paycheck_field_company),
            keyboard = KeyboardType.Text,
            isError = false,
            onValueChange = { v -> onChange { it.copy(company = v) } },
            modifier = Modifier.fillMaxWidth(),
        )
        PaycheckField(
            value = details.notes,
            label = stringResource(R.string.paycheck_field_notes),
            keyboard = KeyboardType.Text,
            isError = false,
            singleLine = false,
            onValueChange = { v -> onChange { it.copy(notes = v) } },
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

@Composable
private fun PaycheckField(
    value: String,
    label: String,
    keyboard: KeyboardType,
    isError: Boolean,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    singleLine: Boolean = true,
) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        label = { Text(label) },
        modifier = modifier.defaultMinSize(minHeight = UiDimens.InputMinHeight),
        singleLine = singleLine,
        minLines = if (singleLine) 1 else 2,
        shape = RoundedCornerShape(14.dp),
        isError = isError,
        supportingText = errorSupport(if (isError) R.string.paycheck_field_invalid_number else null),
        keyboardOptions = formKeyboard(keyboard),
        colors = AppTextFieldDefaults.outlined(),
    )
}
