package com.truckerload.presentation.screens.settings

import android.content.Context
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.truckerload.data.backup.BackupRestoreErrors
import com.truckerload.data.backup.BackupRestoreException
import com.truckerload.data.backup.BackupRestorePreview
import com.truckerload.utils.BackupService
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import javax.inject.Inject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Restore lives here so a screen rotation does not cancel the copy or drop the preview.
 * The picked file is copied into the cache before the preview is shown.
 */
@HiltViewModel
class BackupRestoreViewModel @Inject constructor(
    @ApplicationContext private val appContext: Context,
) : ViewModel() {

    sealed interface Prompt {
        data object Idle : Prompt
        data object Reading : Prompt
        data class Ready(val path: String, val preview: BackupRestorePreview) : Prompt
        data class Unbound(val path: String, val preview: BackupRestorePreview) : Prompt
        data object Running : Prompt
        data class Finished(val message: String) : Prompt
    }

    private val _prompt = MutableStateFlow<Prompt>(Prompt.Idle)
    val prompt: StateFlow<Prompt> = _prompt.asStateFlow()

    fun preview(uri: Uri) {
        if (_prompt.value is Prompt.Reading || _prompt.value is Prompt.Running) return
        viewModelScope.launch {
            _prompt.value = Prompt.Reading
            _prompt.value = try {
                val (file, preview) = withContext(Dispatchers.IO) { stageAndPeek(uri) }
                Prompt.Ready(file.absolutePath, preview)
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                Prompt.Finished(BackupRestoreErrors.userMessage(appContext, error))
            }
        }
    }

    fun confirm(allowUnbound: Boolean = false) {
        val current = _prompt.value
        val path = when (current) {
            is Prompt.Ready -> current.path
            is Prompt.Unbound -> if (allowUnbound) current.path else return
            else -> return
        }
        val preview = when (current) {
            is Prompt.Ready -> current.preview
            is Prompt.Unbound -> current.preview
            else -> return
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
                        Prompt.Finished(BackupRestoreErrors.userMessage(appContext, error))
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

    private fun stageAndPeek(uri: Uri): Pair<File, BackupRestorePreview> {
        val staged = File(appContext.cacheDir, "pending-restore.bin")
        appContext.contentResolver.openInputStream(uri)?.use { input ->
            staged.outputStream().use { output ->
                val buffer = ByteArray(8192)
                var total = 0
                while (true) {
                    val count = input.read(buffer)
                    if (count < 0) break
                    total += count
                    if (total > MAX_STAGED_BYTES) {
                        staged.delete()
                        throw BackupRestoreException.TooLarge()
                    }
                    output.write(buffer, 0, count)
                }
            }
        } ?: throw BackupRestoreException.ReadFailed()
        return BackupService.peekFile(staged).fold(
            onSuccess = { preview -> staged to preview },
            onFailure = { error ->
                staged.delete()
                throw error
            },
        )
    }

    private companion object {
        const val MAX_STAGED_BYTES = 32 * 1024 * 1024
    }
}
