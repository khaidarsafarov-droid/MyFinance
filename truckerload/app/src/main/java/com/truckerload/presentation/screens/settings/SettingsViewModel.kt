package com.truckerload.presentation.screens.settings

import android.content.Context
import android.database.sqlite.SQLiteException
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.truckerload.data.preferences.SettingsDataStore
import com.truckerload.data.preferences.SettingsScreenSnapshot
import com.truckerload.data.preferences.TelegramTokenStore
import com.truckerload.data.repository.LoadRepository
import com.truckerload.utils.BrandConstants
import com.truckerload.utils.CsvExporter
import com.truckerload.utils.pdf.AllLoadsPdfMapper
import com.truckerload.utils.pdf.PdfBoxEngine
import com.truckerload.utils.pdf.PdfShareFiles
import com.truckerload.utils.LoadExporter
import com.truckerload.utils.SoundManager
import com.truckerload.utils.VibrationManager
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import javax.inject.Inject

@HiltViewModel
class SettingsViewModel @Inject constructor(
    private val loadRepository: LoadRepository,
    settingsDataStore: SettingsDataStore,
    @ApplicationContext private val appContext: Context,
) : ViewModel() {

    /**
     * Theme, quiet hours, notifications, and week start from one DataStore read.
     * Defaults match the previous per-flow initial values. Keys are unchanged.
     */
    val settingsSnapshot: StateFlow<SettingsScreenSnapshot> = settingsDataStore.screenSnapshot
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), SettingsScreenSnapshot())

    val telegramChatId: StateFlow<Long?> = settingsDataStore.observeTelegramChatId()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    private val _telegramHasToken = MutableStateFlow(false)
    val telegramHasToken: StateFlow<Boolean> = _telegramHasToken.asStateFlow()

    init {
        refreshTelegramToken()
    }

    fun refreshTelegramToken() {
        viewModelScope.launch {
            _telegramHasToken.value = readTelegramToken()
        }
    }

    sealed interface ExportState {
        data object Idle : ExportState
        data object Loading : ExportState
        data class Success(val file: File) : ExportState
        data class Error(val message: String) : ExportState
    }

    private val _exportState = MutableStateFlow<ExportState>(ExportState.Idle)
    val exportState: StateFlow<ExportState> = _exportState.asStateFlow()

    fun exportCsv() {
        if (_exportState.value is ExportState.Loading) return
        viewModelScope.launch {
            _exportState.value = ExportState.Loading
            try {
                val file = withContext(Dispatchers.IO) {
                    val loads = loadRepository.getAll()
                    if (loads.isEmpty()) null else CsvExporter.exportAllLoads(appContext, loads)
                }
                _exportState.value = if (file == null) {
                    ExportState.Error(ERROR_NO_LOADS)
                } else {
                    ExportState.Success(file)
                }
            } catch (e: SQLiteException) {
                _exportState.value = ExportState.Error(e.message.orEmpty().ifBlank { ERROR_GENERIC })
            } catch (e: IOException) {
                _exportState.value = ExportState.Error(e.message.orEmpty().ifBlank { ERROR_GENERIC })
            } catch (e: IllegalArgumentException) {
                _exportState.value = ExportState.Error(e.message.orEmpty().ifBlank { ERROR_GENERIC })
            } catch (e: CancellationException) {
                throw e
            } catch (e: IllegalStateException) {
                _exportState.value = ExportState.Error(e.message.orEmpty().ifBlank { ERROR_GENERIC })
            }
        }
    }

    fun exportPdf() {
        if (_exportState.value is ExportState.Loading) return
        viewModelScope.launch {
            _exportState.value = ExportState.Loading
            try {
                val file = withContext(Dispatchers.IO) {
                    val loads = loadRepository.getAll()
                    if (loads.isEmpty()) {
                        null
                    } else {
                        val spec = AllLoadsPdfMapper.build(appContext, loads)
                        val bytes = PdfBoxEngine.render(appContext, spec)
                        PdfShareFiles.writePreviewPdf(appContext, "${BrandConstants.FILE_PREFIX}_Loads", bytes)
                    }
                }
                _exportState.value = if (file == null) {
                    ExportState.Error(ERROR_NO_LOADS)
                } else {
                    ExportState.Success(file)
                }
            } catch (e: SQLiteException) {
                _exportState.value = ExportState.Error(e.message.orEmpty().ifBlank { ERROR_GENERIC })
            } catch (e: IOException) {
                _exportState.value = ExportState.Error(e.message.orEmpty().ifBlank { ERROR_GENERIC })
            } catch (e: IllegalArgumentException) {
                _exportState.value = ExportState.Error(e.message.orEmpty().ifBlank { ERROR_GENERIC })
            } catch (e: CancellationException) {
                throw e
            } catch (e: IllegalStateException) {
                _exportState.value = ExportState.Error(e.message.orEmpty().ifBlank { ERROR_GENERIC })
            }
        }
    }

    fun isSoundEnabled(): Boolean = SoundManager.isEnabled(appContext)

    fun isVibrationEnabled(): Boolean = VibrationManager.isEnabled(appContext)

    fun setSoundEnabled(enabled: Boolean) {
        SoundManager.setEnabled(appContext, enabled)
        if (enabled) {
            SoundManager.preview(appContext)
        }
    }

    fun setVibrationEnabled(enabled: Boolean) {
        VibrationManager.setEnabled(appContext, enabled)
        if (enabled) {
            VibrationManager.preview(appContext)
        }
    }

    fun shareExport(file: File, host: Context = appContext) {
        LoadExporter.shareExport(host, file)
    }

    fun openExportsFolder(file: File, host: Context = appContext) {
        LoadExporter.openExportsFolder(host, file)
    }

    fun resetExportState() {
        _exportState.value = ExportState.Idle
    }

    private suspend fun readTelegramToken(): Boolean = withContext(Dispatchers.IO) {
        val read = runCatching { TelegramTokenStore(appContext).hasToken() }
        val error = read.exceptionOrNull()
        if (error is CancellationException) throw error
        read.getOrDefault(false)
    }

    companion object {
        const val ERROR_NO_LOADS = "no_loads"
        const val ERROR_GENERIC = "failed"
    }
}
