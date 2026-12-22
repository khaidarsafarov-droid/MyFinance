package com.truckerload.utils

import android.content.Context
import android.content.Intent
import androidx.core.content.FileProvider
import com.truckerload.domain.finance.DateWindow
import com.truckerload.domain.finance.ExpenseCsv
import com.truckerload.domain.finance.ExpenseCsvRow
import com.truckerload.domain.finance.ExpenseSummary
import com.truckerload.domain.finance.PeriodKind
import com.truckerload.domain.model.MiscExpense
import com.truckerload.utils.pdf.MiscExpensePdfMapper
import com.truckerload.utils.pdf.PdfBoxEngine
import com.truckerload.utils.pdf.PdfShareFiles
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.time.LocalDate
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/**
 * Other expenses sharing: CSV and receipt ZIP (Premium, existing EXPORT entitlement) and a
 * free plain-text summary. Built off the main thread.
 */
object MiscExpenseExporter {

    private const val EXPORTS_SUBDIR = "exports"
    private const val RECEIPTS_DIR = "receipts"

    fun csvRows(expenses: List<MiscExpense>, loadRefs: Map<String, String>): List<ExpenseCsvRow> = expenses.map { row ->
        ExpenseCsvRow(
            date = row.date,
            createdAtMs = row.createdAt,
            category = row.category,
            description = row.description,
            amountCents = row.amount.cents,
            reimbStatus = row.reimbStatus,
            loadRef = row.loadId?.let { loadRefs[it] },
            receiptFileName = row.receiptFileName,
        )
    }

    @Suppress("LongParameterList")
    suspend fun writeCsvFile(
        context: Context,
        expenses: List<MiscExpense>,
        loadRefs: Map<String, String>,
        kind: PeriodKind,
        window: DateWindow,
        today: LocalDate = LocalDate.now(),
    ): File = withContext(Dispatchers.IO) {
        val file = File(exportDir(context), ExpenseCsv.fileName(kind, window, today))
        file.writeBytes(ExpenseCsv.bytes(csvRows(expenses, loadRefs)))
        file
    }

    /** Zip entry name `receipts/<date>_<category>_<cents>_<n>.jpg` (n counts from 1 per name). */
    fun receiptEntryNames(expenses: List<MiscExpense>): Map<Int, String> {
        val seen = HashMap<String, Int>()
        return expenses.filter { !it.receiptFileName.isNullOrBlank() }
            .sortedWith(compareBy<MiscExpense> { it.date }.thenBy { it.createdAt })
            .associate { row ->
                val base = "${row.date}_${row.category.key}_${row.amount.cents}"
                val n = (seen[base] ?: 0) + 1
                seen[base] = n
                row.id to "$RECEIPTS_DIR/${base}_$n.jpg"
            }
    }

    @Suppress("LongParameterList")
    suspend fun writeReceiptZip(
        context: Context,
        expenses: List<MiscExpense>,
        loadRefs: Map<String, String>,
        kind: PeriodKind,
        window: DateWindow,
        today: LocalDate = LocalDate.now(),
    ): File = withContext(Dispatchers.IO) {
        val csvName = ExpenseCsv.fileName(kind, window, today)
        val zip = File(exportDir(context), csvName.removeSuffix(".csv") + ".zip")
        val names = receiptEntryNames(expenses)
        ZipOutputStream(zip.outputStream().buffered()).use { out ->
            out.putNextEntry(ZipEntry(csvName))
            out.write(ExpenseCsv.bytes(csvRows(expenses, loadRefs)))
            out.closeEntry()
            expenses.forEach { row ->
                val entry = names[row.id] ?: return@forEach
                val file = MiscExpenseReceiptStore.resolve(context, row.receiptFileName)?.takeIf { it.isFile }
                    ?: return@forEach
                out.putNextEntry(ZipEntry(entry))
                file.inputStream().use { it.copyTo(out) }
                out.closeEntry()
            }
        }
        zip
    }

    @Suppress("LongParameterList")
    suspend fun writePdfFile(
        context: Context,
        expenses: List<MiscExpense>,
        summary: ExpenseSummary?,
        loadRefs: Map<String, String>,
        periodTitle: String,
        kind: PeriodKind,
        window: DateWindow,
        today: LocalDate = LocalDate.now(),
    ): File = withContext(Dispatchers.IO) {
        val spec = MiscExpensePdfMapper.build(context, expenses, summary, loadRefs, periodTitle)
        val bytes = PdfBoxEngine.render(context, spec)
        val baseName = ExpenseCsv.fileName(kind, window, today).removeSuffix(".csv")
        PdfShareFiles.writePreviewPdf(context, baseName, bytes)
    }

    fun shareFile(context: Context, file: File, mime: String) {
        if (!file.exists()) return
        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            file,
        )
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = mime
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, file.name)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        startChooser(context, intent)
    }

    fun shareText(context: Context, text: String) {
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, text)
        }
        startChooser(context, intent)
    }

    private fun startChooser(context: Context, intent: Intent) {
        context.startActivity(
            Intent.createChooser(
                intent,
                context.getString(com.truckerload.R.string.misc_expense_send_title),
            ).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            },
        )
    }

    private fun exportDir(context: Context): File {
        val dir = File(context.getExternalFilesDir(null), EXPORTS_SUBDIR)
        return dir.apply { mkdirs() }
    }
}
