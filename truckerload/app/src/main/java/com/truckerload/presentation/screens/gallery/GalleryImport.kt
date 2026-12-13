package com.truckerload.presentation.screens.gallery

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import android.webkit.MimeTypeMap
import com.truckerload.data.repository.PhotoRepository
import com.truckerload.data.repository.ScanRepository
import com.truckerload.utils.MediaStorage
import java.io.File

private const val MAX_BASE_LENGTH = 40
private const val MAX_EXTENSION_LENGTH = 5
private const val PDF_MIME = "application/pdf"

/**
 * Stored file name for an imported file: "import_<time>_<n>_<name>.<ext>". The time and the
 * index keep two files with the same display name from overwriting each other.
 */
@Suppress("MaxLineLength")
internal fun galleryImportName(displayName: String?, mimeType: String?, nowMillis: Long, index: Int, kind: GalleryKind): String {
    val raw = displayName.orEmpty().trim()
    val dot = raw.lastIndexOf('.')
    val fromName = if (dot > 0) raw.substring(dot + 1).lowercase() else ""
    val base = (if (dot > 0) raw.substring(0, dot) else raw)
        .replace(Regex("[^A-Za-z0-9_-]+"), "_")
        .trim('_')
        .take(MAX_BASE_LENGTH)
        .ifEmpty { "file" }
    val extension = when {
        fromName.length in 1..MAX_EXTENSION_LENGTH && fromName.all { it.isLetterOrDigit() } -> fromName
        mimeType == PDF_MIME -> "pdf"
        mimeType == "image/png" -> "png"
        mimeType == "image/webp" -> "webp"
        else -> if (kind == GalleryKind.SCANS && mimeType == null) "pdf" else "jpg"
    }
    return "import_${nowMillis}_${index}_$base.$extension"
}

/** Copies picked files into the app's photos or scans folder and saves a row for each. Blocking I/O. */
internal suspend fun importIntoGallery(
    context: Context,
    uris: List<Uri>,
    kind: GalleryKind,
    photos: PhotoRepository,
    scans: ScanRepository,
): Int {
    val resolver = context.contentResolver
    val dir = if (kind == GalleryKind.PHOTOS) MediaStorage.photosDir(context) else MediaStorage.scansDir(context)
    val now = System.currentTimeMillis()
    var saved = 0
    uris.forEachIndexed { index, uri ->
        val mime = resolver.getType(uri) ?: MimeTypeMap.getSingleton().getMimeTypeFromExtension(
            MimeTypeMap.getFileExtensionFromUrl(uri.toString()),
        )
        val displayName = runCatching {
            resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                if (c.moveToFirst()) c.getString(0) else null
            }
        }.getOrNull()
        val name = galleryImportName(displayName, mime, now, index, kind)
        val target = File(dir, name)
        val copied = runCatching {
            resolver.openInputStream(uri)?.use { input -> target.outputStream().use { input.copyTo(it) } } != null
        }.getOrDefault(false)
        if (!copied || target.length() == 0L) {
            target.delete()
            return@forEachIndexed
        }
        if (kind == GalleryKind.PHOTOS) {
            photos.savePhoto(
                fileName = name,
                filePath = target.absolutePath,
                latitude = 0.0,
                longitude = 0.0,
                city = "",
                state = "",
                zipCode = "",
                timestamp = now,
            )
        } else {
            scans.saveScan(
                fileName = name,
                filePath = target.absolutePath,
                timestamp = now,
                fileSizeBytes = target.length(),
                pageCount = 1,
                ocrText = "",
            )
        }
        saved++
    }
    return saved
}
