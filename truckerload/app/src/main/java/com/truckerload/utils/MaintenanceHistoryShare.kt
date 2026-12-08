package com.truckerload.utils

import android.app.Activity
import android.content.ClipData
import android.content.Context
import android.content.Intent
import androidx.core.content.FileProvider
import com.truckerload.R
import com.truckerload.domain.maintenance.MaintenanceVisit
import java.io.File
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale

/** Writes the visits on screen to a PDF and opens the share sheet. */
object MaintenanceHistoryShare {

    private const val EXPORTS_SUBDIR = "exports"
    private val stamp: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyyMMdd_HHmm", Locale.US)

    fun share(context: Context, visits: List<MaintenanceVisit>) {
        val title = context.getString(R.string.maintenance_history_pdf_title)
        val regular = context.assets.open("fonts/LiberationSans-Regular.ttf").use { it.readBytes() }
        val bold = context.assets.open("fonts/LiberationSans-Bold.ttf").use { it.readBytes() }
        val bytes = MaintenanceHistoryPdf.render(title, visits, regular, bold)
        val dir = File(context.getExternalFilesDir(null) ?: context.cacheDir, EXPORTS_SUBDIR).apply { mkdirs() }
        val file = File(dir, "TruckoRig_Service_${LocalDateTime.now().format(stamp)}.pdf")
        file.writeBytes(bytes)
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        val send = Intent(Intent.ACTION_SEND).apply {
            type = PeriodReportShare.MIME_PDF
            putExtra(Intent.EXTRA_SUBJECT, title)
            putExtra(Intent.EXTRA_STREAM, uri)
            clipData = ClipData.newUri(context.contentResolver, file.name, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        val chooser = Intent.createChooser(send, title).apply {
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            clipData = send.clipData
            if (context !is Activity) addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(chooser)
    }
}
