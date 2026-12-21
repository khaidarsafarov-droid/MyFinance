@file:Suppress("MagicNumber")

package com.truckerload.utils.pdf

import android.content.Context
import com.truckerload.R
import com.truckerload.domain.model.Paycheck
import com.truckerload.domain.paycheck.PaycheckMath
import com.truckerload.domain.paycheck.PaycheckSummary
import com.truckerload.presentation.utils.MoneyFormat
import com.truckerload.utils.formatDateForDisplay
import com.truckerload.utils.formatUsOrderWeekRange
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

/** Maps Paycheck Journal rows to a structured [PdfReportSpec] for [PdfBoxEngine]. */
object PaycheckPdfMapper {

    private const val DASH = "—"
    private val dateFmt: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyy-MM-dd", Locale.US)

    fun build(
        context: Context,
        rows: List<Paycheck>,
        periodTitle: String,
        generatedDate: String = LocalDate.now().format(dateFmt),
    ): PdfReportSpec {
        val summary = PaycheckSummary.of(rows)
        val kpis = buildList {
            add(PdfKpi(context.getString(R.string.pdf_col_count), summary.count.toString()))
            add(PdfKpi(context.getString(R.string.pdf_col_net), MoneyFormat.formatCurrency(summary.net, 2)))
            summary.gross?.let {
                add(PdfKpi(context.getString(R.string.pdf_col_gross), MoneyFormat.formatCurrency(it, 2)))
            }
            summary.deductions?.let {
                add(PdfKpi(context.getString(R.string.pdf_col_deductions), MoneyFormat.formatCurrency(it, 2)))
            }
        }
        val extraMeta = buildList {
            add(PdfMetaRow(context.getString(R.string.pdf_meta_period), periodTitle))
            summary.netPerMile?.let {
                add(PdfMetaRow(context.getString(R.string.pdf_col_net_per_mile), MoneyFormat.formatRpm(it)))
            }
        }
        return PdfReportSpec(
            title = context.getString(R.string.paycheck_title),
            subtitle = periodTitle,
            generatedAt = generatedDate,
            metadata = extraMeta,
            kpiCards = kpis,
            sections = listOf(paychecksTable(context, rows)),
            footer = context.getString(R.string.pdf_footer_local_only),
        )
    }

    private fun paychecksTable(context: Context, rows: List<Paycheck>): PdfSection.Table {
        val sorted = rows.sortedWith(compareBy<Paycheck> { it.weekStartDate }.thenBy { it.payDateMillis })
        return PdfSection.Table(
            title = context.getString(R.string.paycheck_title),
            headers = listOf(
                context.getString(R.string.pdf_col_week),
                context.getString(R.string.pdf_col_period),
                context.getString(R.string.pdf_col_paid_date),
                context.getString(R.string.pdf_col_company),
                context.getString(R.string.pdf_col_gross),
                context.getString(R.string.pdf_col_deductions),
                context.getString(R.string.pdf_col_net),
            ),
            weights = listOf(0.8f, 1.8f, 1.3f, 1.8f, 1.2f, 1.2f, 1.2f),
            alignments = listOf(
                PdfAlign.LEFT,
                PdfAlign.LEFT,
                PdfAlign.LEFT,
                PdfAlign.LEFT,
                PdfAlign.RIGHT,
                PdfAlign.RIGHT,
                PdfAlign.RIGHT,
            ),
            rows = sorted.map { p ->
                listOf(
                    context.getString(R.string.paycheck_week_badge, p.weekNumber),
                    formatUsOrderWeekRange(p.weekStartDate, p.weekEndDate),
                    formatDateForDisplay(p.payDateMillis),
                    p.company?.takeIf { it.isNotBlank() } ?: DASH,
                    p.grossAmount?.let { MoneyFormat.formatCurrency(it, 2) } ?: DASH,
                    PaycheckMath.deductions(p)?.let { MoneyFormat.formatCurrency(it, 2) } ?: DASH,
                    MoneyFormat.formatCurrency(p.netAmount, 2),
                )
            },
            emptyText = context.getString(R.string.pdf_empty_section),
        )
    }
}
