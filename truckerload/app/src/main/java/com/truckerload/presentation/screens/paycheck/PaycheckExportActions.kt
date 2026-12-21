package com.truckerload.presentation.screens.paycheck

import android.content.Context
import com.truckerload.R
import com.truckerload.domain.model.Paycheck
import com.truckerload.domain.paycheck.PaycheckMath
import com.truckerload.domain.paycheck.PaycheckSummary
import com.truckerload.presentation.utils.MoneyFormat
import com.truckerload.utils.PaycheckExportShare
import com.truckerload.utils.formatDateForDisplay
import com.truckerload.utils.formatUsOrderWeekRange
import com.truckerload.utils.logFailure
import kotlinx.coroutines.CancellationException
import java.io.File

/** False when writing the file or opening the share sheet failed; the caller shows a message. */
internal suspend fun exportCsv(context: Context, rows: List<Paycheck>): Boolean = safeExport("csv") {
    if (rows.isEmpty()) return@safeExport
    val file = PaycheckExportShare.writeCsv(context, rows)
    PaycheckExportShare.share(context, file, "text/csv")
}

/** Builds the formatted paycheck PDF for in-app preview, or returns null on failure. */
@Suppress("TooGenericExceptionCaught")
internal suspend fun preparePdf(context: Context, rows: List<Paycheck>, periodTitle: String): File? {
    if (rows.isEmpty()) return null
    return try {
        PaycheckExportShare.writeReportPdf(context, rows, periodTitle)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        logFailure("PaycheckExport", "Paycheck pdf export failed", e)
        null
    }
}

/** False when writing the file or opening the share sheet failed; the caller shows a message. */
internal suspend fun exportPdf(context: Context, rows: List<Paycheck>, periodTitle: String): Boolean {
    return safeExport("pdf") {
        if (rows.isEmpty()) return@safeExport
        val file = PaycheckExportShare.writeReportPdf(context, rows, periodTitle)
        PaycheckExportShare.share(context, file, "application/pdf")
    }
}

/** Disk full, revoked storage or no app to share with must not crash the journal. */
@Suppress("TooGenericExceptionCaught")
internal suspend fun safeExport(kind: String, block: suspend () -> Unit): Boolean = try {
    block()
    true
} catch (e: CancellationException) {
    throw e
} catch (e: Exception) {
    logFailure("PaycheckExport", "Paycheck $kind export failed", e)
    false
}

/** Totals first, then one line per paycheck, oldest first. */
internal fun pdfLines(context: Context, rows: List<Paycheck>): List<String> {
    val summary = PaycheckSummary.of(rows)
    val header = buildList {
        add(context.resources.getQuantityString(R.plurals.paycheck_count, summary.count, summary.count))
        add(context.getString(R.string.paycheck_pdf_net, MoneyFormat.formatCurrency(summary.net, 2)))
        summary.gross?.let { add(context.getString(R.string.paycheck_gross_line, MoneyFormat.formatCurrency(it, 2))) }
        summary.deductions?.let {
            add(context.getString(R.string.paycheck_deductions_short, MoneyFormat.formatCurrency(it, 2)))
        }
        summary.netPerMile?.let { add(context.getString(R.string.paycheck_per_mile_value, it)) }
    }
    val lines = rows.sortedWith(compareBy<Paycheck> { it.weekStartDate }.thenBy { it.payDateMillis }).map { p ->
        listOfNotNull(
            context.getString(R.string.paycheck_week_badge, p.weekNumber),
            formatUsOrderWeekRange(p.weekStartDate, p.weekEndDate),
            context.getString(R.string.paycheck_paid_on, formatDateForDisplay(p.payDateMillis)),
            p.company?.takeIf { it.isNotBlank() },
            context.getString(R.string.paycheck_pdf_net, MoneyFormat.formatCurrency(p.netAmount, 2)),
            p.grossAmount?.let { context.getString(R.string.paycheck_gross_line, MoneyFormat.formatCurrency(it, 2)) },
            PaycheckMath.deductions(p)?.let {
                context.getString(R.string.paycheck_deductions_short, MoneyFormat.formatCurrency(it, 2))
            },
            PaycheckMath.netPerMile(p)?.let { context.getString(R.string.paycheck_per_mile_value, it) },
        ).joinToString(" · ")
    }
    return header + listOf("") + lines
}
