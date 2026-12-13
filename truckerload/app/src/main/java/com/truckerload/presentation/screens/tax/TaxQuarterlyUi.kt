@file:Suppress("ktlint", "MaxLineLength")

package com.truckerload.presentation.screens.tax

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.truckerload.R
import com.truckerload.domain.money.Money
import com.truckerload.domain.money.MoneyInput
import com.truckerload.domain.tax.QuarterPlan
import com.truckerload.domain.tax.QuarterStatus
import com.truckerload.domain.tax.QuarterlyMode
import com.truckerload.domain.tax.QuarterlyPlan
import com.truckerload.domain.tax.YearShifts
import com.truckerload.presentation.components.TlOutlinedButton
import com.truckerload.presentation.components.TlTextButton
import com.truckerload.presentation.components.formKeyboard
import com.truckerload.presentation.components.formKeyboardActions
import com.truckerload.presentation.theme.AppTextFieldDefaults
import com.truckerload.presentation.theme.BentoGlassCard
import com.truckerload.presentation.theme.FinanceCockpitColors
import com.truckerload.presentation.theme.LocalTruckColors
import java.time.LocalDate
import java.time.format.DateTimeFormatter

private val shortDate: DateTimeFormatter get() = DateTimeFormatter.ofPattern("MMM d")
private const val SAFE_HARBOR_PERCENT = 100
private const val SAFE_HARBOR_HIGH_AGI_PERCENT = 110

/** Quarterly 1040-ES plan: mode toggle, Q1–Q4 pills, next owed amount, "Record payment". */
@Composable
internal fun QuarterlyPlanCard(
    plan: QuarterlyPlan,
    onMode: (QuarterlyMode) -> Unit,
    onRecord: () -> Unit,
    onSetPrior: () -> Unit,
) {
    val tc = LocalTruckColors.current
    BentoGlassCard(
        modifier = Modifier.fillMaxWidth(),
        borderColor = FinanceCockpitColors.SalaryAccent.copy(alpha = 0.35f),
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(stringResource(R.string.tax_plan_title, plan.taxYear), style = MaterialTheme.typography.titleSmall, color = tc.TextPrimary)
            QuarterlyModeChips(plan.mode, onMode)
            when {
                plan.missingPriorYear -> {
                    Text(stringResource(R.string.tax_plan_missing_prior, plan.taxYear - 1), style = MaterialTheme.typography.bodySmall, color = tc.AccentPrimary)
                    TlTextButton(onClick = onSetPrior) { Text(stringResource(R.string.tax_plan_set_prior)) }
                }
                plan.notRequired -> Text(stringResource(R.string.tax_plan_not_required), style = MaterialTheme.typography.bodySmall, color = tc.TextSecondary)
                else -> QuarterlyPlanBody(plan)
            }
            if (plan.mode == QuarterlyMode.SAFE_HARBOR) {
                Text(stringResource(R.string.tax_plan_safe_hint, SAFE_HARBOR_PERCENT, SAFE_HARBOR_HIGH_AGI_PERCENT), style = MaterialTheme.typography.labelSmall, color = tc.TextLabel)
            }
            TlOutlinedButton(onClick = onRecord, modifier = Modifier.fillMaxWidth()) {
                Text(stringResource(R.string.tax_plan_record))
            }
        }
    }
}

@Composable
private fun QuarterlyModeChips(mode: QuarterlyMode, onMode: (QuarterlyMode) -> Unit) {
    Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        FilterChip(
            selected = mode == QuarterlyMode.ACTUAL_YTD,
            onClick = { onMode(QuarterlyMode.ACTUAL_YTD) },
            label = { Text(stringResource(R.string.tax_plan_mode_actual)) },
        )
        FilterChip(
            selected = mode == QuarterlyMode.SAFE_HARBOR,
            onClick = { onMode(QuarterlyMode.SAFE_HARBOR) },
            label = { Text(stringResource(R.string.tax_plan_mode_safe)) },
        )
    }
}

@Composable
private fun QuarterlyPlanBody(plan: QuarterlyPlan) {
    val tc = LocalTruckColors.current
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        plan.quarters.forEach { q -> QuarterPill(q, Modifier.weight(1f)) }
    }
    val next = plan.quarters.firstOrNull { it.status == QuarterStatus.PAST_DUE }
        ?: plan.quarters.firstOrNull { it.status == QuarterStatus.DUE }
    Text(
        if (next != null && next.owedCents > 0) {
            stringResource(R.string.tax_plan_next, next.quarter, money(next.owedCents), next.dueDate.format(shortDate))
        } else {
            stringResource(R.string.tax_plan_all_paid)
        },
        style = MaterialTheme.typography.bodyMedium,
        color = if (next?.status == QuarterStatus.PAST_DUE) tc.AccentExpense else tc.TextPrimary,
    )
    Text(
        stringResource(R.string.tax_plan_paid_of, money(plan.paidCents), money(plan.targetCents)),
        style = MaterialTheme.typography.bodySmall,
        color = tc.TextSecondary,
    )
}

@Composable
private fun QuarterPill(q: QuarterPlan, modifier: Modifier) {
    val tc = LocalTruckColors.current
    val (color, label) = when (q.status) {
        QuarterStatus.PAID -> tc.AccentProfit to R.string.tax_plan_status_paid
        QuarterStatus.DUE -> tc.AccentPrimary to R.string.tax_plan_status_due
        QuarterStatus.PAST_DUE -> tc.AccentExpense to R.string.tax_plan_status_past_due
        QuarterStatus.UPCOMING -> tc.TextLabel to R.string.tax_plan_status_upcoming
        QuarterStatus.NOT_REQUIRED -> tc.TextLabel to R.string.tax_plan_status_not_required
    }
    val shown = if (q.status == QuarterStatus.PAID) q.paidCents else q.owedCents
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(12.dp),
        color = color.copy(alpha = 0.12f),
        border = BorderStroke(1.dp, color.copy(alpha = 0.6f)),
    ) {
        Column(modifier = Modifier.padding(horizontal = 6.dp, vertical = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text("Q${q.quarter}", style = MaterialTheme.typography.labelLarge, color = tc.TextPrimary)
            Text(q.dueDate.format(shortDate), style = MaterialTheme.typography.labelSmall, color = tc.TextSecondary)
            Text(stringResource(label), style = MaterialTheme.typography.labelSmall, color = color, maxLines = 1)
            Text(money(shown), style = MaterialTheme.typography.labelSmall, color = tc.TextPrimary, maxLines = 1)
        }
    }
}

/** Cash-basis reconciliation under the Income card: paychecks that moved across the year boundary. */
@Composable
internal fun YearShiftNote(shifts: YearShifts, year: Int) {
    if (shifts.isEmpty) return
    val tc = LocalTruckColors.current
    if (shifts.movedOutCount > 0) {
        Text(
            stringResource(R.string.tax_shift_out, shifts.movedOutCount, money(shifts.movedOutCents), year),
            style = MaterialTheme.typography.labelSmall,
            color = tc.TextLabel,
        )
    }
    if (shifts.movedInCount > 0) {
        Text(
            stringResource(R.string.tax_shift_in, shifts.movedInCount, money(shifts.movedInCents), year),
            style = MaterialTheme.typography.labelSmall,
            color = tc.TextLabel,
        )
    }
}

/** Tax-profile section: quarterly mode and last year's tax for safe harbor. */
@Composable
internal fun QuarterlyProfileSection(
    taxYear: Int,
    mode: QuarterlyMode,
    priorYearTaxCents: Long?,
    priorYearHighAgi: Boolean,
    onMode: (QuarterlyMode) -> Unit,
    onPriorYear: (Long?, Boolean) -> Unit,
) {
    val tc = LocalTruckColors.current
    var priorText by remember(taxYear) { mutableStateOf(priorYearTaxCents?.let { MoneyInput.format(Money(it)) }.orEmpty()) }
    Text(
        stringResource(R.string.tax_profile_quarterly),
        style = MaterialTheme.typography.titleSmall,
        color = tc.TextPrimary,
        modifier = Modifier.padding(top = 12.dp),
    )
    ProfileRadioRow(stringResource(R.string.tax_plan_mode_actual), null, mode == QuarterlyMode.ACTUAL_YTD) { onMode(QuarterlyMode.ACTUAL_YTD) }
    ProfileRadioRow(stringResource(R.string.tax_plan_mode_safe), null, mode == QuarterlyMode.SAFE_HARBOR) { onMode(QuarterlyMode.SAFE_HARBOR) }
    OutlinedTextField(
        value = priorText,
        onValueChange = { raw ->
            priorText = raw
            val cents = MoneyInput.parse(raw)?.cents
            if (raw.isBlank() || cents != null) onPriorYear(cents, priorYearHighAgi)
        },
        label = { Text(stringResource(R.string.tax_profile_prior_tax, taxYear - 1)) },
        keyboardOptions = formKeyboard(KeyboardType.Decimal, done = true),
        keyboardActions = formKeyboardActions(),
        singleLine = true,
        modifier = Modifier.fillMaxWidth(),
        colors = AppTextFieldDefaults.outlined(),
    )
    ProfileCheckRow(
        label = stringResource(R.string.tax_profile_high_agi, taxYear - 1),
        checked = priorYearHighAgi,
        onCheckedChange = { onPriorYear(MoneyInput.parse(priorText)?.cents, it) },
    )
}

internal fun paymentDateOrNull(raw: String): LocalDate? =
    runCatching { LocalDate.parse(raw.trim()) }.getOrNull()?.takeUnless { it.isAfter(LocalDate.now()) }
