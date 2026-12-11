package com.truckerload.presentation.screens.add

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.truckerload.R
import com.truckerload.domain.money.Money
import com.truckerload.presentation.components.TlTextButton
import com.truckerload.presentation.theme.LocalTruckColors
import com.truckerload.presentation.utils.MoneyFormat

/**
 * Soft duplicate check: the week already has a paycheck. Add anyway keeps both, Replace
 * overwrites the latest one with this form, Cancel (or tapping outside) writes nothing.
 */
@Composable
internal fun PaycheckDuplicateDialog(
    prompt: PaycheckDuplicatePrompt,
    onAddAnyway: () -> Unit,
    onReplace: () -> Unit,
    onCancel: () -> Unit,
) {
    val tc = LocalTruckColors.current
    AlertDialog(
        onDismissRequest = onCancel,
        containerColor = tc.CardBackground,
        title = { Text(stringResource(R.string.paycheck_duplicate_title), color = tc.TextPrimary) },
        text = {
            Text(
                stringResource(
                    R.string.paycheck_duplicate_message,
                    prompt.weekLabel,
                    MoneyFormat.formatCurrency(prompt.existingNet),
                    MoneyFormat.formatCurrency(Money.fromDollars(prompt.newNet)),
                ),
                color = tc.TextSecondary,
            )
        },
        confirmButton = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.End,
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                TlTextButton(onClick = onAddAnyway) {
                    Text(stringResource(R.string.paycheck_duplicate_add_anyway), color = tc.AccentPrimary)
                }
                TlTextButton(onClick = onReplace) {
                    Text(stringResource(R.string.add_paycheck_replace_confirm), color = tc.AccentExpense)
                }
                TlTextButton(onClick = onCancel) { Text(stringResource(R.string.common_cancel)) }
            }
        },
    )
}
