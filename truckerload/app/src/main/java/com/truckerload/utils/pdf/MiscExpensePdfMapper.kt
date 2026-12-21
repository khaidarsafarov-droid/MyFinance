@file:Suppress("MagicNumber")

package com.truckerload.utils.pdf

import android.content.Context
import com.truckerload.R
import com.truckerload.domain.finance.ExpenseCategory
import com.truckerload.domain.finance.ExpenseSummary
import com.truckerload.domain.finance.ReimbStatus
import com.truckerload.domain.model.MiscExpense
import com.truckerload.presentation.utils.MoneyFormat
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

/** Maps Misc / Other Expenses to a structured [PdfReportSpec] with wrapped note cells. */
object MiscExpensePdfMapper {

    private const val CENTS = 100.0
    private const val DASH = "—"
    private val dateFmt: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyy-MM-dd", Locale.US)

    @Suppress("LongParameterList")
    fun build(
        context: Context,
        rows: List<MiscExpense>,
        summary: ExpenseSummary?,
        loadRefs: Map<String, String>,
        periodTitle: String,
        generatedDate: String = LocalDate.now().format(dateFmt),
    ): PdfReportSpec {
        val myCost = summary?.myCostCents
            ?: rows.filter { it.reimbStatus == ReimbStatus.NONE }.sumOf { it.amount.cents }
        val pending = summary?.pendingCents
            ?: rows.filter { it.reimbStatus == ReimbStatus.PENDING }.sumOf { it.amount.cents }
        val reimbursed = summary?.reimbursedCents
            ?: rows.filter { it.reimbStatus == ReimbStatus.REIMBURSED }.sumOf { it.amount.cents }
        val totalLogged = summary?.totalLoggedCents ?: rows.sumOf { it.amount.cents }
        val count = summary?.entryCount ?: rows.size

        val kpis = listOf(
            PdfKpi(context.getString(R.string.pdf_expense_my_cost), MoneyFormat.formatCurrency(myCost / CENTS, 2)),
            PdfKpi(context.getString(R.string.pdf_expense_pending), MoneyFormat.formatCurrency(pending / CENTS, 2)),
            PdfKpi(
                context.getString(R.string.pdf_expense_reimbursed),
                MoneyFormat.formatCurrency(reimbursed / CENTS, 2),
            ),
            PdfKpi(context.getString(R.string.pdf_expense_total), MoneyFormat.formatCurrency(totalLogged / CENTS, 2)),
        )
        val metadata = listOf(
            PdfMetaRow(context.getString(R.string.pdf_meta_period), periodTitle),
            PdfMetaRow(context.getString(R.string.pdf_col_count), count.toString()),
        )
        return PdfReportSpec(
            title = context.getString(R.string.misc_expense_title),
            subtitle = periodTitle,
            generatedAt = generatedDate,
            metadata = metadata,
            kpiCards = kpis,
            sections = listOf(expensesTable(context, rows, loadRefs)),
            footer = context.getString(R.string.pdf_footer_local_only),
        )
    }

    private fun expensesTable(
        context: Context,
        rows: List<MiscExpense>,
        loadRefs: Map<String, String>,
    ): PdfSection.Table {
        val sorted = rows.sortedWith(compareByDescending<MiscExpense> { it.date }.thenByDescending { it.createdAt })
        return PdfSection.Table(
            title = context.getString(R.string.misc_expense_title),
            headers = listOf(
                context.getString(R.string.pdf_col_date),
                context.getString(R.string.pdf_col_category),
                context.getString(R.string.pdf_col_amount),
                context.getString(R.string.pdf_col_status),
                context.getString(R.string.pdf_col_load_ref),
                context.getString(R.string.pdf_col_note),
            ),
            weights = listOf(1.2f, 1.3f, 1.1f, 1.3f, 1.1f, 3.0f),
            alignments = listOf(
                PdfAlign.LEFT,
                PdfAlign.LEFT,
                PdfAlign.RIGHT,
                PdfAlign.LEFT,
                PdfAlign.LEFT,
                PdfAlign.LEFT,
            ),
            rows = sorted.map { item ->
                listOf(
                    item.date,
                    categoryLabel(context, item.category),
                    MoneyFormat.formatCurrency(item.amount, 2),
                    statusLabel(context, item.reimbStatus),
                    item.loadId?.let { loadRefs[it] }?.takeIf { it.isNotBlank() } ?: DASH,
                    item.description.trim().ifBlank { DASH },
                )
            },
            emptyText = context.getString(R.string.pdf_empty_section),
        )
    }

    private fun categoryLabel(context: Context, category: ExpenseCategory): String = when (category) {
        ExpenseCategory.TOLLS -> context.getString(R.string.expense_cat_tolls)
        ExpenseCategory.SCALES -> context.getString(R.string.expense_cat_scales)
        ExpenseCategory.PARKING -> context.getString(R.string.expense_cat_parking)
        ExpenseCategory.LUMPER -> context.getString(R.string.expense_cat_lumper)
        ExpenseCategory.WASH -> context.getString(R.string.expense_cat_wash)
        ExpenseCategory.SUPPLIES -> context.getString(R.string.expense_cat_supplies)
        ExpenseCategory.SHOWERS -> context.getString(R.string.expense_cat_showers)
        ExpenseCategory.OTHER -> context.getString(R.string.expense_cat_other)
    }

    private fun statusLabel(context: Context, status: ReimbStatus): String = when (status) {
        ReimbStatus.NONE -> context.getString(R.string.pdf_reimb_none)
        ReimbStatus.PENDING -> context.getString(R.string.pdf_reimb_pending)
        ReimbStatus.REIMBURSED -> context.getString(R.string.pdf_reimb_reimbursed)
    }
}
