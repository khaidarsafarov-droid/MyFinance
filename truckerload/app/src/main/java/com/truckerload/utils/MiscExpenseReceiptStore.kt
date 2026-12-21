package com.truckerload.utils

import android.content.Context
import android.net.Uri
import com.truckerload.domain.finance.FinanceDates
import java.io.File
import java.util.UUID

/**
 * Copies a camera/gallery image into app-private storage so misc-expense
 * receipts survive cache cleanup and can be shared later with a company.
 */
object MiscExpenseReceiptStore {
    private const val DIR = "misc_receipts"

    fun dir(context: Context): File =
        File(context.applicationContext.filesDir, DIR).also { it.mkdirs() }

    fun createCameraCaptureFile(context: Context): File =
        File(dir(context), "capture_${UUID.randomUUID()}.jpg")

    /**
     * Persists [source] into [DIR] and returns the absolute path, or null on failure.
     * Does not delete [previousPath] — caller decides when to remove the old file.
     */
    fun persistFromUri(
        context: Context,
        source: Uri,
        previousPath: String? = null,
    ): String? {
        val app = context.applicationContext
        return runCatching {
            val ext = guessExtension(app, source)
            val dest = File(dir(app), "receipt_${UUID.randomUUID()}.$ext")
            app.contentResolver.openInputStream(source)?.use { input ->
                dest.outputStream().use { output -> input.copyTo(output) }
            } ?: return null
            if (dest.length() <= 0L) {
                dest.delete()
                return null
            }
            deleteIfManaged(app, previousPath)
            dest.absolutePath
        }.getOrNull()
    }

    /**
     * Persists [source] under a bare `<prefix>_<yyyyMMdd>_<HHmmss>_<6hex>.<ext>` name and returns
     * that name (not a path), or null on failure. [resolve] finds it again.
     */
    fun persistBareName(context: Context, source: Uri, prefix: String): String? {
        val path = persistFromUri(context, source) ?: return null
        val file = File(path)
        val name = MediaNames.bare(prefix, file.extension.ifBlank { "jpg" })
        val target = File(file.parentFile, name)
        return if (file.renameTo(target)) name else file.name
    }

    /** Restored backup photos land here (see BackupMediaPlacer); the resolver also looks there. */
    private const val RESTORED_DIR = "photos"

    /**
     * The one resolver: a bare receipt [name] -> file in the receipts directory (or the restore
     * photos directory). Any directory or `file://` prefix is stripped first.
     */
    @Suppress("ReturnCount")
    fun resolve(context: Context, name: String?): File? {
        val bare = FinanceDates.receiptName(name) ?: return null
        val app = context.applicationContext
        val primary = File(dir(app), bare)
        if (primary.isFile) return primary
        val restored = File(File(app.filesDir, RESTORED_DIR), bare)
        return if (restored.isFile) restored else primary
    }

    /** Absolute path for the UI, or null when there is no receipt. */
    fun pathOf(context: Context, name: String?): String? = resolve(context, name)?.absolutePath

    fun deleteByName(context: Context, name: String?) = deleteIfManaged(context, pathOf(context, name))

    fun deleteIfManaged(context: Context, path: String?) {
        if (path.isNullOrBlank()) return
        val file = File(path)
        val root = dir(context).canonicalFile
        val restoredRoot = File(context.applicationContext.filesDir, RESTORED_DIR).canonicalFile
        runCatching {
            val canonical = file.canonicalFile
            if ((canonical.startsWith(root) || canonical.startsWith(restoredRoot)) && file.isFile) {
                file.delete()
            }
        }
    }

    private fun guessExtension(context: Context, uri: Uri): String {
        val mime = context.contentResolver.getType(uri)?.lowercase().orEmpty()
        val name = uri.lastPathSegment.orEmpty().lowercase()
        return when {
            mime.contains("pdf") || name.endsWith(".pdf") -> "pdf"
            mime.contains("png") -> "png"
            mime.contains("webp") -> "webp"
            mime.contains("heic") || mime.contains("heif") -> "jpg"
            else -> "jpg"
        }
    }
}
