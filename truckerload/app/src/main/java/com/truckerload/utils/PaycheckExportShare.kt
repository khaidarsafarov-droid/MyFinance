package com.truckerload.utils

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.graphics.Paint
import android.graphics.pdf.PdfDocument
import androidx.core.content.FileProvider
import com.truckerload.R
import com.truckerload.domain.model.Paycheck
import com.truckerload.domain.paycheck.PaycheckCsv
import com.truckerload.utils.pdf.PaycheckPdfMapper
import com.truckerload.utils.pdf.PdfBoxEngine
import com.truckerload.utils.pdf.PdfShareFiles
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

/** Accountant export of the selected period: CSV, or a one-page PDF summary, via the share sheet. */
object PaycheckExportShare {

    private const val EXPORTS_SUBDIR = "exports"
    private val dayStamp: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyyMMdd", Locale.US)

    suspend fun writeCsv(context: Context, rows: List<Paycheck>): File {
        val csv = PaycheckCsv.build(rows)
        return withContext(Dispatchers.IO) { exportFile(context, "csv").apply { writeText(csv, Charsets.UTF_8) } }
    }

    /** Builds a formatted US Letter Midnight & Gold paycheck PDF via [PdfBoxEngine]. */
    suspend fun writeReportPdf(
        context: Context,
        rows: List<Paycheck>,
        periodTitle: String,
    ): File = withContext(Dispatchers.IO) {
        val spec = PaycheckPdfMapper.build(context, rows, periodTitle)
        val bytes = PdfBoxEngine.render(context, spec)
        PdfShareFiles.writePreviewPdf(
            context = context,
            fileBaseName = "${BrandConstants.FILE_PREFIX}_Paychecks",
            bytes = bytes,
        )
    }

    /** Legacy one-column text PDF kept for compatibility. */
    suspend fun writePdf(context: Context, title: String, lines: List<String>): File = withContext(Dispatchers.IO) {
        val file = exportFile(context, "pdf")
        val document = PdfDocument()
        try {
            val paint = Paint().apply { textSize = BODY_TEXT }
            val titlePaint = Paint().apply {
                textSize = TITLE_TEXT
                isFakeBoldText = true
            }
            var pageNumber = 1
            var page = document.startPage(PdfDocument.PageInfo.Builder(PAGE_W, PAGE_H, pageNumber).create())
            var y = MARGIN + TITLE_TEXT
            page.canvas.drawText("${BrandConstants.DISPLAY_NAME} · $title", MARGIN, y, titlePaint)
            y += LINE * 2
            for (line in lines) {
                if (y > PAGE_H - MARGIN) {
                    document.finishPage(page)
                    pageNumber += 1
                    page = document.startPage(PdfDocument.PageInfo.Builder(PAGE_W, PAGE_H, pageNumber).create())
                    y = MARGIN + BODY_TEXT
                }
                page.canvas.drawText(line, MARGIN, y, paint)
                y += LINE
            }
            document.finishPage(page)
            file.outputStream().use { document.writeTo(it) }
        } finally {
            document.close()
        }
        file
    }

    fun share(context: Context, file: File, mime: String) {
        if (!file.exists()) return
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = mime
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, file.name)
            clipData = ClipData.newUri(context.contentResolver, file.name, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(
            Intent.createChooser(intent, context.getString(R.string.paycheck_export_title)).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            },
        )
    }

    private fun exportFile(context: Context, extension: String): File {
        val dir = File(context.cacheDir, EXPORTS_SUBDIR).apply { mkdirs() }
        val name = "${BrandConstants.FILE_PREFIX}_Paychecks_${LocalDate.now().format(dayStamp)}.$extension"
        return File(dir, name)
    }

    private const val PAGE_W = 612
    private const val PAGE_H = 792
    private const val MARGIN = 40f
    private const val TITLE_TEXT = 16f
    private const val BODY_TEXT = 10f
    private const val LINE = 14f
}
