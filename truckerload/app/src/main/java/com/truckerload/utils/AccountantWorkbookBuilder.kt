@file:Suppress("ktlint")

package com.truckerload.utils

import com.truckerload.domain.model.Diesel
import com.truckerload.domain.money.Money
import com.truckerload.domain.money.UnitPrice
import com.truckerload.domain.money.sum
import com.truckerload.domain.model.Load
import com.truckerload.domain.model.MaintenanceArchiveEntry
import com.truckerload.domain.model.MiscExpense
import com.truckerload.domain.model.formatLoadRoute
import com.truckerload.domain.model.withRouteMetrics
import com.truckerload.domain.tax.AccountantExportSection
import com.truckerload.domain.units.MeasurementUnits
import com.truckerload.domain.tax.PerDiemCalculator
import java.time.LocalDate
import java.util.Locale

/**
 * Builds an Excel-compatible SpreadsheetML workbook (.xls) with separate sheets
 * for loads, diesel, per-diem, and maintenance — readable for accountants.
 *
 * Money, miles, gallons, RPM, and prices are numeric cells (dot decimal, no
 * grouping). Dates are DateTime cells. Text stays text, and missing values stay
 * blank so SUM and sorting work in any Excel locale.
 */
object AccountantWorkbookBuilder {

    /**
     * All user-visible workbook text. Defaults match the historical Russian export
     * so unit tests stay stable; the share path overwrites this from string resources.
     */
    @Suppress("LongParameterList")
    data class Labels(
        val summarySheet: String = "Сводка",
        val loadsSheet: String = "Грузы",
        val dieselSheet: String = "Дизель",
        val perDiemSheet: String = "Суточные",
        val maintenanceSheet: String = "ТО",
        val miscSheet: String = "Прочие расходы",
        val title: String = "%1\$s — отчёт для бухгалтера",
        val year: String = "Год",
        val gross: String = "Валовой доход (зарплата), USD",
        val loadsCount: String = "Грузов",
        val loadsTotal: String = "Сумма ставок грузов, USD",
        val dieselCount: String = "Заправок дизеля",
        val dieselTotal: String = "Дизель всего, USD",
        val perDiemDays: String = "Дней на рейсах (суточные)",
        val perDiemRate: String = "Ставка суточных, USD/день",
        val perDiemTotal: String = "Суточные всего, USD",
        val perDiemFull: String = "Суточные 100%, USD",
        val perDiemDeductible: String = "Суточные к вычету (80%), USD",
        val maintCount: String = "Записей ТО",
        val maintTotal: String = "ТО всего, USD",
        val miscCount: String = "Прочих расходов",
        val miscTotal: String = "Прочие расходы всего, USD",
        val hintLabel: String = "Подсказка",
        val hint: String = "Каждый лист — отдельная таблица. " +
            "Откройте в Excel / Google Таблицах. Отправьте через Telegram, WhatsApp или почту.",
        val colDate: String = "Дата",
        val colTripId: String = "Trip ID",
        val colRoute: String = "Маршрут",
        val colRate: String = "Ставка, USD",
        val colRpm: String = "RPM",
        val colDaysOnTrip: String = "Дней на рейсе",
        val colWeek: String = "Неделя",
        val colYear: String = "Год",
        val colWeekStart: String = "Начало недели",
        val colWeekEnd: String = "Конец недели",
        val colAmount: String = "Сумма, USD",
        val colSavings: String = "Экономия, USD",
        val colLocation: String = "Место",
        val colOnDutyDate: String = "Дата на рейсе",
        val colDeductible: String = "К вычету (80%), USD",
        val colService: String = "Услуга",
        val colDescription: String = "Описание",
        val colMaintDate: String = "Дата ТО",
        val total: String = "ИТОГО",
        val totalDays: String = "ИТОГО (%1\$d дн.)",
    )

    data class Input(
        val year: Int,
        val loads: List<Load>,
        val diesel: List<Diesel>,
        val perDiemDates: Set<String>,
        val maintenance: List<MaintenanceArchiveEntry>,
        val grossIncome: Double,
        /** Caller hint only. Exported numbers always use a dot decimal ([Locale.ROOT]). */
        val locale: Locale = Locale.US,
        /** When true, distance and fuel cells are converted and headers use the labels below. */
        val metric: Boolean = false,
        val distanceHeader: String = "Мили",
        val volumeHeader: String = "Галлоны",
        val priceHeader: String = "Цена / гал",
        val discountHeader: String = "Цена со скидкой / гал",
        val labels: Labels = Labels(),
        val miscExpenses: List<MiscExpense> = emptyList(),
    )

    fun resolveSections(requested: Set<AccountantExportSection>): Set<AccountantExportSection> {
        if (AccountantExportSection.ALL in requested || requested.isEmpty()) {
            return setOf(
                AccountantExportSection.LOADS,
                AccountantExportSection.DIESEL,
                AccountantExportSection.PER_DIEM,
                AccountantExportSection.MAINTENANCE,
            )
        }
        return requested - AccountantExportSection.ALL
    }

    fun buildXml(input: Input, requested: Set<AccountantExportSection>): String {
        val sections = resolveSections(requested)
        val sheets = mutableListOf<String>()
        sheets += summarySheet(input, sections)
        if (AccountantExportSection.LOADS in sections) {
            sheets += loadsSheet(input)
        }
        if (AccountantExportSection.DIESEL in sections) {
            sheets += dieselSheet(input)
        }
        if (AccountantExportSection.PER_DIEM in sections) {
            sheets += perDiemSheet(input)
        }
        if (AccountantExportSection.MAINTENANCE in sections) {
            sheets += maintenanceSheet(input)
        }
        if (input.miscExpenses.isNotEmpty()) {
            sheets += miscExpensesSheet(input)
        }
        return buildString {
            appendLine("""<?xml version="1.0" encoding="UTF-8"?>""")
            appendLine("""<?mso-application progid="Excel.Sheet"?>""")
            appendLine(
                """<Workbook xmlns="urn:schemas-microsoft-com:office:spreadsheet"""" +
                    """ xmlns:ss="urn:schemas-microsoft-com:office:spreadsheet">""",
            )
            appendLine(WORKBOOK_STYLES)
            sheets.forEach { append(it) }
            appendLine("</Workbook>")
        }
    }

    fun fileLabel(sections: Set<AccountantExportSection>): String {
        val resolved = resolveSections(sections)
        return when {
            resolved.size >= 4 -> "All"

            resolved.size == 1 -> when (resolved.first()) {
                AccountantExportSection.LOADS -> "Loads"
                AccountantExportSection.DIESEL -> "Diesel"
                AccountantExportSection.PER_DIEM -> "PerDiem"
                AccountantExportSection.MAINTENANCE -> "Maintenance"
                AccountantExportSection.ALL -> "All"
            }

            else -> "Custom"
        }
    }

    private fun summarySheet(input: Input, sections: Set<AccountantExportSection>): String {
        val l = input.labels
        val loadsTotal = input.loads.map { it.totalRate }.sum()
        val dieselTotal = input.diesel.map { it.totalAmount }.sum()
        val perDiemDays = input.perDiemDates.size
        val perDiem = PerDiemCalculator.totals(input.perDiemDates)
        val maintenanceTotal = input.maintenance.map { it.amount }.sum()
        val miscTotal = input.miscExpenses.map { it.amount }.sum()
        val rows = mutableListOf(
            listOf(text(l.title.replace("%1\$s", BrandConstants.DISPLAY_NAME)), blank()),
            listOf(text(l.year), integerCell(input.year)),
            listOf(text(l.gross), moneyCell(input.grossIncome)),
            listOf(blank(), blank()),
        )
        if (AccountantExportSection.LOADS in sections) {
            rows += listOf(text(l.loadsCount), integerCell(input.loads.size))
            rows += listOf(text(l.loadsTotal), moneyCell(loadsTotal))
        }
        if (AccountantExportSection.DIESEL in sections) {
            rows += listOf(text(l.dieselCount), integerCell(input.diesel.size))
            rows += listOf(text(l.dieselTotal), moneyCell(dieselTotal))
        }
        if (AccountantExportSection.PER_DIEM in sections) {
            rows += listOf(text(l.perDiemDays), integerCell(perDiemDays))
            rows += listOf(text(l.perDiemRate), perDiemRateCell(input.perDiemDates))
            rows += listOf(text(l.perDiemFull), moneyCell(Money(perDiem.fullCents)))
            rows += listOf(text(l.perDiemDeductible), moneyCell(Money(perDiem.deductibleCents)))
        }
        if (AccountantExportSection.MAINTENANCE in sections) {
            rows += listOf(text(l.maintCount), integerCell(input.maintenance.size))
            rows += listOf(text(l.maintTotal), moneyCell(maintenanceTotal))
        }
        if (input.miscExpenses.isNotEmpty()) {
            rows += listOf(text(l.miscCount), integerCell(input.miscExpenses.size))
            rows += listOf(text(l.miscTotal), moneyCell(miscTotal))
        }
        rows += listOf(blank(), blank())
        rows += listOf(
            text(l.hintLabel),
            text(l.hint),
        )
        return worksheet(l.summarySheet, rows, headerRow = false)
    }

    private fun loadsSheet(input: Input): String {
        val l = input.labels
        val header = listOf(
            text(l.colDate),
            text(l.colTripId),
            text(l.colRoute),
            text(l.colRate),
            text(input.distanceHeader),
            text(l.colRpm),
            text(l.colDaysOnTrip),
        )
        val body = input.loads
            .sortedBy { it.date }
            .map { load ->
                val metrics = load.withRouteMetrics()
                val miles = metrics.totalMiles
                val rate = metrics.totalRate
                val rpm = if (miles > 0) rate.cents / 100.0 / miles else 0.0
                val shownMiles = if (input.metric) MeasurementUnits.displayDistance(miles, true) else miles
                val shownRpm = if (input.metric) MeasurementUnits.displayRatePerDistance(rpm, true) else rpm
                val days = PerDiemCalculator.uniqueOnDutyDates(listOf(load), input.year).size
                listOf(
                    dateCell(metrics.date),
                    text(metrics.tripId),
                    text(formatLoadRoute(metrics)),
                    moneyCell(rate),
                    milesCell(shownMiles),
                    decimal2Cell(shownRpm),
                    integerCell(days),
                )
            }
        return worksheet(l.loadsSheet, listOf(header) + body, headerRow = true)
    }

    private fun dieselSheet(input: Input): String {
        val l = input.labels
        val header = listOf(
            text(l.colWeek),
            text(l.colYear),
            text(l.colWeekStart),
            text(l.colWeekEnd),
            text(l.colAmount),
            text(input.volumeHeader),
            text(input.priceHeader),
            text(input.discountHeader),
            text(l.colSavings),
            text(l.colLocation),
        )
        val body = input.diesel
            .sortedWith(compareBy({ it.year }, { it.weekNumber }))
            .map { entry ->
                listOf(
                    integerCell(entry.weekNumber),
                    integerCell(entry.year),
                    dateCell(entry.weekStartDate),
                    dateCell(entry.weekEndDate),
                    moneyCell(entry.totalAmount),
                    optionalDecimal2(
                        entry.gallons?.let { gallons ->
                            if (input.metric) MeasurementUnits.displayVolume(gallons, true) else gallons
                        },
                    ),
                    optionalUnitPrice(entry.pricePerGallon, input.metric),
                    optionalUnitPrice(entry.discountPricePerGallon, input.metric),
                    optionalMoney(entry.savingsAmount),
                    text(entry.location.orEmpty()),
                )
            }
        return worksheet(l.dieselSheet, listOf(header) + body, headerRow = true)
    }

    private fun perDiemSheet(input: Input): String {
        val l = input.labels
        val header = listOf(text(l.colOnDutyDate), text(l.colRate), text(l.colDeductible))
        // Rate per date: $69 before Oct 1 2024, $80 from then (TaxEngine.perDiemRateCents).
        val body = input.perDiemDates.sorted().map { date ->
            listOf(
                dateCell(date),
                moneyCell(Money(PerDiemCalculator.rateCents(date))),
                moneyCell(Money(PerDiemCalculator.deductibleCents(date))),
            )
        }
        val totalRow = listOf(
            text(l.totalDays.replace("%1\$d", input.perDiemDates.size.toString())),
            perDiemRateCell(input.perDiemDates),
            moneyCell(Money(PerDiemCalculator.totals(input.perDiemDates).deductibleCents)),
        )
        return worksheet(l.perDiemSheet, listOf(header) + body + listOf(totalRow), headerRow = true)
    }

    private fun maintenanceSheet(input: Input): String {
        val l = input.labels
        val header = listOf(text(l.colMaintDate), text(l.colService), text(l.colDescription), text(l.colAmount))
        val body = input.maintenance.map { entry ->
            listOf(
                dateCell(entry.serviceDate),
                text(entry.serviceName),
                text(entry.description),
                moneyCell(entry.amount),
            )
        }
        val total = listOf(
            text(l.total),
            blank(),
            blank(),
            moneyCell(input.maintenance.map { it.amount }.sum()),
        )
        return worksheet(l.maintenanceSheet, listOf(header) + body + listOf(total), headerRow = true)
    }

    private fun miscExpensesSheet(input: Input): String {
        val l = input.labels
        val header = listOf(text(l.colDate), text(l.colDescription), text(l.colAmount))
        val body = input.miscExpenses
            .sortedBy { it.date }
            .map { entry ->
                listOf(
                    dateCell(entry.date),
                    text(entry.description),
                    moneyCell(entry.amount),
                )
            }
        val total = listOf(
            text(l.total),
            blank(),
            moneyCell(input.miscExpenses.map { it.amount }.sum()),
        )
        return worksheet(l.miscSheet, listOf(header) + body + listOf(total), headerRow = true)
    }

    private fun worksheet(name: String, rows: List<List<Cell>>, headerRow: Boolean): String {
        val safeName = name.take(31).replace(Regex("""[\\/*?:\[\]]"""), "-")
        return buildString {
            appendLine("""  <Worksheet ss:Name="${xmlEscape(safeName)}">""")
            appendLine("    <Table>")
            rows.forEachIndexed { index, row ->
                val rowStyle = if (headerRow && index == 0) """ ss:StyleID="Header"""" else ""
                appendLine("      <Row$rowStyle>")
                row.forEach { cell -> appendLine(renderCell(cell)) }
                appendLine("      </Row>")
            }
            appendLine("    </Table>")
            appendLine("  </Worksheet>")
        }
    }

    private fun renderCell(cell: Cell): String {
        val style = cell.styleId?.let { """ ss:StyleID="$it"""" }.orEmpty()
        return """        <Cell$style><Data ss:Type="${cell.type}">${xmlEscape(cell.value)}</Data></Cell>"""
    }

    private fun text(value: String): Cell = Cell(value)

    /** One rate when every date shares it, otherwise "69.00 / 80.00" (2024 crosses the Oct 1 change). */
    private fun perDiemRateCell(dates: Set<String>): Cell {
        val rates = dates.map(PerDiemCalculator::rateCents).toSortedSet()
        return when {
            rates.isEmpty() -> moneyCell(Money(PerDiemCalculator.rateCents(LocalDate.now().toString())))
            rates.size == 1 -> moneyCell(Money(rates.first()))
            else -> text(rates.joinToString(" / ") { Money(it).formatPlain() })
        }
    }

    private fun blank(): Cell = text("")

    @Suppress("MaxLineLength")
    private fun number(value: String, styleId: String): Cell = Cell(value = value, type = TYPE_NUMBER, styleId = styleId)

    private fun moneyCell(value: Money): Cell = number(value.formatPlain(), STYLE_MONEY)

    private fun moneyCell(value: Double): Cell = number(formatDecimal2(value), STYLE_MONEY)

    private fun milesCell(value: Double): Cell = number(formatDecimal0(value), STYLE_MILES)

    private fun decimal2Cell(value: Double): Cell = number(formatDecimal2(value), STYLE_DECIMAL2)

    private fun priceCell(value: UnitPrice): Cell = number(value.formatPlain(), STYLE_PRICE)

    private fun integerCell(value: Int): Cell = number(value.toString(), STYLE_INTEGER)

    private fun optionalMoney(value: Money?): Cell = value?.let { moneyCell(it) } ?: blank()

    private fun optionalUnitPrice(value: UnitPrice?, metric: Boolean): Cell {
        if (value == null) return blank()
        if (!metric) return priceCell(value)
        val shown = MeasurementUnits.displayPricePerVolume(value.thousandths / 1000.0, true)
        return number(String.format(Locale.ROOT, "%.3f", shown), STYLE_PRICE)
    }

    private fun optionalDecimal2(value: Double?): Cell = value?.let { decimal2Cell(it) } ?: blank()

    private fun dateCell(iso: String): Cell {
        val day = iso.trim()
        if (day.isEmpty()) return blank()
        val parsed = runCatching { LocalDate.parse(day) }.getOrNull() ?: return text(iso)
        return Cell(value = "${parsed}T00:00:00.000", type = TYPE_DATE, styleId = STYLE_DATE)
    }

    /** Invariant dot decimal, no grouping, independent of the JVM default locale. */
    private fun formatDecimal0(value: Double): String = String.format(Locale.ROOT, "%.0f", value)

    private fun formatDecimal2(value: Double): String = String.format(Locale.ROOT, "%.2f", value)

    fun xmlEscape(value: String): String = value
        .replace("&", "&amp;")
        .replace("<", "&lt;")
        .replace(">", "&gt;")
        .replace("\"", "&quot;")

    private data class Cell(val value: String, val type: String = TYPE_STRING, val styleId: String? = null)

    private const val TYPE_STRING = "String"
    private const val TYPE_NUMBER = "Number"
    private const val TYPE_DATE = "DateTime"
    private const val STYLE_MONEY = "Money"
    private const val STYLE_MILES = "Miles"
    private const val STYLE_DECIMAL2 = "Decimal2"
    private const val STYLE_PRICE = "PricePerGallon"
    private const val STYLE_INTEGER = "Integer"
    private const val STYLE_DATE = "Date"

    private const val WORKBOOK_STYLES = """  <Styles>
    <Style ss:ID="Header">
      <Font ss:Bold="1"/>
      <Interior ss:Color="#E6EDE9" ss:Pattern="Solid"/>
    </Style>
    <Style ss:ID="Money">
      <NumberFormat ss:Format="#,##0.00"/>
    </Style>
    <Style ss:ID="Miles">
      <NumberFormat ss:Format="0"/>
    </Style>
    <Style ss:ID="Decimal2">
      <NumberFormat ss:Format="0.00"/>
    </Style>
    <Style ss:ID="PricePerGallon">
      <NumberFormat ss:Format="0.000"/>
    </Style>
    <Style ss:ID="Integer">
      <NumberFormat ss:Format="0"/>
    </Style>
    <Style ss:ID="Date">
      <NumberFormat ss:Format="yyyy\-mm\-dd"/>
    </Style>
  </Styles>"""
}
