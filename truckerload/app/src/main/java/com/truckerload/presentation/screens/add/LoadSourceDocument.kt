package com.truckerload.presentation.screens.add

import android.content.Context
import android.net.Uri
import androidx.core.net.toUri
import com.truckerload.data.repository.ScanRepository
import com.truckerload.domain.model.ScanDocumentCategory
import com.truckerload.utils.MediaNames
import com.truckerload.utils.MediaStorage
import java.io.File
import java.io.IOException
import java.util.Locale

/**
 * Keeps the rate confirmation a load was imported from (photo, PDF or broker file). On save the
 * file is copied into app storage under a bare `scan_` / `rcpt_` / `doc_` name and filed as a
 * LOAD document linked to the load, so it survives for rate and detention disputes and backups.
 */
internal class LoadSourceDocument(private val context: Context) {
    private data class Staged(val uri: String, val mimeType: String?, val displayName: String?)

    @Volatile
    private var staged: Staged? = null

    fun stage(uri: Uri, mimeType: String?, displayName: String?) {
        staged = Staged(uri.toString(), mimeType, displayName)
    }

    fun clear() {
        staged = null
    }

    /** Copies the staged file and links it to [loadId]. Returns the bare file name, or null. */
    @Suppress("ReturnCount")
    suspend fun attach(loadId: String, ocrText: String, scans: ScanRepository?): String? {
        val current = staged ?: return null
        staged = null
        if (scans == null) return null
        // A scan handed over from the Scanner is already in Documents: link it, do not copy it again.
        val scannedName = scannerFileName(current.uri)
        if (scannedName != null && scans.linkByFileName(scannedName, loadId)) return scannedName
        val ext = extensionOf(current)
        val prefix = when (ext) {
            "pdf" -> "scan"
            "jpg", "jpeg", "png", "webp", "heic", "heif" -> "rcpt"
            else -> "doc"
        }
        val name = MediaNames.bare(prefix, ext)
        val dest = File(MediaStorage.scansDir(context), name)
        val copied = try {
            context.contentResolver.openInputStream(current.uri.toUri())?.use { input ->
                dest.outputStream().use { input.copyTo(it) }
            } != null
        } catch (_: IOException) {
            false
        } catch (_: SecurityException) {
            false
        }
        if (!copied || dest.length() <= 0L) {
            dest.delete()
            return null
        }
        scans.saveScan(
            fileName = name,
            filePath = dest.absolutePath,
            timestamp = System.currentTimeMillis(),
            fileSizeBytes = dest.length(),
            pageCount = 1,
            ocrText = ocrText,
            loadId = loadId,
            category = ScanDocumentCategory.LOAD.name,
        )
        return name
    }

    private fun scannerFileName(uri: String): String? {
        val parsed = uri.toUri()
        val segments = parsed.pathSegments
        val ours = parsed.authority == "${context.packageName}.fileprovider"
        return if (ours && segments.size == 2 && segments[0] == SCANS_PROVIDER_ROOT) segments[1] else null
    }

    private fun extensionOf(doc: Staged): String {
        val mime = doc.mimeType?.lowercase(Locale.US).orEmpty()
        val fromName = doc.displayName?.substringAfterLast('.', "")?.lowercase(Locale.US).orEmpty()
        return when {
            mime.contains("pdf") -> "pdf"
            mime.contains("png") -> "png"
            mime.contains("webp") -> "webp"
            mime.startsWith("image/") -> "jpg"
            fromName.length in 1..MAX_EXT && fromName.all { it.isLetterOrDigit() } -> fromName
            else -> "bin"
        }
    }

    private companion object {
        const val MAX_EXT = 5
        const val SCANS_PROVIDER_ROOT = "scans_private"
    }
}
