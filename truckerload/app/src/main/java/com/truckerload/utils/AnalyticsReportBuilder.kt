package com.truckerload.utils

import com.truckerload.data.repository.AnalyticsDashboard
import com.truckerload.domain.units.MeasurementUnits
import com.truckerload.presentation.utils.MoneyFormat
import java.util.Locale

/** Localized headings for a shareable analytics report. */
data class AnalyticsExportLabels(
    val appName: String,
    val title: String,
    val period: String,
    val periodLine: String,
    val summarySection: String,
    val totalLoads: String,
    val totalGross: String,
    val totalMiles: String,
    val avgRpm: String,
    val avgPerLoad: String,
    val bestWeek: String,
    val financeSection: String,
    val paycheck: String,
    val diesel: String,
    val gallons: String,
    val avgPrice: String,
    val savings: String,
    val weeklySection: String,
    val weekColumn: String,
    val yearColumn: String,
    val amountColumn: String,
    val milesColumn: String,
    val loadsColumn: String,
    val routesSection: String,
    val routeColumn: String,
    val rpmColumn: String,
    val dailySection: String,
    val dayColumn: String,
    val empty: String,
    val ownerLabel: String,
    val ownerName: String,
    val netSection: String = "",
    val netLabels: NetExportLabels = NetExportLabels(),
)

/** Est. Operating Net and KPI line names for the export. */
data class NetExportLabels(
    val gross: String = "Gross",
    val penalties: String = "Penalties",
    val fuel: String = "Fuel",
    val other: String = "Other expenses",
    val maintenance: String = "Maintenance",
    val net: String = "Est. Operating Net",
    val pending: String = "Excl. pending",
    val netPerMile: String = "Net per mile",
    val costPerMile: String = "Cost per mile",
    val fuelPerMile: String = "Fuel per mile",
    val mpg: String = "MPG",
)

enum class AnalyticsShareFormat {
    TEXT,
    CSV,
    PDF,
}

/** Human-readable text and spreadsheet bodies for the My numbers share sheet. */
object AnalyticsReportBuilder {

    fun buildReadableText(dashboard: AnalyticsDashboard, labels: AnalyticsExportLabels): String = buildString {
        appendLine("${labels.appName} — ${labels.title}")
        appendLine(labels.periodLine)
        ownerLine(labels)?.let { appendLine(it) }
        appendLine()

        val s = dashboard.summary
        appendLine(labels.summarySection)
        appendLine("• ${labels.totalLoads}: ${s.totalLoads}")
        appendLine("• ${labels.totalGross}: ${MoneyFormat.formatCurrency(s.totalGross)}")
        appendLine("• ${labels.totalMiles}: ${MoneyFormat.formatMiles(s.totalMiles)}")
        appendLine("• ${labels.avgRpm}: ${MoneyFormat.formatRpm(s.avgRpm)}")
        appendLine("• ${labels.avgPerLoad}: ${MoneyFormat.formatCurrency(s.avgGrossPerLoad)}")
        val best = s.bestWeek
        if (best != null) {
            appendLine(
                "• ${labels.bestWeek}: ${MoneyFormat.formatCurrency(best.gross)} (${best.label})",
            )
        }
        appendLine()

        netLines(dashboard, labels).forEach { (name, value) -> appendLine("• $name: $value") }
        if (dashboard.net != null) appendLine()

        val f = dashboard.finance
        appendLine(labels.financeSection)
        appendLine("• ${labels.paycheck}: ${MoneyFormat.formatCurrency(f.paycheckTotal)}")
        appendLine("• ${labels.diesel}: ${MoneyFormat.formatCurrency(f.dieselTotal)}")
        if (f.dieselGallons > 0.0) {
            appendLine("• ${labels.gallons}: ${MoneyFormat.formatVolumeNumber(f.dieselGallons, decimals = 0)}")
            f.avgPricePerGallon?.let { price ->
                appendLine(
                    "• ${labels.avgPrice}: ${String.format(Locale.US, "$%.2f", MeasurementUnits.displayPricePerVolume(price))}",
                )
            }
        }
        if (f.dieselSavings > 0.0) {
            appendLine("• ${labels.savings}: ${MoneyFormat.formatCurrency(f.dieselSavings)}")
        }
        appendLine()

        appendReadableLists(dashboard, labels)
    }

    private fun StringBuilder.appendReadableLists(dashboard: AnalyticsDashboard, labels: AnalyticsExportLabels) {
        appendLine(labels.weeklySection)
        if (dashboard.weeks.isEmpty()) {
            appendLine(labels.empty)
        } else {
            dashboard.weeks.forEach { week ->
                appendLine(
                    "• ${week.label}: ${MoneyFormat.formatCurrency(week.gross)} · " +
                        "${MoneyFormat.formatMiles(week.miles)} · ${week.loadCount}",
                )
            }
        }
        appendLine()

        appendLine(labels.routesSection)
        if (dashboard.routes.isEmpty()) {
            appendLine(labels.empty)
        } else {
            dashboard.routes.forEach { route ->
                appendLine(
                    "• ${route.route}: ${MoneyFormat.formatCurrency(route.gross)} · " +
                        "${MoneyFormat.formatRpm(route.rpm)} · ${route.loadCount}",
                )
            }
        }
        appendLine()

        appendLine(labels.dailySection)
        if (dashboard.daily.isEmpty()) {
            appendLine(labels.empty)
        } else {
            dashboard.daily.forEach { day ->
                appendLine(
                    "• ${day.dayLabel}: ${MoneyFormat.formatCurrency(day.gross)} · ${day.loadCount}",
                )
            }
        }
    }

    fun buildCsvContent(dashboard: AnalyticsDashboard, labels: AnalyticsExportLabels): String = buildString {
        append('\uFEFF')
        appendLine("# ${labels.appName} — ${labels.title}")
        appendLine("# ${labels.periodLine}")
        ownerLine(labels)?.let { appendLine("# $it") }
        appendLine()

        val s = dashboard.summary
        appendLine(labels.summarySection)
        appendLine("${csv(labels.totalLoads)},${s.totalLoads}")
        appendLine("${csv(labels.totalGross)},${money(s.totalGross)}")
        appendLine("${csv(labels.totalMiles)},${number(MeasurementUnits.displayDistance(s.totalMiles))}")
        appendLine("${csv(labels.avgRpm)},${money(MeasurementUnits.displayRatePerDistance(s.avgRpm))}")
        appendLine("${csv(labels.avgPerLoad)},${money(s.avgGrossPerLoad)}")
        s.bestWeek?.let { best ->
            appendLine("${csv(labels.bestWeek)},${csv(best.label)},${money(best.gross)}")
        }
        appendLine()

        val netRows = netLines(dashboard, labels)
        if (netRows.isNotEmpty()) {
            appendLine(csv(labels.netSection))
            netRows.forEach { (name, value) -> appendLine("${csv(name)},${csv(value)}") }
            appendLine()
        }

        val f = dashboard.finance
        appendLine(labels.financeSection)
        appendLine("${csv(labels.paycheck)},${money(f.paycheckTotal)}")
        appendLine("${csv(labels.diesel)},${money(f.dieselTotal)}")
        appendLine("${csv(labels.gallons)},${number(MeasurementUnits.displayVolume(f.dieselGallons))}")
        appendLine(
            "${csv(labels.avgPrice)},${f.avgPricePerGallon?.let { money(MeasurementUnits.displayPricePerVolume(it)) } ?: ""}",
        )
        appendLine("${csv(labels.savings)},${money(f.dieselSavings)}")
        appendLine()

        appendCsvLists(dashboard, labels)
    }

    private fun StringBuilder.appendCsvLists(dashboard: AnalyticsDashboard, labels: AnalyticsExportLabels) {
        appendLine(labels.weeklySection)
        appendLine(
            listOf(
                labels.weekColumn,
                labels.yearColumn,
                labels.amountColumn,
                labels.milesColumn,
                labels.loadsColumn,
            ).joinToString(",") { csv(it) },
        )
        dashboard.weeks.forEach { week ->
            appendLine(
                listOf(
                    week.weekNumber.toString(),
                    week.year.toString(),
                    money(week.gross),
                    number(MeasurementUnits.displayDistance(week.miles)),
                    week.loadCount.toString(),
                ).joinToString(","),
            )
        }
        appendLine()

        appendLine(labels.routesSection)
        appendLine(
            listOf(
                labels.routeColumn,
                labels.amountColumn,
                labels.milesColumn,
                labels.rpmColumn,
                labels.loadsColumn,
            ).joinToString(",") { csv(it) },
        )
        dashboard.routes.forEach { route ->
            appendLine(
                listOf(
                    csv(route.route),
                    money(route.gross),
                    number(MeasurementUnits.displayDistance(route.miles)),
                    money(MeasurementUnits.displayRatePerDistance(route.rpm)),
                    route.loadCount.toString(),
                ).joinToString(","),
            )
        }
        appendLine()

        appendLine(labels.dailySection)
        appendLine(
            listOf(labels.dayColumn, labels.amountColumn, labels.loadsColumn)
                .joinToString(",") { csv(it) },
        )
        dashboard.daily.forEach { day ->
            appendLine(
                listOf(csv(day.dayLabel), money(day.gross), day.loadCount.toString())
                    .joinToString(","),
            )
        }
    }

    /** Net breakdown and KPIs; "—" where a value is not available (never 0). */
    private fun netLines(dashboard: AnalyticsDashboard, labels: AnalyticsExportLabels): List<Pair<String, String>> {
        val t = dashboard.net ?: return emptyList()
        val k = dashboard.kpis
        val n = labels.netLabels
        fun cents(v: Long?) = v?.let { String.format(Locale.US, "%.2f", it / CENTS) } ?: DASH
        return listOfNotNull(
            n.gross to cents(t.grossCents),
            n.penalties to cents(t.penaltiesCents),
            n.fuel to cents(t.fuelCents),
            n.other to cents(t.otherExpensesCents),
            n.maintenance to cents(t.maintenanceCents),
            n.net to cents(t.estOperatingNetCents),
            (n.pending to cents(t.pendingExcludedCents)).takeIf { t.pendingExcludedCents > 0L },
            n.netPerMile to cents(k?.netPerMileCents),
            n.costPerMile to cents(k?.costPerMileCents),
            n.fuelPerMile to cents(k?.fuelPerMileCents),
            n.mpg to (k?.mpgTenths?.let { String.format(Locale.US, "%.1f", it / TENTHS) } ?: DASH),
        )
    }

    private const val CENTS = 100.0
    private const val TENTHS = 10.0
    private const val DASH = "—"

    private fun ownerLine(labels: AnalyticsExportLabels): String? {
        val name = labels.ownerName.trim()
        if (name.isEmpty()) return null
        return "${labels.ownerLabel}: $name"
    }

    private fun money(value: Double): String = String.format(Locale.US, "%.2f", value)

    private fun number(value: Double): String = String.format(Locale.US, "%.2f", value)

    private fun csv(value: String): String {
        if (value.any { it == ',' || it == '"' || it == '\n' }) {
            return "\"${value.replace("\"", "\"\"")}\""
        }
        return value
    }
}
