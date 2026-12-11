@file:Suppress("MaxLineLength")

package com.truckerload.presentation.screens.analytics

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.truckerload.R
import com.truckerload.domain.finance.MyNumbersView
import com.truckerload.domain.finance.PeriodKind
import com.truckerload.domain.units.DisplayUnits
import com.truckerload.presentation.components.BentoGrid
import com.truckerload.presentation.components.BentoItem
import com.truckerload.presentation.theme.AppTypography
import com.truckerload.presentation.theme.BentoGlassCard
import com.truckerload.presentation.theme.LocalTruckColors
import com.truckerload.presentation.utils.MoneyFormat
import java.util.Locale
import kotlin.math.abs

private const val CENTS = 100.0
private const val TENTHS = 10.0
private const val LOW_PER_MILE_CENTS = 200L
private const val HIGH_PER_MILE_CENTS = 250L
private const val BORDER_ALPHA = 0.45f
private const val PILL_ALPHA = 0.18f
private const val DASH = "—"

internal fun centsText(cents: Long, decimals: Int = 0): String = MoneyFormat.formatCurrency(cents / CENTS, decimals)

internal fun perMileText(cents: Long?): String = cents?.let { String.format(Locale.US, "$%.2f", it / CENTS) } ?: DASH

/** $/mi colors: below $2.00 coral, $2.00–2.50 gold, above $2.50 mint. */
@Composable
internal fun perMileColor(cents: Long?): Color {
    val tc = LocalTruckColors.current
    return when {
        cents == null -> tc.TextSecondary
        cents < LOW_PER_MILE_CENTS -> tc.AccentExpense
        cents <= HIGH_PER_MILE_CENTS -> tc.TextGold
        else -> tc.Success
    }
}

/** Est. Operating Net hero with the cost breakdown and delta vs the prior period. */
@Composable
fun MyNumbersHero(view: MyNumbersView) {
    val tc = LocalTruckColors.current
    val t = view.totals
    BentoGlassCard(modifier = Modifier.fillMaxWidth(), borderColor = tc.AccentPrimary.copy(alpha = BORDER_ALPHA)) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            if (!view.showNet) {
                Text(stringResource(R.string.numbers_gross), style = MaterialTheme.typography.bodyMedium, color = tc.TextSecondary)
                Text(centsText(t.grossCents), style = AppTypography.NumbersLarge, color = tc.TextGold)
                Text(stringResource(R.string.numbers_net_hint), style = MaterialTheme.typography.bodySmall, color = tc.TextSecondary)
                return@Column
            }
            Text(stringResource(R.string.numbers_est_net), style = MaterialTheme.typography.bodyMedium, color = tc.TextSecondary)
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = centsText(t.estOperatingNetCents),
                    style = AppTypography.NumbersLarge,
                    color = if (t.estOperatingNetCents < 0L) tc.AccentExpense else tc.TextGold,
                )
                view.deltaTenthsPercent?.let { DeltaPill(it) }
            }
            BreakdownLine(stringResource(R.string.numbers_gross), t.grossCents, sign = "")
            if (t.penaltiesCents != 0L) BreakdownLine(stringResource(R.string.numbers_penalties), t.penaltiesCents, sign = "−")
            BreakdownLine(stringResource(R.string.numbers_fuel), t.fuelCents, sign = "−")
            BreakdownLine(stringResource(R.string.numbers_other), t.otherExpensesCents, sign = "−")
            BreakdownLine(stringResource(R.string.numbers_maintenance), t.maintenanceCents, sign = "−")
            if (t.pendingExcludedCents > 0L) {
                Text(
                    stringResource(R.string.numbers_excl_pending, centsText(t.pendingExcludedCents, decimals = 2)),
                    style = MaterialTheme.typography.bodySmall,
                    color = tc.AccentWarning,
                )
            }
            Text(stringResource(R.string.numbers_net_disclaimer), style = MaterialTheme.typography.labelSmall, color = tc.TextSecondary)
        }
    }
}

@Composable
private fun BreakdownLine(label: String, cents: Long, sign: String) {
    val tc = LocalTruckColors.current
    Row(modifier = Modifier.fillMaxWidth()) {
        Text(label, style = MaterialTheme.typography.bodySmall, color = tc.TextSecondary, modifier = Modifier.weight(1f))
        Text("$sign${centsText(cents)}", style = MaterialTheme.typography.bodySmall, color = tc.TextPrimary)
    }
}

@Composable
private fun DeltaPill(tenths: Long) {
    val tc = LocalTruckColors.current
    val color = if (tenths < 0L) tc.AccentExpense else tc.Success
    val arrow = if (tenths < 0L) "▼" else "▲"
    Surface(shape = RoundedCornerShape(PILL_PERCENT), color = color.copy(alpha = PILL_ALPHA)) {
        Text(
            text = stringResource(R.string.numbers_delta_vs_prior, "$arrow ${String.format(Locale.US, "%.1f", abs(tenths) / TENTHS)}%"),
            style = MaterialTheme.typography.labelMedium,
            color = color,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
        )
    }
}

/** KPI grid: loads, miles, gross/mi, MPG, fuel/mi, cost/mi, net/mi, avg per load, best week. */
@Composable
fun MyNumbersKpiGrid(view: MyNumbersView) {
    val tc = LocalTruckColors.current
    val t = view.totals
    val k = view.kpis
    val metric = DisplayUnits.isMetric
    BentoGrid(
        items = listOf(
            BentoItem(t.loadCount.toString(), stringResource(R.string.analytics_total_loads), tc.AccentPrimary),
            BentoItem(
                MoneyFormat.formatDistanceNumber(t.miles),
                stringResource(if (metric) R.string.analytics_total_miles_km else R.string.analytics_total_miles),
                tc.AccentInfo,
            ),
            BentoItem(
                perMileText(k.grossPerMileCents),
                stringResource(R.string.numbers_kpi_gross_per_mile),
                perMileColor(k.grossPerMileCents),
                highlight = true,
            ),
            BentoItem(
                k.mpgTenths?.let {
                    String.format(Locale.US, "%.1f", it / TENTHS)
                } ?: DASH,
                stringResource(R.string.numbers_kpi_mpg),
                tc.AccentInfo,
            ),
            BentoItem(perMileText(k.fuelPerMileCents), stringResource(R.string.numbers_kpi_fuel_per_mile), tc.AccentWarning),
            BentoItem(perMileText(k.costPerMileCents), stringResource(R.string.numbers_kpi_cost_per_mile), tc.AccentExpense),
            BentoItem(perMileText(k.netPerMileCents), stringResource(R.string.numbers_kpi_net_per_mile), perMileColor(k.netPerMileCents)),
            BentoItem(k.avgPerLoadCents?.let { centsText(it) } ?: DASH, stringResource(R.string.analytics_avg_per_load), tc.AccentWarning),
            BentoItem(
                k.bestWeekGrossCents?.let { centsText(it) } ?: DASH,
                stringResource(if (view.kind == PeriodKind.WEEK) R.string.numbers_best_day else R.string.analytics_best_week),
                tc.Success,
            ),
        ),
    )
}

/** Paychecks are what the company paid: shown for comparison, never subtracted. */
@Composable
fun MyNumbersPaychecksCard(view: MyNumbersView) {
    val tc = LocalTruckColors.current
    val t = view.totals
    BentoGlassCard(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                stringResource(R.string.numbers_paychecks_title),
                style = MaterialTheme.typography.titleMedium,
                color = tc.TextPrimary,
                fontWeight = FontWeight.SemiBold,
            )
            if (t.paycheckCount == 0) {
                Text(stringResource(R.string.numbers_paychecks_none), style = MaterialTheme.typography.bodySmall, color = tc.TextSecondary)
            } else {
                Text(centsText(t.paychecksNetCents, decimals = 2), style = AppTypography.NumbersMetric, color = tc.TextGold)
                Text(
                    pluralStringResource(R.plurals.numbers_paychecks_count, t.paycheckCount, t.paycheckCount),
                    style = MaterialTheme.typography.bodySmall,
                    color = tc.TextSecondary,
                )
            }
            Text(stringResource(R.string.numbers_paychecks_hint), style = MaterialTheme.typography.labelSmall, color = tc.TextSecondary)
        }
    }
}

/** One card instead of empty charts. */
@Composable
fun MyNumbersEmptyCard() {
    val tc = LocalTruckColors.current
    BentoGlassCard(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(
                stringResource(R.string.numbers_empty_title),
                style = MaterialTheme.typography.titleMedium,
                color = tc.TextPrimary,
                fontWeight = FontWeight.SemiBold,
            )
            Text(stringResource(R.string.numbers_empty_body), style = MaterialTheme.typography.bodyMedium, color = tc.TextSecondary)
        }
    }
}

private const val PILL_PERCENT = 50
