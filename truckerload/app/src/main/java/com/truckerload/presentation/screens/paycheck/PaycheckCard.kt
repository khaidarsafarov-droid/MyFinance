package com.truckerload.presentation.screens.paycheck

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.truckerload.R
import com.truckerload.domain.model.Paycheck
import com.truckerload.domain.paycheck.PaycheckLoadCheck
import com.truckerload.domain.paycheck.PaycheckMath
import com.truckerload.presentation.icons.AppIcons
import com.truckerload.presentation.theme.AppTypography
import com.truckerload.presentation.theme.BentoGlassCard
import com.truckerload.presentation.theme.LocalTruckColors
import com.truckerload.presentation.utils.MoneyFormat
import com.truckerload.utils.formatDateForDisplay
import com.truckerload.utils.formatUsOrderWeekRange

/** W50 · week range · net / company · paid date · loads badge / gross · deductions · miles · $/mi / file. */
@Composable
fun PaycheckCard(row: PaycheckRow, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val tc = LocalTruckColors.current
    val paycheck = row.paycheck
    BentoGlassCard(
        modifier = modifier
            .fillMaxWidth()
            .minimumInteractiveComponentSize()
            .clickable(role = Role.Button, onClick = onClick),
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            CardTitleRow(paycheck)
            CardSubtitleRow(row)
            statLine(paycheck)?.let { line ->
                Text(
                    text = line,
                    style = MaterialTheme.typography.bodySmall,
                    color = tc.TextPrimary,
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(tc.SurfaceSecondary, RoundedCornerShape(8.dp))
                        .padding(horizontal = 8.dp, vertical = 4.dp),
                )
            }
            paycheck.sourceFileName?.takeIf { it.isNotBlank() }?.let { name ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = name,
                        style = MaterialTheme.typography.bodySmall,
                        color = tc.AccentPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    Icon(AppIcons.ChevronRight, contentDescription = null, tint = tc.TextSecondary)
                }
            }
        }
    }
}

@Composable
private fun CardTitleRow(paycheck: Paycheck) {
    val tc = LocalTruckColors.current
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            text = stringResource(R.string.paycheck_week_badge, paycheck.weekNumber),
            style = MaterialTheme.typography.labelMedium,
            color = tc.OnAccent,
            modifier = Modifier
                .background(tc.AccentPrimary, RoundedCornerShape(6.dp))
                .padding(horizontal = 6.dp, vertical = 2.dp),
        )
        Text(
            text = paycheckWeekTitle(paycheck),
            style = MaterialTheme.typography.titleSmall,
            color = tc.TextPrimary,
            modifier = Modifier.weight(1f),
        )
        Text(
            text = MoneyFormat.formatCurrency(paycheck.netAmount, decimals = 2),
            style = AppTypography.NumbersSmall,
            color = tc.TextPrimary,
        )
    }
}

@Composable
private fun CardSubtitleRow(row: PaycheckRow) {
    val tc = LocalTruckColors.current
    val paycheck = row.paycheck
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(
            text = listOfNotNull(
                paycheck.company?.takeIf { it.isNotBlank() },
                stringResource(R.string.paycheck_paid_on, formatDateForDisplay(paycheck.payDateMillis)),
            ).joinToString(" · "),
            style = MaterialTheme.typography.bodySmall,
            color = tc.TextSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        row.loadCheck?.let { LoadCheckBadge(it) }
    }
}

@Composable
fun paycheckWeekTitle(paycheck: Paycheck): String {
    val fallback = stringResource(R.string.paycheck_week_fallback, paycheck.weekNumber, paycheck.year)
    val range = formatUsOrderWeekRange(paycheck.weekStartDate, paycheck.weekEndDate)
    return range.ifBlank { paycheck.weekLabel.ifBlank { fallback } }
}

/** "Gross $5,320 · Ded −$1,139 · 2,640 mi · $1.58/mi"; null when the paycheck has none of them. */
@Composable
private fun statLine(paycheck: Paycheck): String? {
    val parts = buildList {
        paycheck.grossAmount?.let {
            add(stringResource(R.string.paycheck_gross_line, MoneyFormat.formatCurrency(it, decimals = 0)))
        }
        PaycheckMath.deductions(paycheck)?.let {
            add(stringResource(R.string.paycheck_deductions_short, MoneyFormat.formatCurrency(it, decimals = 0)))
        }
        paycheck.miles?.let { add(stringResource(R.string.paycheck_miles_value, MoneyFormat.formatNumber(it))) }
        PaycheckMath.netPerMile(paycheck)?.let { add(stringResource(R.string.paycheck_per_mile_value, it)) }
    }
    return parts.takeIf { it.isNotEmpty() }?.joinToString(" · ")
}

/** Green "Matches loads", amber "−$290 vs loads", or a neutral load count when there is no gross. */
@Composable
fun LoadCheckBadge(check: PaycheckLoadCheck) {
    val tc = LocalTruckColors.current
    val (text, color) = when (check.status) {
        PaycheckLoadCheck.Status.MATCHES -> stringResource(R.string.paycheck_loads_match) to tc.Success

        PaycheckLoadCheck.Status.ABOVE, PaycheckLoadCheck.Status.BELOW -> {
            val diff = check.difference ?: return
            val sign = if (diff.cents > 0) "+" else "−"
            val amount = MoneyFormat.formatCurrency(com.truckerload.domain.money.Money(kotlin.math.abs(diff.cents)), 0)
            stringResource(R.string.paycheck_loads_diff, sign + amount) to tc.AccentWarning
        }

        PaycheckLoadCheck.Status.NO_GROSS ->
            pluralStringResource(R.plurals.paycheck_loads_count, check.loadCount, check.loadCount) to tc.TextSecondary
    }
    Text(
        text = text,
        style = MaterialTheme.typography.labelSmall,
        color = color,
        modifier = Modifier
            .background(color.copy(alpha = 0.14f), RoundedCornerShape(10.dp))
            .padding(horizontal = 8.dp, vertical = 3.dp),
    )
}
