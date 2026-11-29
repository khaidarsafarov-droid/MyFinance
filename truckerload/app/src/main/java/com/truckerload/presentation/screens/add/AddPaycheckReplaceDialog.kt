package com.truckerload.presentation.screens.add

import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.truckerload.R
import com.truckerload.domain.money.Money
import com.truckerload.presentation.components.TlTextButton
import com.truckerload.presentation.theme.LocalTruckColors
import com.truckerload.presentation.utils.MoneyFormat

/**
 * One paycheck per week: saving into a week that already has one asks first (audit G3-13).
 * Cancel or tapping outside writes nothing.
 */
@Composable
internal fun PaycheckReplaceDialog(prompt: PaycheckReplacePrompt, onReplace: () -> Unit, onCancel: () -> Unit) {
    val tc = LocalTruckColors.current
    AlertDialog(
        onDismissRequest = onCancel,
        containerColor = tc.CardBackground,
        title = { Text(stringResource(R.string.add_paycheck_replace_title), color = tc.TextPrimary) },
        text = {
            Text(
                stringResource(
                    R.string.add_paycheck_replace_message,
                    prompt.weekLabel,
                    MoneyFormat.formatCurrency(prompt.existingNet),
                    MoneyFormat.formatCurrency(Money.fromDollars(prompt.newNet)),
                ),
                color = tc.TextSecondary,
            )
        },
        confirmButton = {
            TlTextButton(onClick = onReplace) {
                Text(stringResource(R.string.add_paycheck_replace_confirm), color = tc.AccentExpense)
            }
        },
        dismissButton = {
            TlTextButton(onClick = onCancel) { Text(stringResource(R.string.common_cancel)) }
        },
    )
}
