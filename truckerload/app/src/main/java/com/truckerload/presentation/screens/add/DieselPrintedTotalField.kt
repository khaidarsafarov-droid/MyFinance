package com.truckerload.presentation.screens.add

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.truckerload.R
import com.truckerload.domain.money.Money
import com.truckerload.presentation.components.formKeyboard
import com.truckerload.presentation.components.formKeyboardActions
import com.truckerload.presentation.theme.AppTextFieldDefaults
import com.truckerload.presentation.theme.LocalTruckColors
import com.truckerload.presentation.theme.UiDimens
import com.truckerload.presentation.utils.MoneyFormat
import kotlin.math.abs

/**
 * The receipt's printed total. A scan fills it; when present it is the stored amount, so a
 * 1-cent pump rounding ($438.02 printed vs $438.01 calculated) never changes the books.
 */
@Composable
internal fun DieselPrintedTotalField(uiState: AddDieselUiState, onChange: (String) -> Unit) {
    val tc = LocalTruckColors.current
    val invalid = DieselReceiptScan.printedTotalInvalid(uiState.printedTotalText)
    Column {
        OutlinedTextField(
            value = uiState.printedTotalText,
            onValueChange = onChange,
            label = { Text(stringResource(R.string.add_diesel_printed_total)) },
            placeholder = { Text(stringResource(R.string.add_diesel_printed_total_hint)) },
            modifier = Modifier
                .fillMaxWidth()
                .defaultMinSize(minHeight = UiDimens.InputMinHeight)
                .testTag("diesel_printed_total"),
            shape = RoundedCornerShape(14.dp),
            keyboardOptions = formKeyboard(KeyboardType.Decimal, done = true),
            keyboardActions = formKeyboardActions(),
            isError = invalid,
            colors = AppTextFieldDefaults.outlined(),
            singleLine = true,
        )
        val delta = uiState.printedDeltaCents
        if (!invalid && delta != null && delta != 0L) {
            Text(
                text = stringResource(
                    R.string.add_diesel_printed_delta,
                    MoneyFormat.formatCurrency(Money.fromCents(abs(delta))),
                ),
                style = MaterialTheme.typography.bodySmall,
                color = tc.AccentWarning,
                modifier = Modifier.testTag("diesel_printed_delta"),
            )
        }
    }
}
