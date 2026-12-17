package com.truckerload.presentation.screens.settings

import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.StatFs
import android.os.storage.StorageManager
import androidx.annotation.RequiresApi
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.truckerload.data.backup.BackupArchive
import com.truckerload.data.backup.BackupRestoreErrors
import com.truckerload.data.backup.BackupRestoreException
import com.truckerload.data.backup.BackupRestorePreview
import com.truckerload.data.local.AppDatabase
import com.truckerload.data.preferences.AuthStore
import com.truckerload.utils.BackupService
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.InputStream
import java.io.OutputStream
import javax.inject.Inject

/**
 * Restore lives here so a screen rotation does not cancel the copy or drop the preview.
 * The picked file is copied into the cache before the preview is shown.
 */
@HiltViewModel
class BackupRestoreViewModel @Inject constructor(@ApplicationContext private val appContext: Context) : ViewModel() {

    sealed interface Prompt {
        data object Idle : Prompt
        data object Reading : Prompt
        data class Ready(val path: String, val preview: BackupRestorePreview) : Prompt
        data class Unbound(val path: String, val preview: BackupRestorePreview) : Prompt
        data object Running : Prompt
        data class Finished(val message: String, val isError: Boolean = false) : Prompt
    }

    private val _prompt = MutableStateFlow<Prompt>(Prompt.Idle)
    val prompt: StateFlow<Prompt> = _prompt.asStateFlow()

    fun preview(uri: Uri) {
        if (_prompt.value is Prompt.Reading || _prompt.value is Prompt.Running) return
        viewModelScope.launch {
            _prompt.value = Prompt.Reading
            val staged = withContext(Dispatchers.IO) { stage(uri) }
            _prompt.value = staged.fold(
                onSuccess = { file -> readyOrFinished(file) },
                onFailure = { error ->
                    Prompt.Finished(BackupRestoreErrors.userMessage(appContext, error), isError = true)
                },
            )
        }
    }

    fun confirm(allowUnbound: Boolean = false) {
        val current = _prompt.value
        val path = when {
            current is Prompt.Ready -> current.path
            current is Prompt.Unbound && allowUnbound -> current.path
            else -> null
        }
        val preview = when (current) {
            is Prompt.Ready -> current.preview
            is Prompt.Unbound -> current.preview
            else -> null
        }
        if (path == null || preview == null) return
        if (preview.unbound && !allowUnbound) {
            // Ask before unpacking: otherwise the zip is unpacked, rolled back and unpacked again (5#17).
            _prompt.value = Prompt.Unbound(path, preview)
            return
        }
        viewModelScope.launch {
            _prompt.value = Prompt.Running
            val result = withContext(Dispatchers.IO) {
                BackupService.restoreFromUri(
                    appContext,
                    Uri.fromFile(File(path)),
                    allowUnboundAccount = allowUnbound,
                )
            }
            _prompt.value = result.fold(
                onSuccess = { message ->
                    File(path).delete()
                    Prompt.Finished(message)
                },
                onFailure = { error ->
                    if (error is BackupRestoreException.UnboundAccount) {
                        Prompt.Unbound(path, preview)
                    } else {
                        File(path).delete()
                        Prompt.Finished(BackupRestoreErrors.userMessage(appContext, error), isError = true)
                    }
                },
            )
        }
    }

    /** Closes the preview. A restore that already started keeps running. */
    fun dismiss() {
        when (val current = _prompt.value) {
            is Prompt.Ready -> {
                File(current.path).delete()
                _prompt.value = Prompt.Idle
            }

            is Prompt.Unbound -> {
                File(current.path).delete()
                _prompt.value = Prompt.Idle
            }

            is Prompt.Finished -> _prompt.value = Prompt.Idle

            else -> Unit
        }
    }

    private suspend fun readyOrFinished(file: File): Prompt = BackupService.peekFile(file).fold(
        onSuccess = { preview -> Prompt.Ready(file.absolutePath, withLocalFacts(preview)) },
        onFailure = { error ->
            file.delete()
            Prompt.Finished(BackupRestoreErrors.userMessage(appContext, error), isError = true)
        },
    )

    /** Foreign account and "journal here is newer" are checked before anything is unpacked. */
    private suspend fun withLocalFacts(preview: BackupRestorePreview) = withContext(Dispatchers.IO) {
        val activeId = AuthStore(appContext).currentUserIdOrNull()
        val foreign = !preview.accountId.isNullOrBlank() && !activeId.isNullOrBlank() && preview.accountId != activeId
        val newest = runCatching { AppDatabase.getInstanceForActiveUser(appContext)?.loadDao()?.newestUpdatedAt() }
            .getOrNull()
        val localNewer = newest != null && preview.exportedAtMillis > 0 && newest > preview.exportedAtMillis
        preview.copy(unbound = preview.unbound || foreign, localNewer = localNewer)
    }

    private fun stage(uri: Uri): Result<File> = runCatching {
        val staged = File(appContext.cacheDir, "pending-restore.bin")
        val input = appContext.contentResolver.openInputStream(uri)
            ?: throw BackupRestoreException.ReadFailed()
        copyCapped(input, staged)
        staged
    }

    private fun copyCapped(input: InputStream, dest: File) {
        input.use { source ->
            dest.outputStream().use { output -> writeCapped(source, output, dest) }
        }
    }

    private fun writeCapped(source: InputStream, output: OutputStream, dest: File) {
        val buffer = ByteArray(COPY_BUFFER)
        var total = 0L
        var limit = RestoreStagingLimit.JSON_MAX_BYTES
        var sniffed = false
        while (true) {
            val count = source.read(buffer)
            if (count < 0) break
            if (!sniffed && count > 0) {
                sniffed = true
                // GB-137 area 5 #2: a .zip carries photos and scans; only its backup.json is capped at
                // 32 MB (BackupArchive.readJson). The archive itself is bounded by free space.
                limit = RestoreStagingLimit.maxBytes(
                    isZip = BackupArchive.isZip(buffer.copyOf(count)),
                    usableBytes = cacheFreeBytes(),
                )
            }
            total += count
            if (total > limit) {
                dest.delete()
                throw BackupRestoreException.TooLarge()
            }
            output.write(buffer, 0, count)
        }
    }

    /** Free bytes for staging, counting cache the system can clear for us (API 26+). */
    private fun cacheFreeBytes(): Long {
        val dir = appContext.cacheDir
        val allocatable = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) allocatableBytes(dir) else null
        return allocatable ?: StatFs(dir.path).availableBytes
    }

    @RequiresApi(Build.VERSION_CODES.O)
    private fun allocatableBytes(dir: File): Long? {
        val storage = appContext.getSystemService(StorageManager::class.java)
        return storage?.let { runCatching { it.getAllocatableBytes(it.getUuidForPath(dir)) }.getOrNull() }
    }

    private companion object {
        const val COPY_BUFFER = 8192
    }
}

/** How much of a picked restore file may be copied into the cache before restoring. */
internal object RestoreStagingLimit {
    /** A plain JSON backup (and the backup.json inside a .zip) stays capped at 32 MB. */
    const val JSON_MAX_BYTES: Long = 32L * 1024 * 1024

    /** Upper bound for a .zip with media, so a broken picker stream cannot fill the disk. */
    const val ZIP_MAX_BYTES: Long = 2L * 1024 * 1024 * 1024

    fun maxBytes(isZip: Boolean, usableBytes: Long): Long {
        if (!isZip) return JSON_MAX_BYTES
        val room = (usableBytes - BackupArchive.MIN_FREE_BYTES).coerceAtLeast(0L)
        return minOf(ZIP_MAX_BYTES, room)
    }
}
