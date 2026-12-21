@file:Suppress("MagicNumber")

package com.truckerload.utils.pdf

import com.truckerload.data.repository.AnalyticsDashboard
import com.truckerload.domain.units.MeasurementUnits
import com.truckerload.presentation.utils.MoneyFormat
import com.truckerload.utils.AnalyticsExportLabels
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

/** Maps My Numbers / Analytics dashboard data to a structured [PdfReportSpec]. */
object AnalyticsPdfMapper {

    private const val CENTS = 100.0
    private const val TENTHS = 10.0
    private const val DASH = "—"
    private val dateFmt: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyy-MM-dd", Locale.US)

    fun build(
        dashboard: AnalyticsDashboard,
        labels: AnalyticsExportLabels,
        generatedDate: String = LocalDate.now().format(dateFmt),
    ): PdfReportSpec {
        val summary = dashboard.summary
        val owner = labels.ownerName.trim()
        val metadata = buildList {
            add(PdfMetaRow(labels.period, labels.periodLine))
            if (owner.isNotEmpty()) {
                add(PdfMetaRow(labels.ownerLabel, owner))
            }
        }
        val kpis = listOf(
            PdfKpi(labels.totalLoads, summary.totalLoads.toString()),
            PdfKpi(labels.totalGross, MoneyFormat.formatCurrency(summary.totalGross)),
            PdfKpi(labels.totalMiles, MoneyFormat.formatMiles(summary.totalMiles)),
            PdfKpi(labels.avgRpm, MoneyFormat.formatRpm(summary.avgRpm)),
        )
        val sections = buildList {
            add(summarySection(dashboard, labels))
            netSection(dashboard, labels)?.let { add(it) }
            add(financeSection(dashboard, labels))
            add(weeklyTable(dashboard, labels))
            add(routesTable(dashboard, labels))
            add(dailyTable(dashboard, labels))
        }
        return PdfReportSpec(
            title = labels.title,
            subtitle = labels.periodLine,
            generatedAt = generatedDate,
            metadata = metadata,
            kpiCards = kpis,
            sections = sections,
        )
    }

    private fun summarySection(
        dashboard: AnalyticsDashboard,
        labels: AnalyticsExportLabels,
    ): PdfSection.KeyValue {
        val s = dashboard.summary
        val rows = buildList {
            add(PdfMetaRow(labels.avgPerLoad, MoneyFormat.formatCurrency(s.avgGrossPerLoad)))
            s.bestWeek?.let { best ->
                add(PdfMetaRow(labels.bestWeek, "${MoneyFormat.formatCurrency(best.gross)} (${best.label})"))
            }
        }
        return PdfSection.KeyValue(title = labels.summarySection, rows = rows)
    }

    private fun netSection(
        dashboard: AnalyticsDashboard,
        labels: AnalyticsExportLabels,
    ): PdfSection.KeyValue? {
        val t = dashboard.net ?: return null
        val k = dashboard.kpis
        val n = labels.netLabels
        fun money(cents: Long?): String = cents?.let { MoneyFormat.formatCurrency(it / CENTS, 2) } ?: DASH
        val rows = buildList {
            add(PdfMetaRow(n.gross, money(t.grossCents)))
            add(PdfMetaRow(n.penalties, money(t.penaltiesCents)))
            add(PdfMetaRow(n.fuel, money(t.fuelCents)))
            add(PdfMetaRow(n.other, money(t.otherExpensesCents)))
            add(PdfMetaRow(n.maintenance, money(t.maintenanceCents)))
            add(PdfMetaRow(n.net, money(t.estOperatingNetCents)))
            if (t.pendingExcludedCents > 0L) {
                add(PdfMetaRow(n.pending, money(t.pendingExcludedCents)))
            }
            add(PdfMetaRow(n.netPerMile, money(k?.netPerMileCents)))
            add(PdfMetaRow(n.costPerMile, money(k?.costPerMileCents)))
            add(PdfMetaRow(n.fuelPerMile, money(k?.fuelPerMileCents)))
            add(
                PdfMetaRow(
                    n.mpg,
                    k?.mpgTenths?.let { String.format(Locale.US, "%.1f", it / TENTHS) } ?: DASH,
                ),
            )
        }
        return PdfSection.KeyValue(title = labels.netSection.ifBlank { n.net }, rows = rows)
    }

    private fun financeSection(
        dashboard: AnalyticsDashboard,
        labels: AnalyticsExportLabels,
    ): PdfSection.KeyValue {
        val f = dashboard.finance
        val rows = buildList {
            add(PdfMetaRow(labels.paycheck, MoneyFormat.formatCurrency(f.paycheckTotal)))
            add(PdfMetaRow(labels.diesel, MoneyFormat.formatCurrency(f.dieselTotal)))
            if (f.dieselGallons > 0.0) {
                add(PdfMetaRow(labels.gallons, MoneyFormat.formatVolumeNumber(f.dieselGallons, decimals = 0)))
                f.avgPricePerGallon?.let { price ->
                    val display = MeasurementUnits.displayPricePerVolume(price)
                    add(PdfMetaRow(labels.avgPrice, String.format(Locale.US, "$%.2f", display)))
                }
            }
            if (f.dieselSavings > 0.0) {
                add(PdfMetaRow(labels.savings, MoneyFormat.formatCurrency(f.dieselSavings)))
            }
        }
        return PdfSection.KeyValue(title = labels.financeSection, rows = rows)
    }

    private fun weeklyTable(
        dashboard: AnalyticsDashboard,
        labels: AnalyticsExportLabels,
    ): PdfSection.Table = PdfSection.Table(
        title = labels.weeklySection,
        headers = listOf(
            labels.weekColumn,
            labels.yearColumn,
            labels.amountColumn,
            labels.milesColumn,
            labels.loadsColumn,
        ),
        weights = listOf(1.6f, 1.0f, 1.6f, 1.6f, 1.0f),
        alignments = listOf(PdfAlign.LEFT, PdfAlign.RIGHT, PdfAlign.RIGHT, PdfAlign.RIGHT, PdfAlign.RIGHT),
        rows = dashboard.weeks.map { week ->
            listOf(
                week.label,
                week.year.toString(),
                MoneyFormat.formatCurrency(week.gross),
                MoneyFormat.formatMiles(week.miles),
                week.loadCount.toString(),
            )
        },
        emptyText = labels.empty,
    )

    private fun routesTable(
        dashboard: AnalyticsDashboard,
        labels: AnalyticsExportLabels,
    ): PdfSection.Table = PdfSection.Table(
        title = labels.routesSection,
        headers = listOf(
            labels.routeColumn,
            labels.amountColumn,
            labels.milesColumn,
            labels.rpmColumn,
            labels.loadsColumn,
        ),
        weights = listOf(2.8f, 1.4f, 1.4f, 1.3f, 0.9f),
        alignments = listOf(PdfAlign.LEFT, PdfAlign.RIGHT, PdfAlign.RIGHT, PdfAlign.RIGHT, PdfAlign.RIGHT),
        rows = dashboard.routes.map { route ->
            listOf(
                route.route,
                MoneyFormat.formatCurrency(route.gross),
                MoneyFormat.formatMiles(route.miles),
                MoneyFormat.formatRpm(route.rpm),
                route.loadCount.toString(),
            )
        },
        emptyText = labels.empty,
    )

    private fun dailyTable(
        dashboard: AnalyticsDashboard,
        labels: AnalyticsExportLabels,
    ): PdfSection.Table = PdfSection.Table(
        title = labels.dailySection,
        headers = listOf(labels.dayColumn, labels.amountColumn, labels.loadsColumn),
        weights = listOf(2.0f, 2.0f, 1.2f),
        alignments = listOf(PdfAlign.LEFT, PdfAlign.RIGHT, PdfAlign.RIGHT),
        rows = dashboard.daily.map { day ->
            listOf(day.dayLabel, MoneyFormat.formatCurrency(day.gross), day.loadCount.toString())
        },
        emptyText = labels.empty,
    )
}
