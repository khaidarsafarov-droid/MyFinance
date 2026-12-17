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
 * Builds the accountant workbook (.xlsx via [XlsxWriter]) with separate sheets for loads,
 * diesel, per diem, maintenance, other expenses and paychecks — readable for accountants.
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
        val paychecksSheet: String = "Зарплата",
        val colDeposit: String = "Дата поступления",
        val colSettlement: String = "Дата расчёта",
        val colTaxDate: String = "Дата для налогов",
        val colGross: String = "Валовая, USD",
        val colNet: String = "Чистая, USD",
        val paycheckCount: String = "Расчётов зарплаты",
        val paycheckGrossTotal: String = "Зарплата валовая всего, USD",
        val colCategory: String = "Категория",
        val colStatus: String = "Кто платит",
        val colSource: String = "Источник",
        val sourceLoad: String = "Груз",
        val sourceManual: String = "Вручную",
        val miscDeductibleTotal: String = "ИТОГО к вычету (только свои расходы)",
        /** Localized names keyed by [ExpenseCategory.key] / [ReimbStatus.key]; missing keys fall back to the key. */
        val categoryNames: Map<String, String> = emptyMap(),
        val statusNames: Map<String, String> = emptyMap(),
        val estimatedTax: String = "Оценка налога за год, USD",
        val paymentsHeader: String = "Квартальные платежи (1040-ES)",
        val colQuarter: String = "Квартал",
        val colPaidDate: String = "Дата оплаты",
        val colConfirmation: String = "Подтверждение",
        val paymentsTotal: String = "Оплачено всего, USD",
        val reconciliation: String = "Сверка с зарплатой",
    )

    /** One paycheck row for the Paychecks sheet; [taxDate] = deposit ?: settlement ?: week end. */
    data class PaycheckRow(
        val weekEndDate: String,
        val depositDate: String?,
        val settlementDate: String?,
        val taxDate: String,
        val grossCents: Long?,
        val netCents: Long,
    )

    /** A recorded 1040-ES payment for the Summary sheet. */
    data class PaymentRow(val quarter: Int, val paidDate: String, val amountCents: Long, val note: String)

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
        /** Every misc expense of the year (all statuses); totals count status none only. */
        val miscExpenses: List<MiscExpense> = emptyList(),
        val paychecks: List<PaycheckRow> = emptyList(),
        /** Per-diem dates the driver added by hand (the rest come from loads). */
        val manualPerDiemDates: Set<String> = emptySet(),
        val payments: List<PaymentRow> = emptyList(),
        val estimatedTaxCents: Long? = null,
        /** Pre-localized cash-basis note ("2 paychecks shifted into 2026…"), or null. */
        val reconciliationNote: String? = null,
    )

    fun resolveSections(requested: Set<AccountantExportSection>): Set<AccountantExportSection> {
        if (AccountantExportSection.ALL in requested || requested.isEmpty()) {
            return setOf(
                AccountantExportSection.LOADS,
                AccountantExportSection.DIESEL,
                AccountantExportSection.PER_DIEM,
                AccountantExportSection.MAINTENANCE,
                AccountantExportSection.OTHER_EXPENSES,
            )
        }
        return requested - AccountantExportSection.ALL
    }

    fun buildSheets(input: Input, requested: Set<AccountantExportSection>): List<WorkbookSheet> {
        val sections = resolveSections(requested)
        val sheets = mutableListOf<WorkbookSheet>()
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
        if (AccountantExportSection.OTHER_EXPENSES in sections && input.miscExpenses.isNotEmpty()) {
            sheets += AccountantWorkbookTaxSheets.miscSheet(input)
        }
        if (input.paychecks.isNotEmpty()) {
            sheets += AccountantWorkbookTaxSheets.paychecksSheet(input)
        }
        return sheets
    }

    /** The same sheets as an Office Open XML workbook (.xlsx bytes). */
    fun buildXlsx(input: Input, requested: Set<AccountantExportSection>): ByteArray =
        XlsxWriter.toBytes(buildSheets(input, requested))

    fun fileLabel(sections: Set<AccountantExportSection>): String {
        val resolved = resolveSections(sections)
        return when {
            resolved.size >= ALL_SECTION_COUNT -> "All"

            resolved.size == 1 -> when (resolved.first()) {
                AccountantExportSection.LOADS -> "Loads"
                AccountantExportSection.DIESEL -> "Diesel"
                AccountantExportSection.PER_DIEM -> "PerDiem"
                AccountantExportSection.MAINTENANCE -> "Maintenance"
                AccountantExportSection.OTHER_EXPENSES -> "OtherExpenses"
                AccountantExportSection.ALL -> "All"
            }

            else -> "Custom"
        }
    }

    private fun summarySheet(input: Input, sections: Set<AccountantExportSection>): WorkbookSheet {
        val l = input.labels
        val loadsTotal = input.loads.map { it.totalRate }.sum()
        val dieselTotal = input.diesel.map { it.totalAmount }.sum()
        val perDiemDays = input.perDiemDates.size
        val perDiem = PerDiemCalculator.totals(input.perDiemDates)
        val maintenanceTotal = input.maintenance.map { it.amount }.sum()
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
        if (AccountantExportSection.OTHER_EXPENSES in sections && input.miscExpenses.isNotEmpty()) {
            val deductible = input.miscExpenses.filter { it.isOperatingCost }
            rows += listOf(text(l.miscCount), integerCell(deductible.size))
            rows += listOf(text(l.miscTotal), moneyCell(deductible.map { it.amount }.sum()))
        }
        rows += AccountantWorkbookTaxSheets.summaryTaxRows(input)
        rows += listOf(blank(), blank())
        rows += listOf(
            text(l.hintLabel),
            text(l.hint),
        )
        return worksheet(l.summarySheet, rows, headerRow = false)
    }

    private fun loadsSheet(input: Input): WorkbookSheet {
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
                // Same miles and RPM as the CSV: deadhead counted, typos sanitized, TONU at 0 (5#18).
                val miles = LoadExportMath.drivenMiles(metrics)
                val rate = metrics.totalRate
                val rpm = LoadExportMath.ratePerMile(metrics, miles)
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
        val totalMiles = input.loads.sumOf { LoadExportMath.drivenMiles(it.withRouteMetrics()) }
        val total = listOf(
            text(l.total),
            blank(),
            blank(),
            moneyCell(input.loads.map { it.totalRate }.sum()),
            milesCell(if (input.metric) MeasurementUnits.displayDistance(totalMiles, true) else totalMiles),
            blank(),
            blank(),
        )
        return worksheet(l.loadsSheet, listOf(header) + body + listOf(total), headerRow = true)
    }

    private fun dieselSheet(input: Input): WorkbookSheet {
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

    private fun perDiemSheet(input: Input): WorkbookSheet {
        val l = input.labels
        val header = listOf(text(l.colOnDutyDate), text(l.colSource), text(l.colRate), text(l.colDeductible))
        // Rate per date: $69 before Oct 1 2024, $80 from then (TaxEngine.perDiemRateCents).
        val body = input.perDiemDates.sorted().map { date ->
            listOf(
                dateCell(date),
                text(if (date in input.manualPerDiemDates) l.sourceManual else l.sourceLoad),
                moneyCell(Money(PerDiemCalculator.rateCents(date))),
                moneyCell(Money(PerDiemCalculator.deductibleCents(date))),
            )
        }
        val totalRow = listOf(
            text(l.totalDays.replace("%1\$d", input.perDiemDates.size.toString())),
            blank(),
            perDiemRateCell(input.perDiemDates),
            moneyCell(Money(PerDiemCalculator.totals(input.perDiemDates).deductibleCents)),
        )
        return worksheet(l.perDiemSheet, listOf(header) + body + listOf(totalRow), headerRow = true)
    }

    private fun maintenanceSheet(input: Input): WorkbookSheet {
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

    private fun worksheet(name: String, rows: List<List<WorkbookCell>>, headerRow: Boolean): WorkbookSheet =
        WorkbookSheet(name, rows, headerRow)

    internal fun text(value: String): WorkbookCell = WorkbookCell(value)

    /** One rate when every date shares it, otherwise "69.00 / 80.00" (2024 crosses the Oct 1 change). */
    private fun perDiemRateCell(dates: Set<String>): WorkbookCell {
        val rates = dates.map(PerDiemCalculator::rateCents).toSortedSet()
        return when {
            rates.isEmpty() -> moneyCell(Money(PerDiemCalculator.rateCents(LocalDate.now().toString())))
            rates.size == 1 -> moneyCell(Money(rates.first()))
            else -> text(rates.joinToString(" / ") { Money(it).formatPlain() })
        }
    }

    internal fun blank(): WorkbookCell = text("")

    @Suppress("MaxLineLength")
    private fun number(value: String, styleId: String): WorkbookCell = WorkbookCell(value = value, type = TYPE_NUMBER, styleId = styleId)

    internal fun moneyCell(value: Money): WorkbookCell = number(value.formatPlain(), STYLE_MONEY)

    private fun moneyCell(value: Double): WorkbookCell = number(formatDecimal2(value), STYLE_MONEY)

    private fun milesCell(value: Double): WorkbookCell = number(formatDecimal0(value), STYLE_MILES)

    private fun decimal2Cell(value: Double): WorkbookCell = number(formatDecimal2(value), STYLE_DECIMAL2)

    private fun priceCell(value: UnitPrice): WorkbookCell = number(value.formatPlain(), STYLE_PRICE)

    internal fun integerCell(value: Int): WorkbookCell = number(value.toString(), STYLE_INTEGER)

    private fun optionalMoney(value: Money?): WorkbookCell = value?.let { moneyCell(it) } ?: blank()

    private fun optionalUnitPrice(value: UnitPrice?, metric: Boolean): WorkbookCell {
        if (value == null) return blank()
        if (!metric) return priceCell(value)
        val shown = MeasurementUnits.displayPricePerVolume(value.thousandths / 1000.0, true)
        return number(String.format(Locale.ROOT, "%.3f", shown), STYLE_PRICE)
    }

    private fun optionalDecimal2(value: Double?): WorkbookCell = value?.let { decimal2Cell(it) } ?: blank()

    internal fun dateCell(iso: String): WorkbookCell {
        val day = iso.trim()
        if (day.isEmpty()) return blank()
        val parsed = runCatching { LocalDate.parse(day) }.getOrNull() ?: return text(iso)
        return WorkbookCell(value = "${parsed}T00:00:00.000", type = TYPE_DATE, styleId = STYLE_DATE)
    }

    /** Invariant dot decimal, no grouping, independent of the JVM default locale. */
    private fun formatDecimal0(value: Double): String = String.format(Locale.ROOT, "%.0f", value)

    private fun formatDecimal2(value: Double): String = String.format(Locale.ROOT, "%.2f", value)

    private const val ALL_SECTION_COUNT = 5
    private const val TYPE_NUMBER = WorkbookCell.TYPE_NUMBER
    private const val TYPE_DATE = WorkbookCell.TYPE_DATE
    private const val STYLE_MONEY = "Money"
    private const val STYLE_MILES = "Miles"
    private const val STYLE_DECIMAL2 = "Decimal2"
    private const val STYLE_PRICE = "PricePerGallon"
    private const val STYLE_INTEGER = "Integer"
    private const val STYLE_DATE = "Date"
}
