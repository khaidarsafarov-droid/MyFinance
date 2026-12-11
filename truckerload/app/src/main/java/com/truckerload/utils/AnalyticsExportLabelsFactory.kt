package com.truckerload.utils

import android.content.Context
import com.truckerload.R
import com.truckerload.domain.model.analytics.AnalyticsFilter
import com.truckerload.domain.model.analytics.AnalyticsPeriod
import com.truckerload.presentation.units.stringForUnits
import java.text.DateFormatSymbols
import java.util.Locale

fun analyticsExportLabels(context: Context, filter: AnalyticsFilter, ownerName: String = ""): AnalyticsExportLabels =
    analyticsExportLabels(context, analyticsPeriodLabel(context, filter), ownerName)

/** Labels for a My numbers export whose period title is already formatted. */
@Suppress("MaxLineLength")
fun analyticsExportLabels(context: Context, periodLabel: String, ownerName: String = ""): AnalyticsExportLabels = AnalyticsExportLabels(
    appName = BrandConstants.DISPLAY_NAME,
    title = context.getString(R.string.analytics_title),
    period = periodLabel,
    periodLine = context.getString(R.string.analytics_share_period, periodLabel),
    summarySection = context.getString(R.string.analytics_share_summary_section),
    totalLoads = context.getString(R.string.analytics_total_loads),
    totalGross = context.getString(R.string.analytics_total_gross),
    totalMiles = context.stringForUnits(R.string.analytics_total_miles, R.string.analytics_total_miles_km),
    avgRpm = context.stringForUnits(R.string.analytics_avg_rpm, R.string.analytics_avg_rpm_km),
    avgPerLoad = context.getString(R.string.analytics_avg_per_load),
    bestWeek = context.getString(R.string.analytics_best_week),
    financeSection = context.getString(R.string.analytics_finance_title),
    paycheck = context.getString(R.string.analytics_finance_paycheck),
    diesel = context.getString(R.string.analytics_finance_diesel),
    gallons = context.stringForUnits(R.string.analytics_finance_gallons, R.string.analytics_finance_gallons_km),
    avgPrice = context.stringForUnits(R.string.analytics_finance_avg_price, R.string.analytics_finance_avg_price_km),
    savings = context.getString(R.string.analytics_share_savings),
    weeklySection = context.getString(R.string.analytics_weekly_revenue),
    weekColumn = context.getString(R.string.common_week),
    yearColumn = context.getString(R.string.common_year),
    amountColumn = context.getString(R.string.analytics_share_amount),
    milesColumn = context.stringForUnits(R.string.analytics_total_miles, R.string.analytics_total_miles_km),
    loadsColumn = context.getString(R.string.analytics_total_loads),
    routesSection = context.getString(R.string.analytics_top_routes),
    routeColumn = context.getString(R.string.analytics_share_route),
    rpmColumn = context.stringForUnits(R.string.analytics_avg_rpm, R.string.analytics_avg_rpm_km),
    dailySection = context.getString(R.string.analytics_daily_distribution),
    dayColumn = context.getString(R.string.analytics_share_day),
    empty = context.getString(R.string.analytics_chart_empty),
    ownerLabel = context.getString(R.string.analytics_share_owner),
    ownerName = ownerName.trim(),
    netSection = context.getString(R.string.numbers_export_net_section),
    netLabels = NetExportLabels(
        gross = context.getString(R.string.numbers_gross),
        penalties = context.getString(R.string.numbers_penalties),
        fuel = context.getString(R.string.numbers_fuel),
        other = context.getString(R.string.numbers_other),
        maintenance = context.getString(R.string.numbers_maintenance),
        net = context.getString(R.string.numbers_est_net),
        pending = context.getString(R.string.numbers_excl_pending_label),
        netPerMile = context.getString(R.string.numbers_kpi_net_per_mile),
        costPerMile = context.getString(R.string.numbers_kpi_cost_per_mile),
        fuelPerMile = context.getString(R.string.numbers_kpi_fuel_per_mile),
        mpg = context.getString(R.string.numbers_kpi_mpg),
    ),
)

fun analyticsPeriodLabel(context: Context, filter: AnalyticsFilter): String {
    val week = filter.weekNumber
    val weekYear = filter.weekYear
    if (week != null && weekYear != null) {
        return getWeekLabelShort(week, weekYear)
    }
    val month = filter.month
    val year = filter.year
    if (month != null && year != null) {
        return context.getString(
            R.string.analytics_period_month_of,
            monthLongLabel(month),
            year,
        )
    }
    if (year != null) {
        return year.toString()
    }
    return context.getString(
        when (filter.preset ?: AnalyticsPeriod.LAST_12_WEEKS) {
            AnalyticsPeriod.LAST_12_WEEKS -> R.string.analytics_period_12_weeks
            AnalyticsPeriod.LAST_6_MONTHS -> R.string.analytics_period_6_months
            AnalyticsPeriod.ALL_TIME -> R.string.analytics_period_all
        },
    )
}

private fun monthLongLabel(month: Int): String {
    val long = DateFormatSymbols(Locale.getDefault())
        .months
        .getOrNull((month - 1).coerceIn(0, 11))
        .orEmpty()
    return long.replaceFirstChar {
        if (it.isLowerCase()) it.titlecase(Locale.getDefault()) else it.toString()
    }
}
