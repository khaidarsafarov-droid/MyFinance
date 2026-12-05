package com.truckerload.share

import android.content.Context
import android.net.Uri
import androidx.core.content.FileProvider
import com.truckerload.domain.share.FuelFileTypes
import com.truckerload.domain.share.SharePayloadPolicy
import java.io.File
import java.io.FileOutputStream
import java.io.InputStream
import java.util.UUID

/** Copies a shared URI into app cache before the temporary read grant ends. */
internal object SharedImportFiles {

    private const val DIR = "shared-import"
    private const val BUFFER = 64 * 1024

    fun copyUri(context: Context, uri: Uri, displayName: String): File? {
        val dest = destination(context, displayName)
        val wrote = runCatching {
            context.contentResolver.openInputStream(uri)?.use { input -> writeCapped(input, dest) } ?: false
        }.getOrDefault(false)
        return kept(dest, wrote)
    }

    fun copyFile(context: Context, source: File, displayName: String): File? {
        if (!source.isFile) return null
        val dest = destination(context, displayName)
        val wrote = runCatching {
            source.inputStream().use { input -> writeCapped(input, dest) }
        }.getOrDefault(false)
        return kept(dest, wrote)
    }

    fun writeText(context: Context, text: String, displayName: String): File? {
        val bytes = text.toByteArray(Charsets.UTF_8)
        if (bytes.isEmpty() || bytes.size.toLong() > SharePayloadPolicy.MAX_FILE_BYTES) return null
        val dest = destination(context, displayName.ifBlank { "shared.txt" })
        val wrote = runCatching {
            dest.writeBytes(bytes)
            true
        }.getOrDefault(false)
        return kept(dest, wrote)
    }

    fun contentUri(context: Context, file: File): Uri {
        val authority = "${context.packageName}.fileprovider"
        return FileProvider.getUriForFile(context, authority, file)
    }

    private fun destination(context: Context, displayName: String): File {
        val dir = File(context.cacheDir, DIR).apply { mkdirs() }
        val ext = FuelFileTypes.extension(displayName) ?: "bin"
        return File(dir, "import-${UUID.randomUUID()}.$ext")
    }

    private fun kept(dest: File, wrote: Boolean): File? {
        if (!wrote || !dest.isFile || dest.length() <= 0L) {
            dest.delete()
            return null
        }
        return dest
    }

    private fun writeCapped(input: InputStream, dest: File): Boolean {
        var total = 0L
        var overflow = false
        FileOutputStream(dest).use { output ->
            val buffer = ByteArray(BUFFER)
            while (!overflow) {
                val read = input.read(buffer)
                if (read < 0) break
                total += read
                overflow = total > SharePayloadPolicy.MAX_FILE_BYTES
                if (!overflow) output.write(buffer, 0, read)
            }
        }
        if (overflow) dest.delete()
        return !overflow && total > 0L
    }
}
