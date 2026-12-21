package com.truckerload.utils

import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.util.Log
import androidx.core.content.FileProvider
import com.truckerload.R
import com.truckerload.domain.tax.AccountantExportSection
import com.truckerload.utils.pdf.PdfBoxEngine
import com.truckerload.utils.pdf.PdfShareFiles
import com.truckerload.utils.pdf.TaxAccountantPdfMapper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

enum class AccountantExportFormat {
    EXCEL,
    PDF,
}

/** Writes and shares accountant workbooks and PDF reports via the system share sheet. */
object AccountantExportShare {

    private const val EXPORTS_SUBDIR = "exports"
    private val dayStamp: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyyMMdd", Locale.US)

    /** Office Open XML workbook (.xlsx): Excel, Google Sheets, Numbers. */
    const val MIME_EXCEL = XlsxWriter.MIME

    suspend fun writeWorkbook(
        context: Context,
        input: AccountantWorkbookBuilder.Input,
        sections: Set<AccountantExportSection>,
    ): File = withContext(Dispatchers.IO) {
        val localized = AccountantWorkbookLabels.apply(context, input)
        val bytes = AccountantWorkbookBuilder.buildXlsx(localized, sections)
        val label = AccountantWorkbookBuilder.fileLabel(sections)
        val dir = File(context.getExternalFilesDir(null), EXPORTS_SUBDIR).apply { mkdirs() }
        val name = "${BrandConstants.FILE_PREFIX}_Tax_${input.year}_${label}_${
            LocalDate.now().format(dayStamp)
        }.xlsx"
        File(dir, name).apply { writeBytes(bytes) }
    }

    suspend fun writePdf(
        context: Context,
        input: AccountantWorkbookBuilder.Input,
        sections: Set<AccountantExportSection>,
    ): File = withContext(Dispatchers.IO) {
        val spec = TaxAccountantPdfMapper.build(context, input, sections)
        val bytes = PdfBoxEngine.render(context, spec)
        val label = AccountantWorkbookBuilder.fileLabel(sections)
        PdfShareFiles.writePreviewPdf(
            context = context,
            fileBaseName = "${BrandConstants.FILE_PREFIX}_Tax_${input.year}_$label",
            bytes = bytes,
        )
    }

    fun shareWorkbook(context: Context, file: File) {
        val mime = if (file.extension.equals("pdf", ignoreCase = true)) {
            PdfShareFiles.MIME_PDF
        } else {
            MIME_EXCEL
        }
        shareFile(context, file, mime)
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
            putExtra(Intent.EXTRA_SUBJECT, file.nameWithoutExtension)
            putExtra(
                Intent.EXTRA_TEXT,
                context.getString(R.string.tax_send_share_body, file.name),
            )
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            // Some share targets only honour the grant through ClipData (5#18).
            clipData = ClipData.newRawUri(file.name, uri)
        }
        val chooser = Intent.createChooser(intent, context.getString(R.string.tax_send_chooser_title)).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            clipData = intent.clipData
        }
        try {
            context.startActivity(chooser)
        } catch (_: ActivityNotFoundException) {
            Log.w("AccountantExportShare", "no app can receive the workbook")
        }
    }
}
