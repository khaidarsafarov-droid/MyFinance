package com.truckerload.presentation.screens.paycheck

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.truckerload.R
import com.truckerload.domain.model.Paycheck
import com.truckerload.domain.paycheck.PaycheckDates
import com.truckerload.domain.paycheck.PaycheckLoadCheck
import com.truckerload.domain.paycheck.PaycheckMath
import com.truckerload.presentation.components.TlButton
import com.truckerload.presentation.components.TlOutlinedButton
import com.truckerload.presentation.components.TlTextButton
import com.truckerload.presentation.motion.DepthModalBottomSheet
import com.truckerload.presentation.theme.AppTypography
import com.truckerload.presentation.theme.LocalTruckColors
import com.truckerload.presentation.utils.MoneyFormat
import com.truckerload.utils.formatDateForDisplay
import com.truckerload.utils.formatIsoDateForDisplay

/** Read-only view of one paycheck: every field, the loads check, the file, Edit and Delete. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PaycheckDetailSheet(
    row: PaycheckRow,
    fileAvailable: Boolean,
    onDismiss: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    onOpenFile: () -> Unit,
) {
    val tc = LocalTruckColors.current
    DepthModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = tc.CardBackground,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            DetailFields(row.paycheck)
            row.loadCheck?.let { DetailLoadCheck(it) }
            DetailFile(row.paycheck, fileAvailable, onOpenFile)
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TlTextButton(onClick = onDelete, modifier = Modifier.weight(1f)) {
                    Text(stringResource(R.string.common_delete), color = tc.AccentExpense)
                }
                TlButton(onClick = onEdit, modifier = Modifier.weight(1f)) {
                    Text(stringResource(R.string.paycheck_edit_action))
                }
            }
        }
    }
}

@Composable
private fun DetailFields(p: Paycheck) {
    val tc = LocalTruckColors.current
    Text(
        text = stringResource(R.string.paycheck_edit_week, p.weekNumber, paycheckWeekTitle(p)),
        style = MaterialTheme.typography.titleMedium,
        color = tc.TextPrimary,
    )
    Text(
        text = stringResource(R.string.paycheck_net_amount),
        style = MaterialTheme.typography.labelMedium,
        color = tc.TextSecondary,
    )
    Text(
        text = MoneyFormat.formatCurrency(p.netAmount, decimals = 2),
        style = AppTypography.HeroNumber,
        color = tc.AccentPrimary,
    )
    HorizontalDivider(color = tc.Divider)
    DetailLine(stringResource(R.string.paycheck_field_gross), p.grossAmount?.let { MoneyFormat.formatCurrency(it, 2) })
    DetailLine(
        stringResource(R.string.paycheck_field_deductions),
        PaycheckMath.deductions(p)?.let { "−" + MoneyFormat.formatCurrency(it, 2) },
    )
    DetailLine(stringResource(R.string.paycheck_field_miles), p.miles?.let { MoneyFormat.formatNumber(it) })
    DetailLine(
        stringResource(R.string.paycheck_hero_per_mile),
        PaycheckMath.netPerMile(p)?.let { stringResource(R.string.paycheck_per_mile_value, it) },
    )
    DetailLine(stringResource(R.string.paycheck_pay_date), formatDateForDisplay(p.payDateMillis))
    DetailLine(
        stringResource(R.string.paycheck_settlement_date),
        PaycheckDates.settlementIso(p.settlementDate)?.let(::formatIsoDateForDisplay),
    )
    DetailLine(stringResource(R.string.paycheck_field_company), p.company)
    DetailLine(stringResource(R.string.paycheck_driver), p.driverName)
    DetailLine(stringResource(R.string.paycheck_field_notes), p.notes)
}

@Composable
private fun DetailLoadCheck(check: PaycheckLoadCheck) {
    val tc = LocalTruckColors.current
    HorizontalDivider(color = tc.Divider)
    Text(
        text = stringResource(R.string.paycheck_loads_check),
        style = MaterialTheme.typography.titleSmall,
        color = tc.TextPrimary,
    )
    Text(
        text = pluralStringResource(
            R.plurals.paycheck_missing_loads,
            check.loadCount,
            check.loadCount,
            MoneyFormat.formatCurrency(check.loadsGross, decimals = 2),
        ),
        style = MaterialTheme.typography.bodyMedium,
        color = tc.TextSecondary,
    )
    LoadCheckBadge(check)
    if (check.difference == null) {
        Text(
            stringResource(R.string.paycheck_loads_need_gross),
            style = MaterialTheme.typography.bodySmall,
            color = tc.TextSecondary,
        )
    }
}

@Composable
private fun DetailFile(p: Paycheck, fileAvailable: Boolean, onOpenFile: () -> Unit) {
    val tc = LocalTruckColors.current
    val name = p.sourceFileName?.takeIf { it.isNotBlank() } ?: return
    HorizontalDivider(color = tc.Divider)
    Text(name, style = MaterialTheme.typography.bodyMedium, color = tc.AccentPrimary)
    if (fileAvailable) {
        TlOutlinedButton(onClick = onOpenFile, modifier = Modifier.fillMaxWidth()) {
            Text(stringResource(R.string.paycheck_open_file))
        }
    } else {
        Text(
            stringResource(R.string.paycheck_file_missing),
            style = MaterialTheme.typography.bodySmall,
            color = tc.TextSecondary,
        )
    }
}

@Composable
private fun DetailLine(label: String, value: String?) {
    val text = value?.takeIf { it.isNotBlank() } ?: return
    val tc = LocalTruckColors.current
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, style = MaterialTheme.typography.bodyMedium, color = tc.TextSecondary)
        Text(
            text,
            style = MaterialTheme.typography.bodyMedium,
            color = tc.TextPrimary,
            modifier = Modifier.padding(start = 12.dp),
        )
    }
}
