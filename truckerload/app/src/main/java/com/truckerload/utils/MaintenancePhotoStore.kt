package com.truckerload.utils

import android.content.Context
import android.net.Uri
import java.io.File
import java.util.UUID

/**
 * Copies camera/gallery images for a service visit into app-private storage (`filesDir/receipts`,
 * the folder older maintenance receipts already use). Pictures are only stored, never recognized.
 */
object MaintenancePhotoStore {
    private const val DIR = "receipts"

    fun dir(context: Context): File = File(context.applicationContext.filesDir, DIR).also { it.mkdirs() }

    fun createCameraCaptureFile(context: Context): File = File(dir(context), "capture_${UUID.randomUUID()}.jpg")

    /** Copies [source] into [dir] and returns the new absolute path, or null if it cannot be read. */
    fun persistFromUri(context: Context, source: Uri): String? {
        val app = context.applicationContext
        return runCatching {
            val dest = File(
                dir(app),
                "visit_${UUID.randomUUID()}.${extensionFor(app.contentResolver.getType(source), source)}",
            )
            val opened = app.contentResolver.openInputStream(source)?.use { input ->
                dest.outputStream().use { output -> input.copyTo(output) }
                true
            } ?: false
            if (!opened || dest.length() <= 0L) {
                dest.delete()
                null
            } else {
                dest.absolutePath
            }
        }.getOrNull()
    }

    /** Deletes [path] when it is a file under app-private storage. Anything else is left alone. */
    fun deleteIfManaged(context: Context, path: String?) {
        if (path.isNullOrBlank()) return
        runCatching {
            val file = File(path).canonicalFile
            val root = context.applicationContext.filesDir.canonicalFile
            if (file.startsWith(root) && file.isFile) file.delete()
        }
    }

    internal fun extensionFor(mime: String?, uri: android.net.Uri? = null): String {
        val m = mime?.lowercase().orEmpty()
        val name = uri?.lastPathSegment.orEmpty().lowercase()
        return when {
            m.contains("pdf") || name.endsWith(".pdf") -> "pdf"
            m.contains("png") -> "png"
            m.contains("webp") -> "webp"
            else -> "jpg"
        }
    }
}
