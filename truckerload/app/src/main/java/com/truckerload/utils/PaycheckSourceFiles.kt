package com.truckerload.utils

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.OpenableColumns
import androidx.core.content.FileProvider
import com.truckerload.R
import com.truckerload.domain.paycheck.PaycheckSourceFileNames
import java.io.File
import java.util.UUID

/** Copies settlement PDFs/photos into app-private storage so the journal can reopen them. */
object PaycheckSourceFiles {

    const val DIR = "paychecks"

    fun copyFromUri(context: Context, uri: Uri, displayName: String?): String? {
        val name = PaycheckSourceFileNames.sanitize(
            displayName?.takeIf { it.isNotBlank() } ?: displayName(context, uri),
        )
        return try {
            context.contentResolver.openInputStream(uri)?.use { input ->
                writeBytes(context, input.readBytes(), name)
            }
        } catch (e: java.io.IOException) {
            logFailure("PaycheckSource", "copy from uri failed", e)
            null
        } catch (e: SecurityException) {
            logFailure("PaycheckSource", "copy from uri failed", e)
            null
        }
    }

    fun copyFromBytes(context: Context, bytes: ByteArray, displayName: String?): String? {
        if (bytes.isEmpty()) return null
        val name = PaycheckSourceFileNames.sanitize(displayName)
        return writeBytes(context, bytes, name)
    }

    private fun writeBytes(context: Context, bytes: ByteArray, sanitizedName: String): String? {
        if (bytes.isEmpty()) return null
        val dir = File(context.filesDir, DIR).apply { mkdirs() }
        val dest = File(dir, "${UUID.randomUUID()}_$sanitizedName")
        return try {
            dest.outputStream().use { output -> output.write(bytes) }
            if (!dest.exists() || dest.length() == 0L) {
                dest.delete()
                return null
            }
            "$DIR/${dest.name}"
        } catch (e: java.io.IOException) {
            logFailure("PaycheckSource", "write failed", e)
            dest.delete()
            null
        } catch (e: SecurityException) {
            logFailure("PaycheckSource", "write failed", e)
            dest.delete()
            null
        }
    }

    fun displayName(context: Context, uri: Uri): String {
        val fromProvider = runCatching {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
                ?.use { cursor ->
                    if (cursor.moveToFirst() && cursor.columnCount > 0) cursor.getString(0) else null
                }
        }.getOrNull()
        return fromProvider ?: uri.lastPathSegment?.substringAfterLast('/').orEmpty()
    }

    fun file(context: Context, relativePath: String?): File? {
        val path = relativePath?.trim().orEmpty()
        if (path.isEmpty() || path.contains("..")) return null
        val file = File(context.filesDir, path)
        val root = File(context.filesDir, DIR).canonicalFile
        val canonical = runCatching { file.canonicalFile }.getOrNull() ?: return null
        if (!canonical.path.startsWith(root.path)) return null
        return canonical
    }

    fun exists(context: Context, relativePath: String?): Boolean =
        file(context, relativePath)?.exists() == true

    fun delete(context: Context, relativePath: String?) {
        file(context, relativePath)?.delete()
    }

    fun open(context: Context, relativePath: String?, displayName: String?): Boolean {
        val file = file(context, relativePath)?.takeIf { it.exists() } ?: return false
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        return openUri(context, uri, displayName ?: file.name)
    }

    fun openUri(context: Context, uri: Uri, displayName: String?): Boolean {
        val mime = context.contentResolver.getType(uri)
            ?: PaycheckSourceFileNames.mimeType(displayName.orEmpty())
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, mime)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            if (context !is Activity) addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return try {
            context.startActivity(
                Intent.createChooser(intent, context.getString(R.string.paycheck_open_file)),
            )
            true
        } catch (_: ActivityNotFoundException) {
            false
        } catch (e: SecurityException) {
            logFailure("PaycheckSource", "open failed", e)
            false
        }
    }

    fun takePersistableRead(context: Context, uri: Uri) {
        runCatching {
            context.contentResolver.takePersistableUriPermission(
                uri,
                Intent.FLAG_GRANT_READ_URI_PERMISSION,
            )
        }
    }

    /** Cache copy used until the driver taps Save. Not the permanent `paychecks/` file. */
    const val MAX_IMPORT_BYTES: Long = 25L * 1024L * 1024L

    private const val TEMP_DIR = "paycheck-import"
    private const val COPY_BUFFER = 8192

    sealed class StagedImport {
        data class Ready(val file: File) : StagedImport()
        data object TooLarge : StagedImport()
        data object Failed : StagedImport()
    }

    fun declaredSize(context: Context, uri: Uri): Long? = runCatching {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.SIZE), null, null, null)
            ?.use { cursor ->
                if (cursor.moveToFirst() && !cursor.isNull(0)) cursor.getLong(0).takeIf { it >= 0L } else null
            }
    }.getOrNull()

    fun stageImport(context: Context, uri: Uri, displayName: String?, maxBytes: Long = MAX_IMPORT_BYTES): StagedImport {
        val declared = declaredSize(context, uri)
        val name = PaycheckSourceFileNames.sanitize(
            displayName?.takeIf { it.isNotBlank() } ?: displayName(context, uri),
        )
        val dir = File(context.cacheDir, TEMP_DIR).apply { mkdirs() }
        val dest = File(dir, "${UUID.randomUUID()}_$name")
        val staged = if (declared != null && declared > maxBytes) {
            StreamWrite.TOO_LARGE
        } else {
            runCatching { copyCapped(context, uri, dest, maxBytes) }.getOrElse { error ->
                logFailure("PaycheckSource", "stage import failed", error)
                StreamWrite.FAILED
            }
        }
        return finishStage(dest, staged)
    }

    private fun finishStage(dest: File, staged: StreamWrite): StagedImport = when (staged) {
        StreamWrite.TOO_LARGE -> {
            dest.delete()
            StagedImport.TooLarge
        }

        StreamWrite.FAILED -> {
            dest.delete()
            StagedImport.Failed
        }

        StreamWrite.OK -> if (dest.exists() && dest.length() > 0L) {
            StagedImport.Ready(dest)
        } else {
            dest.delete()
            StagedImport.Failed
        }
    }

    /** Moves a staged cache file into permanent paycheck storage. */
    fun promoteStaged(context: Context, staged: File, displayName: String?): String? {
        val root = File(context.cacheDir, TEMP_DIR).canonicalFile
        val canonical = runCatching { staged.canonicalFile }.getOrNull()
        val allowed = canonical != null &&
            canonical.path.startsWith(root.path) &&
            canonical.isFile &&
            canonical.length() > 0L &&
            canonical.length() <= MAX_IMPORT_BYTES
        val name = PaycheckSourceFileNames.sanitize(displayName ?: canonical?.name.orEmpty())
        return if (!allowed || canonical == null) {
            null
        } else {
            runCatching {
                canonical.inputStream().use { input -> writeStream(context, input, name) }
            }.getOrElse { error ->
                logFailure("PaycheckSource", "promote staged failed", error)
                null
            }
        }
    }

    private enum class StreamWrite { OK, TOO_LARGE, FAILED }

    private fun copyCapped(context: Context, uri: Uri, dest: File, maxBytes: Long): StreamWrite {
        val input = context.contentResolver.openInputStream(uri) ?: return StreamWrite.FAILED
        return input.use { stream -> writeCapped(stream, dest, maxBytes) }
    }

    private fun writeCapped(input: java.io.InputStream, dest: File, maxBytes: Long): StreamWrite {
        dest.outputStream().use { output ->
            val buffer = ByteArray(COPY_BUFFER)
            var total = 0L
            while (true) {
                val read = input.read(buffer)
                if (read < 0) return StreamWrite.OK
                total += read
                if (total > maxBytes) return StreamWrite.TOO_LARGE
                output.write(buffer, 0, read)
            }
        }
    }

    private fun writeStream(context: Context, input: java.io.InputStream, sanitizedName: String): String? {
        val dir = File(context.filesDir, DIR).apply { mkdirs() }
        val dest = File(dir, "${UUID.randomUUID()}_$sanitizedName")
        return try {
            val wrote = writeCapped(input, dest, MAX_IMPORT_BYTES)
            if (wrote != StreamWrite.OK || !dest.exists() || dest.length() == 0L) {
                dest.delete()
                null
            } else {
                "$DIR/${dest.name}"
            }
        } catch (e: java.io.IOException) {
            logFailure("PaycheckSource", "write failed", e)
            dest.delete()
            null
        } catch (e: SecurityException) {
            logFailure("PaycheckSource", "write failed", e)
            dest.delete()
            null
        }
    }
}
