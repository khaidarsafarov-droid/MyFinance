package com.truckerload.utils.pdf

import android.app.Activity
import android.content.ClipData
import android.content.Context
import android.content.Intent
import androidx.core.content.FileProvider
import com.truckerload.R
import kotlinx.coroutines.Dispatchers.IO
import kotlinx.coroutines.withContext
import java.io.File
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * Manages temporary preview PDFs under cacheDir/exports/pdf_preview/ (covered by exports_cache
 * in file_paths.xml) and launches the Android share sheet with proper FileProvider + ClipData grants.
 */
object PdfShareFiles {

    const val MIME_PDF = "application/pdf"
    private const val PREVIEW_SUBDIR = "exports/pdf_preview"
    private const val STALE_AGE_MS = 3_600_000L
    private val stamp: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyyMMdd_HHmm", Locale.US)
    private val unsafeSlugChars = Regex("[^A-Za-z0-9_-]+")

    suspend fun writePreviewPdf(context: Context, fileBaseName: String, bytes: ByteArray): File = withContext(IO) {
        val dir = File(context.cacheDir, PREVIEW_SUBDIR).apply { mkdirs() }
        cleanStale(dir)
        val safeBase = slug(fileBaseName)
        val name = "${safeBase}_${LocalDateTime.now().format(stamp)}.pdf"
        File(dir, name).apply { writeBytes(bytes) }
    }

    fun sharePdf(
        context: Context,
        file: File,
        subject: String = file.nameWithoutExtension,
        body: String = "",
        chooserTitle: String = context.getString(R.string.pdf_preview_share),
    ) {
        if (!file.exists()) return
        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            file,
        )
        val send = Intent(Intent.ACTION_SEND).apply {
            type = MIME_PDF
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, subject)
            if (body.isNotBlank()) putExtra(Intent.EXTRA_TEXT, body)
            clipData = ClipData.newUri(context.contentResolver, file.name, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        val chooser = Intent.createChooser(send, chooserTitle).apply {
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            clipData = send.clipData
            if (context !is Activity) addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(chooser)
    }

    private fun cleanStale(dir: File) {
        val cutoff = System.currentTimeMillis() - STALE_AGE_MS
        dir.listFiles()?.forEach { child ->
            if (child.isFile && child.lastModified() < cutoff) {
                runCatching { child.delete() }
            }
        }
    }

    private fun slug(raw: String): String = raw.replace(unsafeSlugChars, "_").trim('_').ifBlank { "TruckoRig_Report" }
}
