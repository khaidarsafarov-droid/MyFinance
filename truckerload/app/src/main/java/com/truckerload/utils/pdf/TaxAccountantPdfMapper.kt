@file:Suppress("MagicNumber")

package com.truckerload.utils.pdf

import android.content.Context
import com.truckerload.R
import com.truckerload.domain.finance.ReimbStatus
import com.truckerload.domain.model.withRouteMetrics
import com.truckerload.domain.tax.AccountantExportSection
import com.truckerload.domain.tax.PerDiemCalculator
import com.truckerload.domain.units.MeasurementUnits
import com.truckerload.presentation.utils.MoneyFormat
import com.truckerload.utils.AccountantWorkbookBuilder
import com.truckerload.utils.AccountantWorkbookLabels
import com.truckerload.utils.BrandConstants
import com.truckerload.utils.LoadExportMath
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * Maps Accountant Tax Export input to a structured [PdfReportSpec], strictly honoring
 * the user's checked [AccountantExportSection] set (unchecked sections are omitted).
 */
object TaxAccountantPdfMapper {

    private const val CENTS = 100.0
    private const val MILLS = 1000.0
    private const val DASH = "—"
    private val dateFmt: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyy-MM-dd", Locale.US)

    fun build(
        context: Context,
        rawInput: AccountantWorkbookBuilder.Input,
        sections: Set<AccountantExportSection>,
        generatedDate: String = LocalDate.now().format(dateFmt),
    ): PdfReportSpec {
        val input = AccountantWorkbookLabels.apply(context, rawInput)
        val labels = input.labels
        val resolved = AccountantWorkbookBuilder.resolveSections(sections)
        val totals = computeTotals(input)
        val title = runCatching {
            String.format(Locale.getDefault(), labels.title, BrandConstants.DISPLAY_NAME)
        }.getOrDefault("${BrandConstants.DISPLAY_NAME} — Tax ${input.year}")

        return PdfReportSpec(
            title = title,
            subtitle = "${labels.year}: ${input.year}",
            generatedAt = generatedDate,
            kpiCards = buildKpis(input, resolved, totals),
            sections = buildSections(input, resolved, totals),
            footer = context.getString(R.string.pdf_footer_local_only),
        )
    }

    private data class TaxTotals(
        val loadsGrossCents: Long,
        val dieselTotalCents: Long,
        val perDiemDays: Int,
        val perDiemDeductibleCents: Long,
        val maintTotalCents: Long,
        val miscOperatingCents: Long,
    )

    private fun computeTotals(input: AccountantWorkbookBuilder.Input): TaxTotals {
        val perDiem = PerDiemCalculator.totals(input.perDiemDates)
        return TaxTotals(
            loadsGrossCents = input.loads.sumOf { it.totalRate.cents },
            dieselTotalCents = input.diesel.sumOf { it.totalAmount.cents },
            perDiemDays = perDiem.days,
            perDiemDeductibleCents = perDiem.deductibleCents,
            maintTotalCents = input.maintenance.sumOf { it.amount.cents },
            miscOperatingCents = input.miscExpenses
                .filter { it.reimbStatus == ReimbStatus.NONE }
                .sumOf { it.amount.cents },
        )
    }

    private fun buildKpis(
        input: AccountantWorkbookBuilder.Input,
        resolved: Set<AccountantExportSection>,
        totals: TaxTotals,
    ): List<PdfKpi> {
        val labels = input.labels
        return buildList {
            add(PdfKpi(labels.gross, MoneyFormat.formatCurrency(input.grossIncome, 2)))
            input.estimatedTaxCents?.let {
                add(PdfKpi(labels.estimatedTax, MoneyFormat.formatCurrency(it / CENTS, 2)))
            }
            if (AccountantExportSection.DIESEL in resolved) {
                add(PdfKpi(labels.dieselSheet, MoneyFormat.formatCurrency(totals.dieselTotalCents / CENTS, 2)))
            }
            if (AccountantExportSection.PER_DIEM in resolved) {
                add(PdfKpi(labels.perDiemSheet, MoneyFormat.formatCurrency(totals.perDiemDeductibleCents / CENTS, 2)))
            }
        }
    }

    private fun buildSections(
        input: AccountantWorkbookBuilder.Input,
        resolved: Set<AccountantExportSection>,
        totals: TaxTotals,
    ): List<PdfSection> {
        val labels = input.labels
        return buildList {
            add(PdfSection.KeyValue(title = labels.summarySheet, rows = buildSummaryRows(input, resolved, totals)))
            input.reconciliationNote?.takeIf { it.isNotBlank() }?.let { note ->
                add(PdfSection.Text("${labels.reconciliation}: $note", muted = true))
            }
            if (AccountantExportSection.LOADS in resolved) add(loadsTable(input))
            if (AccountantExportSection.DIESEL in resolved) add(dieselTable(input))
            if (AccountantExportSection.PER_DIEM in resolved) add(perDiemTable(input))
            if (AccountantExportSection.MAINTENANCE in resolved) add(maintenanceTable(input))
            if (AccountantExportSection.OTHER_EXPENSES in resolved) add(miscTable(input))
            if (input.payments.isNotEmpty()) add(paymentsTable(input))
        }
    }

    private fun buildSummaryRows(
        input: AccountantWorkbookBuilder.Input,
        resolved: Set<AccountantExportSection>,
        totals: TaxTotals,
    ): List<PdfMetaRow> {
        val l = input.labels
        return buildList {
            add(PdfMetaRow(l.year, input.year.toString()))
            add(PdfMetaRow(l.gross, MoneyFormat.formatCurrency(input.grossIncome, 2)))
            if (AccountantExportSection.LOADS in resolved) {
                add(PdfMetaRow(l.loadsCount, input.loads.size.toString()))
                add(PdfMetaRow(l.loadsTotal, MoneyFormat.formatCurrency(totals.loadsGrossCents / CENTS, 2)))
            }
            if (AccountantExportSection.DIESEL in resolved) {
                add(PdfMetaRow(l.dieselCount, input.diesel.size.toString()))
                add(PdfMetaRow(l.dieselTotal, MoneyFormat.formatCurrency(totals.dieselTotalCents / CENTS, 2)))
            }
            if (AccountantExportSection.PER_DIEM in resolved) {
                add(PdfMetaRow(l.perDiemDays, totals.perDiemDays.toString()))
                val perDiemValue = MoneyFormat.formatCurrency(totals.perDiemDeductibleCents / CENTS, 2)
                add(PdfMetaRow(l.perDiemDeductible, perDiemValue))
            }
            if (AccountantExportSection.MAINTENANCE in resolved) {
                add(PdfMetaRow(l.maintCount, input.maintenance.size.toString()))
                add(PdfMetaRow(l.maintTotal, MoneyFormat.formatCurrency(totals.maintTotalCents / CENTS, 2)))
            }
            if (AccountantExportSection.OTHER_EXPENSES in resolved) {
                add(PdfMetaRow(l.miscCount, input.miscExpenses.size.toString()))
                add(PdfMetaRow(l.miscTotal, MoneyFormat.formatCurrency(totals.miscOperatingCents / CENTS, 2)))
            }
            if (input.payments.isNotEmpty()) {
                val paidCents = input.payments.sumOf { it.amountCents }
                add(PdfMetaRow(l.paymentsTotal, MoneyFormat.formatCurrency(paidCents / CENTS, 2)))
            }
        }
    }

    private fun loadsTable(input: AccountantWorkbookBuilder.Input): PdfSection.Table {
        val l = input.labels
        val rows = input.loads.sortedBy { it.date }.map { load ->
            val m = load.withRouteMetrics()
            val miles = LoadExportMath.drivenMiles(m)
            val dist = MeasurementUnits.displayDistance(miles, input.metric)
            val rpm = LoadExportMath.ratePerMile(m, miles)
            val displayRpm = MeasurementUnits.displayRatePerDistance(rpm, input.metric)
            listOf(
                m.date,
                m.tripId.ifBlank { DASH },
                "${m.pointA} -> ${m.pointB}",
                String.format(Locale.US, "%,.0f", dist),
                MoneyFormat.formatCurrency(m.totalRate, 2),
                String.format(Locale.US, "$%.2f", displayRpm),
            )
        }
        return PdfSection.Table(
            title = l.loadsSheet,
            headers = listOf(l.colDate, l.colTripId, l.colRoute, input.distanceHeader, l.colRate, l.colRpm),
            weights = listOf(1.2f, 1.3f, 2.8f, 1.0f, 1.2f, 1.0f),
            alignments = listOf(
                PdfAlign.LEFT,
                PdfAlign.LEFT,
                PdfAlign.LEFT,
                PdfAlign.RIGHT,
                PdfAlign.RIGHT,
                PdfAlign.RIGHT,
            ),
            rows = rows,
        )
    }

    private fun dieselTable(input: AccountantWorkbookBuilder.Input): PdfSection.Table {
        val l = input.labels
        val rows = input.diesel.sortedBy { it.businessDate }.map { d ->
            val vol = d.gallons?.let { g ->
                String.format(Locale.US, "%.1f", MeasurementUnits.displayVolume(g, input.metric))
            } ?: DASH
            val price = d.pricePerGallon?.let { p ->
                val shown = MeasurementUnits.displayPricePerVolume(p.thousandths / MILLS, input.metric)
                String.format(Locale.US, "$%.2f", shown)
            } ?: DASH
            listOf(
                d.businessDate,
                d.location?.takeIf { it.isNotBlank() } ?: DASH,
                vol,
                price,
                MoneyFormat.formatCurrency(d.totalAmount, 2),
            )
        }
        return PdfSection.Table(
            title = l.dieselSheet,
            headers = listOf(l.colDate, l.colLocation, input.volumeHeader, input.priceHeader, l.colAmount),
            weights = listOf(1.2f, 2.8f, 1.1f, 1.2f, 1.3f),
            alignments = listOf(PdfAlign.LEFT, PdfAlign.LEFT, PdfAlign.RIGHT, PdfAlign.RIGHT, PdfAlign.RIGHT),
            rows = rows,
        )
    }

    private fun perDiemTable(input: AccountantWorkbookBuilder.Input): PdfSection.Table {
        val l = input.labels
        val rows = input.perDiemDates.sorted().map { iso ->
            val full = PerDiemCalculator.rateCents(iso)
            val deductible = PerDiemCalculator.deductibleCents(iso)
            val source = if (iso in input.manualPerDiemDates) l.sourceManual else l.sourceLoad
            listOf(
                iso,
                source,
                MoneyFormat.formatCurrency(full / CENTS, 2),
                MoneyFormat.formatCurrency(deductible / CENTS, 2),
            )
        }
        return PdfSection.Table(
            title = l.perDiemSheet,
            headers = listOf(l.colOnDutyDate, l.colSource, l.perDiemFull, l.perDiemDeductible),
            weights = listOf(1.5f, 1.5f, 1.5f, 1.5f),
            alignments = listOf(PdfAlign.LEFT, PdfAlign.LEFT, PdfAlign.RIGHT, PdfAlign.RIGHT),
            rows = rows,
        )
    }

    private fun maintenanceTable(input: AccountantWorkbookBuilder.Input): PdfSection.Table {
        val l = input.labels
        val rows = input.maintenance.sortedBy { it.serviceDate }.map { entry ->
            listOf(
                entry.serviceDate,
                entry.serviceName.ifBlank { entry.category },
                entry.description.ifBlank { DASH },
                MoneyFormat.formatCurrency(entry.amount, 2),
            )
        }
        return PdfSection.Table(
            title = l.maintenanceSheet,
            headers = listOf(l.colMaintDate, l.colService, l.colDescription, l.colAmount),
            weights = listOf(1.2f, 1.8f, 3.0f, 1.2f),
            alignments = listOf(PdfAlign.LEFT, PdfAlign.LEFT, PdfAlign.LEFT, PdfAlign.RIGHT),
            rows = rows,
        )
    }

    private fun miscTable(input: AccountantWorkbookBuilder.Input): PdfSection.Table {
        val l = input.labels
        val rows = input.miscExpenses.sortedBy { it.date }.map { item ->
            val cat = l.categoryNames[item.category.key] ?: item.category.key
            val status = l.statusNames[item.reimbStatus.key] ?: item.reimbStatus.key
            listOf(
                item.date,
                cat,
                item.description.ifBlank { DASH },
                status,
                MoneyFormat.formatCurrency(item.amount, 2),
            )
        }
        return PdfSection.Table(
            title = l.miscSheet,
            headers = listOf(l.colDate, l.colCategory, l.colDescription, l.colStatus, l.colAmount),
            weights = listOf(1.2f, 1.2f, 2.8f, 1.2f, 1.2f),
            alignments = listOf(PdfAlign.LEFT, PdfAlign.LEFT, PdfAlign.LEFT, PdfAlign.LEFT, PdfAlign.RIGHT),
            rows = rows,
        )
    }

    private fun paymentsTable(input: AccountantWorkbookBuilder.Input): PdfSection.Table {
        val l = input.labels
        val rows = input.payments.sortedBy { it.paidDate }.map { p ->
            listOf(
                "Q${p.quarter}",
                p.paidDate,
                MoneyFormat.formatCurrency(p.amountCents / CENTS, 2),
                p.note.ifBlank { DASH },
            )
        }
        return PdfSection.Table(
            title = l.paymentsHeader,
            headers = listOf(l.colQuarter, l.colPaidDate, l.colAmount, l.colConfirmation),
            weights = listOf(0.9f, 1.4f, 1.4f, 3.0f),
            alignments = listOf(PdfAlign.LEFT, PdfAlign.LEFT, PdfAlign.RIGHT, PdfAlign.LEFT),
            rows = rows,
        )
    }
}
