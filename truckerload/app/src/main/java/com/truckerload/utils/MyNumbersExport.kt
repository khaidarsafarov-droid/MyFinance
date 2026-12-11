package com.truckerload.utils

import com.truckerload.data.repository.AnalyticsDashboard
import com.truckerload.domain.analytics.RouteDisplayHelper
import com.truckerload.domain.finance.MyNumbersView
import com.truckerload.domain.model.Load
import com.truckerload.domain.model.analytics.AnalyticsSummary
import com.truckerload.domain.model.analytics.DailyData
import com.truckerload.domain.model.analytics.PeriodFinance
import com.truckerload.domain.model.analytics.WeekData
import java.time.format.TextStyle
import java.util.Locale

/** [MyNumbersView] -> the existing txt/CSV export model, plus the net lines and KPIs. */
object MyNumbersExport {
    private const val CENTS = 100.0
    private const val ROUTES = 5

    fun dashboard(view: MyNumbersView, loads: List<Load>): AnalyticsDashboard {
        val inWindow = loads.filter { load ->
            view.buckets.any { b -> load.id in b.loadIds }
        }
        val weeks = view.buckets.map { b ->
            WeekData(
                weekNumber = b.bucket.weekStart.get(java.time.temporal.IsoFields.WEEK_OF_WEEK_BASED_YEAR),
                year = b.bucket.weekStart.year,
                label = bucketLabel(b.bucket.from, b.bucket.to),
                gross = b.grossCents / CENTS,
                miles = inWindow.filter { it.id in b.loadIds }.sumOf { it.drivenMiles },
                loadCount = b.loadIds.size,
            )
        }
        val t = view.totals
        val best = view.bestBucket?.let { b -> weeks.getOrNull(view.buckets.indexOf(b)) }
        return AnalyticsDashboard(
            weeks = weeks,
            routes = RouteDisplayHelper.topRoutes(inWindow, ROUTES),
            daily = view.weekdays.map { d ->
                DailyData(
                    dayLabel = d.day.getDisplayName(TextStyle.SHORT, Locale.getDefault()),
                    dayOfWeek = d.day.value % 7,
                    gross = d.totalCents / CENTS,
                    loadCount = d.loadCount,
                )
            },
            summary = AnalyticsSummary(
                totalLoads = t.loadCount,
                totalGross = t.grossCents / CENTS,
                totalMiles = t.miles,
                avgRpm = (view.kpis.grossPerMileCents ?: 0L) / CENTS,
                avgGrossPerLoad = (view.kpis.avgPerLoadCents ?: 0L) / CENTS,
                bestWeek = best,
            ),
            finance = PeriodFinance(paycheckTotal = t.paychecksNetCents / CENTS, dieselTotal = t.fuelCents / CENTS),
            net = t,
            kpis = view.kpis,
        )
    }

    fun bucketLabel(from: java.time.LocalDate, to: java.time.LocalDate): String {
        val fmt = java.time.format.DateTimeFormatter.ofPattern("MMM d", Locale.getDefault())
        return if (from == to) from.format(fmt) else "${from.format(fmt)}–${to.format(fmt)}"
    }
}
