package com.truckerload.presentation.screens.paycheck

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLocale
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.truckerload.R
import com.truckerload.domain.paycheck.PaycheckPeriod
import com.truckerload.domain.paycheck.PaycheckPeriodSelection
import com.truckerload.domain.paycheck.PaycheckSummary
import com.truckerload.presentation.components.TlTextButton
import com.truckerload.presentation.icons.AppIcons
import com.truckerload.presentation.theme.AppTypography
import com.truckerload.presentation.theme.BentoGlassCard
import com.truckerload.presentation.theme.LocalTruckColors
import com.truckerload.presentation.utils.MoneyFormat
import com.truckerload.utils.formatUsOrderWeekRange
import com.truckerload.utils.getWeekRange
import java.time.LocalDate
import java.time.format.DateTimeFormatter

/** YTD / Month / Quarter / Week / All. */
@Composable
fun PaycheckPeriodTabs(selected: PaycheckPeriod, onSelect: (PaycheckPeriod) -> Unit) {
    val tc = LocalTruckColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        PaycheckPeriod.entries.forEach { period ->
            FilterChip(
                selected = period == selected,
                onClick = { onSelect(period) },
                label = { Text(stringResource(periodTabLabel(period))) },
                colors = FilterChipDefaults.filterChipColors(
                    selectedContainerColor = tc.AccentPrimary,
                    selectedLabelColor = tc.OnAccent,
                    labelColor = tc.TextSecondary,
                ),
            )
        }
    }
}

private fun periodTabLabel(period: PaycheckPeriod): Int = when (period) {
    PaycheckPeriod.YTD -> R.string.paycheck_period_ytd
    PaycheckPeriod.MONTH -> R.string.paycheck_period_month
    PaycheckPeriod.QUARTER -> R.string.paycheck_period_quarter
    PaycheckPeriod.WEEK -> R.string.paycheck_period_week
    PaycheckPeriod.ALL -> R.string.paycheck_period_all
}

/** Title of the selected period, e.g. "December 2026", "Q4 2026", "Week 50 · Dec 6 – Dec 12". */
@Composable
fun paycheckPeriodTitle(selection: PaycheckPeriodSelection): String = when (selection.period) {
    PaycheckPeriod.YTD -> stringResource(R.string.paycheck_period_ytd_title, LocalDate.now().year)

    PaycheckPeriod.ALL -> stringResource(R.string.paycheck_period_all_title)

    PaycheckPeriod.MONTH -> {
        val locale = LocalLocale.current.platformLocale
        val monthName = selection.month.format(DateTimeFormatter.ofPattern("LLLL yyyy", locale))
        monthName.replaceFirstChar { it.titlecase(locale) }
    }

    PaycheckPeriod.QUARTER ->
        stringResource(R.string.paycheck_period_quarter_title, selection.quarter, selection.month.year)

    PaycheckPeriod.WEEK -> {
        val (start, end, _) = getWeekRange(selection.week.weekNumber, selection.week.year)
        stringResource(
            R.string.paycheck_period_week_title,
            selection.week.weekNumber,
            formatUsOrderWeekRange(start, end),
        )
    }
}

/** ‹ period › — only for Month, Quarter and Week. */
@Composable
fun PaycheckPeriodStepper(title: String, onPrevious: () -> Unit, onNext: () -> Unit, nextEnabled: Boolean) {
    val tc = LocalTruckColors.current
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(onClick = onPrevious) {
            Icon(AppIcons.ChevronLeft, stringResource(R.string.paycheck_period_previous), tint = tc.TextPrimary)
        }
        Text(
            text = title,
            style = MaterialTheme.typography.titleSmall,
            color = tc.TextPrimary,
            textAlign = TextAlign.Center,
            modifier = Modifier.weight(1f),
        )
        IconButton(onClick = onNext, enabled = nextEnabled) {
            Icon(
                AppIcons.ChevronRight,
                stringResource(R.string.paycheck_period_next),
                tint = if (nextEnabled) tc.TextPrimary else tc.TextSecondary.copy(alpha = 0.4f),
            )
        }
    }
}

/** Take-home for the period, with gross, deductions and net $/mi. */
@Composable
fun PaycheckHeroCard(title: String, summary: PaycheckSummary) {
    val tc = LocalTruckColors.current
    BentoGlassCard(modifier = Modifier.fillMaxWidth(), borderColor = tc.AccentPrimary.copy(alpha = 0.6f)) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = stringResource(R.string.paycheck_hero_take_home, title),
                    style = MaterialTheme.typography.bodyMedium,
                    color = tc.TextSecondary,
                    modifier = Modifier.weight(1f),
                )
                Text(
                    text = pluralStringResource(R.plurals.paycheck_count, summary.count, summary.count),
                    style = MaterialTheme.typography.labelMedium,
                    color = tc.AccentPrimary,
                )
            }
            Text(
                text = MoneyFormat.formatCurrency(summary.net, decimals = 2),
                style = AppTypography.HeroNumber,
                color = tc.AccentPrimary,
            )
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                HeroStat(
                    label = stringResource(R.string.paycheck_hero_gross),
                    value = summary.gross?.let { MoneyFormat.formatCurrency(it, decimals = 0) } ?: DASH,
                )
                HeroStat(
                    label = stringResource(R.string.paycheck_hero_deductions),
                    value = summary.deductions?.let { "−" + MoneyFormat.formatCurrency(it, decimals = 0) } ?: DASH,
                    valueColor = if (summary.deductions != null) tc.AccentExpense else tc.TextPrimary,
                )
                HeroStat(
                    label = stringResource(R.string.paycheck_hero_per_mile),
                    value = summary.netPerMile?.let { stringResource(R.string.paycheck_per_mile_value, it) } ?: DASH,
                )
            }
        }
    }
}

@Composable
private fun HeroStat(label: String, value: String, valueColor: androidx.compose.ui.graphics.Color? = null) {
    val tc = LocalTruckColors.current
    Column {
        Text(label, style = MaterialTheme.typography.labelSmall, color = tc.TextSecondary)
        Text(value, style = AppTypography.NumbersSmall, color = valueColor ?: tc.TextPrimary)
    }
}

/** Amber "Missing: Week N" banner with Add and Off duty. */
@Composable
fun PaycheckMissingWeekBanner(banner: PaycheckMissingBanner, onAdd: () -> Unit, onOffDuty: () -> Unit) {
    val tc = LocalTruckColors.current
    BentoGlassCard(modifier = Modifier.fillMaxWidth(), borderColor = tc.AccentWarning) {
        Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(
                    AppIcons.Warning,
                    contentDescription = null,
                    tint = tc.AccentWarning,
                    modifier = Modifier.size(20.dp),
                )
                Text(
                    text = stringResource(
                        R.string.paycheck_missing_week,
                        banner.week.weekNumber,
                        formatUsOrderWeekRange(banner.weekStartDate, banner.weekEndDate),
                    ),
                    style = MaterialTheme.typography.titleSmall,
                    color = tc.TextPrimary,
                )
            }
            val loads = banner.loads
            val detail = buildList {
                if (loads != null && loads.count > 0) {
                    add(
                        pluralStringResource(
                            R.plurals.paycheck_missing_loads,
                            loads.count,
                            loads.count,
                            MoneyFormat.formatCurrency(loads.gross, decimals = 0),
                        ),
                    )
                }
                if (banner.moreCount > 0) {
                    add(pluralStringResource(R.plurals.paycheck_missing_more, banner.moreCount, banner.moreCount))
                }
            }
            if (detail.isNotEmpty()) {
                Text(
                    text = detail.joinToString(" · "),
                    style = MaterialTheme.typography.bodySmall,
                    color = tc.TextSecondary,
                    modifier = Modifier.padding(start = 28.dp, top = 2.dp),
                )
            }
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                TlTextButton(onClick = onOffDuty) {
                    Text(stringResource(R.string.paycheck_missing_off_duty), color = tc.TextSecondary)
                }
                TlTextButton(onClick = onAdd) {
                    Text(stringResource(R.string.paycheck_missing_add), color = tc.AccentPrimary)
                }
            }
        }
    }
}

private const val DASH = "—"
