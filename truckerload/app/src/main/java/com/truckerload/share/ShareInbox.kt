package com.truckerload.share

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import com.truckerload.domain.share.DeclaredMime
import com.truckerload.domain.share.ShareFileFormats
import com.truckerload.domain.share.SharePayloadPolicy
import com.truckerload.domain.share.SharedFileFormat
import java.io.File
import java.io.FileOutputStream
import java.security.MessageDigest

internal sealed class ShareCopy {
    data class Ok(val file: File, val mime: String, val hash: String, val label: String, val format: SharedFileFormat) :
        ShareCopy()

    data object TooLarge : ShareCopy()
    data object Rejected : ShareCopy()

    /** Octet-stream whose name is not xlsx, xls, csv, or pdf. */
    data object Unsupported : ShareCopy()
}

/**
 * Copies a content URI into app cache before the temporary read grant ends.
 */
internal class ShareInbox(private val context: Context) {

    private val dir = File(context.cacheDir, "share-inbox")
    private var spentBytes = 0L

    fun prepare() {
        spentBytes = 0L
        dir.mkdirs()
        dir.listFiles()?.forEach { file ->
            if (file.name == KEPT_DIR) return@forEach
            file.delete()
        }
    }

    /** Copies a staged file out of the inbox so the next share does not delete it. */
    fun keep(source: File, displayName: String, mime: String): File {
        val kept = File(dir, KEPT_DIR)
        kept.mkdirs()
        val ext = SharePayloadPolicy.extensionFor(mime)
        val safe = SharePayloadPolicy.displayLabel(displayName).replace(' ', '_')
        val named = if (safe.endsWith(".$ext", ignoreCase = true)) safe else "$safe.$ext"
        val dest = File(kept, "${source.nameWithoutExtension.take(NAME_PREFIX)}-$named")
        source.copyTo(dest, overwrite = true)
        return dest
    }

    fun copy(uri: Uri, index: Int, intentMime: String?): ShareCopy {
        val announced = announcedSize(uri)
        if (announced != null && announced > SharePayloadPolicy.MAX_FILE_BYTES) return ShareCopy.TooLarge
        if (announced != null && spentBytes + announced > SharePayloadPolicy.MAX_TOTAL_BYTES) {
            return ShareCopy.TooLarge
        }
        val rawName = displayName(uri)
        val label = SharePayloadPolicy.displayLabel(rawName)
        val mime = when (
            val chosen = SharePayloadPolicy.chooseDeclaredMime(
                intentMime,
                resolverMime(uri),
                rawName,
                uri.toString(),
            )
        ) {
            is DeclaredMime.Use -> chosen.mime
            DeclaredMime.OctetRejected -> return ShareCopy.Unsupported
            DeclaredMime.Rejected -> return ShareCopy.Rejected
        }
        val dest = File(dir, "${SharePayloadPolicy.storageStem(index)}.${SharePayloadPolicy.extensionFor(mime)}")
        val written = writeBounded(uri, dest)
        if (written == null) {
            dest.delete()
            return ShareCopy.Rejected
        }
        if (written.overflow || written.total <= 0L) {
            dest.delete()
            return if (written.overflow) ShareCopy.TooLarge else ShareCopy.Rejected
        }
        if (!SharePayloadPolicy.mimeAgrees(mime, SharePayloadPolicy.sniff(written.header))) {
            dest.delete()
            return ShareCopy.Rejected
        }
        spentBytes += written.total
        return ShareCopy.Ok(
            file = dest,
            mime = mime,
            hash = written.hash,
            label = label,
            format = ShareFileFormats.detect(mime, rawName ?: label, uri.toString(), written.header),
        )
    }

    private fun writeBounded(uri: Uri, dest: File): BoundedWrite? {
        val digest = MessageDigest.getInstance("SHA-256")
        val header = ByteArray(HEADER_BYTES)
        var headerLen = 0
        var total = 0L
        var overflow = false
        val copied = runCatching {
            context.contentResolver.openInputStream(uri)?.use { input ->
                FileOutputStream(dest).use { output ->
                    val buffer = ByteArray(COPY_CHUNK)
                    var read = input.read(buffer)
                    while (read >= 0) {
                        total += read
                        val overFile = total > SharePayloadPolicy.MAX_FILE_BYTES
                        val overBatch = spentBytes + total > SharePayloadPolicy.MAX_TOTAL_BYTES
                        if (overFile || overBatch) {
                            overflow = true
                            return@use false
                        }
                        if (headerLen < header.size) {
                            val take = minOf(read, header.size - headerLen)
                            buffer.copyInto(header, headerLen, 0, take)
                            headerLen += take
                        }
                        digest.update(buffer, 0, read)
                        output.write(buffer, 0, read)
                        read = input.read(buffer)
                    }
                    true
                }
            } ?: false
        }.getOrDefault(false)
        if (!copied && !overflow) return null
        return BoundedWrite(
            total = total,
            overflow = overflow,
            header = header.copyOf(headerLen),
            hash = digest.digest().joinToString("") { byte -> "%02x".format(byte) },
        )
    }

    private fun resolverMime(uri: Uri): String? = runCatching { context.contentResolver.getType(uri) }.getOrNull()

    private fun announcedSize(uri: Uri): Long? = runCatching {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.SIZE), null, null, null)
            ?.use { cursor ->
                if (!cursor.moveToFirst()) return@use null
                val index = cursor.getColumnIndex(OpenableColumns.SIZE)
                if (index < 0 || cursor.isNull(index)) null else cursor.getLong(index).takeIf { it >= 0L }
            }
    }.getOrNull()

    private data class BoundedWrite(val total: Long, val overflow: Boolean, val header: ByteArray, val hash: String)

    private companion object {
        const val KEPT_DIR = "kept"
        const val HEADER_BYTES = 64
        const val COPY_CHUNK = 65_536
        const val NAME_PREFIX = 12
    }

    private fun displayName(uri: Uri): String? = runCatching {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
            ?.use { cursor ->
                if (!cursor.moveToFirst()) return@use null
                cursor.getString(0)
            }
    }.getOrNull()
}
