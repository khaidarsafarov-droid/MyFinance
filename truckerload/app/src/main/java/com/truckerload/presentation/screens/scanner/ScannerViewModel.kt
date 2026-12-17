package com.truckerload.presentation.screens.scanner
import android.app.Application
import android.content.Intent
import android.database.sqlite.SQLiteException
import android.net.Uri
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.google.mlkit.vision.documentscanner.GmsDocumentScanningResult
import com.truckerload.data.repository.DieselRepository
import com.truckerload.data.repository.PaycheckRepository
import com.truckerload.data.repository.ScanRepository
import com.truckerload.domain.ingest.ReceiptKind
import com.truckerload.domain.ingest.SavedAmount
import com.truckerload.domain.model.ScanDocumentCategory
import com.truckerload.domain.model.ScanDocumentFinder
import com.truckerload.utils.OCRService
import com.truckerload.utils.OcrResult
import com.truckerload.utils.PDFGenerator
import com.truckerload.utils.SavedScanFile
import com.truckerload.utils.StorageHelper
import com.truckerload.utils.logFailure
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import javax.inject.Inject

data class PendingScan(
    val file: File,
    val pageCount: Int,
    val ocrText: String,
    val timestamp: Long,
    val usedRussianEngine: Boolean = false,
    val savedToDb: Boolean = false,
    val isMerged: Boolean = false,
    val category: ScanDocumentCategory = ScanDocumentCategory.OTHER,
)

data class ScannerUiState(
    val isProcessing: Boolean = false,
    val pendingScan: PendingScan? = null,
    val sessionScans: List<PendingScan> = emptyList(),
    val scanLaunchKey: Int = 0,
    val statusMessage: String? = null,
    val errorKey: String? = null,
    val autoAttachedAndDone: Boolean = false,
)

@HiltViewModel
class ScannerViewModel @Inject constructor(
    private val app: Application,
    private val scanRepository: ScanRepository,
    dieselRepository: DieselRepository,
    paycheckRepository: PaycheckRepository,
    savedStateHandle: SavedStateHandle,
) : ViewModel() {

    private val attachLoadId = savedStateHandle.get<String>("loadId")
        ?.let { Uri.decode(it) }
        ?.takeIf { it.isNotBlank() && it != "_" }
    private val attachTripId = savedStateHandle.get<String>("tripId")
        ?.let { Uri.decode(it) }
        ?.takeIf { it.isNotBlank() && it != "_" }
    private val attachLoadDate = savedStateHandle.get<String>("loadDate")
        ?.let { Uri.decode(it) }
        ?.takeIf { it.isNotBlank() }

    private val pdfGenerator = PDFGenerator(app)
    private val ocrService = OCRService(app)

    val isAttachedToLoad: Boolean = !attachLoadId.isNullOrBlank()

    private val _uiState = MutableStateFlow(ScannerUiState())
    val uiState: StateFlow<ScannerUiState> = _uiState.asStateFlow()

    /** Saved diesel totals and paycheck nets for the duplicate warning on the review card. */
    val savedAmounts: StateFlow<Map<ReceiptKind, List<SavedAmount>>> = combine(
        dieselRepository.getAllDiesel(),
        paycheckRepository.getAllPaychecks(),
    ) { diesel, paychecks ->
        mapOf(
            ReceiptKind.DIESEL to diesel.map { SavedAmount(it.id.toString(), it.businessDate, it.totalAmount.cents) },
            ReceiptKind.PAYCHECK to paychecks.map { SavedAmount(it.id.toString(), it.weekEndDate, it.netAmount.cents) },
        )
    }.flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), emptyMap())
    private val saveMutex = Mutex()

    fun onScanResult(intent: Intent?) {
        val result = intent?.let { GmsDocumentScanningResult.fromActivityResultIntent(it) }
        if (result == null) {
            if (_uiState.value.sessionScans.isEmpty()) {
                _uiState.update { it.copy(errorKey = "scan_error") }
            }
            return
        }
        processScan(
            save = { timestamp ->
                pdfGenerator.saveScanFromResult(
                    result = result,
                    timestamp = timestamp,
                    tripId = attachTripId,
                    loadDate = attachLoadDate,
                )
            },
            recognize = { ocrService.recognizeScanResult(app, result) },
        )
    }

    /**
     * Offline fallback when the Play Services scanner is missing: picked photos become one PDF
     * and go through the same OCR and review as a scan.
     */
    fun onPagesPicked(uris: List<Uri>) {
        if (uris.isEmpty()) return
        processScan(
            save = { timestamp ->
                val name = pdfGenerator.buildScanFileName(timestamp, attachTripId, attachLoadDate)
                SavedScanFile(pdfGenerator.createPdfFromPageUris(uris, name), uris.size)
            },
            recognize = {
                val pages = uris.map { ocrService.recognizeFromUri(app, it) }
                val text = pages.joinToString(separator = "\n\n—\n\n") { it.text }.trim()
                OcrResult(text, pages.any { it.usedRussianEngine })
            },
        )
    }

    @Suppress("TooGenericExceptionCaught")
    private fun processScan(save: (Long) -> SavedScanFile, recognize: suspend () -> OcrResult) {
        if (_uiState.value.isProcessing) return
        viewModelScope.launch {
            _uiState.update { it.copy(isProcessing = true, errorKey = null) }
            try {
                val timestamp = System.currentTimeMillis()
                val saved = withContext(Dispatchers.IO) { save(timestamp) }
                val ocrResult = withContext(Dispatchers.IO) { recognize() }
                val newScan = PendingScan(
                    file = saved.file,
                    pageCount = saved.pageCount,
                    ocrText = ocrResult.text,
                    timestamp = timestamp,
                    usedRussianEngine = ocrResult.usedRussianEngine,
                    category = ScanDocumentFinder.infer(attachLoadId, saved.file.name, ocrResult.text),
                )
                val session = _uiState.value.sessionScans + newScan
                val oldMerged = _uiState.value.pendingScan?.takeIf { it.isMerged && !it.savedToDb }
                val display = withContext(Dispatchers.IO) {
                    buildMergedPending(session, timestamp).also { oldMerged?.file?.delete() }
                }
                // Show the result first. The share sheet opens only after the row is saved.
                _uiState.update {
                    it.copy(
                        isProcessing = false,
                        sessionScans = session,
                        pendingScan = display,
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // Revoked URI access (SecurityException), ML Kit / Play services failures, disk and DB errors.
                logFailure("ScannerViewModel", "Scan processing failed", e)
                onScanFailed()
            } finally {
                // Cancellation or any path above must never leave the spinner stuck.
                if (_uiState.value.isProcessing) _uiState.update { it.copy(isProcessing = false) }
            }
        }
    }

    private fun onScanFailed() {
        _uiState.update {
            it.copy(
                isProcessing = false,
                errorKey = if (it.sessionScans.isEmpty()) "scan_error" else "scan_error_keep",
            )
        }
    }

    /** "No text found" → drop that last scan and open the scanner again. */
    fun retakeLast() {
        val state = _uiState.value
        val last = state.sessionScans.lastOrNull() ?: return
        if (state.isProcessing || last.savedToDb) return
        viewModelScope.launch {
            val session = state.sessionScans.dropLast(1)
            val display = withContext(Dispatchers.IO) {
                last.file.delete()
                state.pendingScan?.takeIf { it.isMerged && !it.savedToDb }?.file?.delete()
                session.takeIf { it.isNotEmpty() }?.let { buildMergedPending(it, System.currentTimeMillis()) }
            }
            _uiState.update { it.copy(sessionScans = session, pendingScan = display) }
            requestAnotherScan()
        }
    }

    fun requestAnotherScan() {
        _uiState.update { it.copy(scanLaunchKey = it.scanLaunchKey + 1, statusMessage = null, errorKey = null) }
    }

    fun onScanCancelled() {
        if (_uiState.value.sessionScans.isEmpty()) {
            _uiState.update { it.copy(errorKey = "scan_cancelled") }
        }
    }

    fun clearPendingScan() {
        val state = _uiState.value
        val loose = state.sessionScans.filter { !it.savedToDb }.map { it.file }
        val merged = state.pendingScan?.takeIf { it.isMerged && !it.savedToDb }?.file
        val doomed = if (merged == null) loose else loose + merged
        if (doomed.isNotEmpty()) viewModelScope.launch(Dispatchers.IO) { doomed.forEach { it.delete() } }
        _uiState.update {
            it.copy(
                pendingScan = null,
                sessionScans = emptyList(),
                statusMessage = null,
                errorKey = null,
                autoAttachedAndDone = false,
            )
        }
    }

    fun clearError() {
        _uiState.update { it.copy(errorKey = null) }
    }

    fun clearStatus() {
        _uiState.update { it.copy(statusMessage = null) }
    }

    fun onScanStartFailed() {
        if (_uiState.value.sessionScans.isEmpty()) {
            _uiState.update { it.copy(errorKey = "scan_error") }
        }
    }

    fun mergedShareFile(): File? = _uiState.value.pendingScan?.file?.takeIf { it.exists() }

    fun onShareUnavailable() {
        _uiState.update { it.copy(errorKey = "share_failed") }
    }

    fun setScanCategory(category: ScanDocumentCategory) {
        _uiState.update { state ->
            val pending = state.pendingScan ?: return@update state
            state.copy(pendingScan = pending.copy(category = category))
        }
    }

    fun saveToApp() {
        viewModelScope.launch {
            persistPendingToApp(
                showSuccess = true,
                finishAfter = isAttachedToLoad,
            )
        }
    }

    fun saveThenShare(onReady: (File) -> Unit) {
        viewModelScope.launch {
            persistPendingToApp(showSuccess = false)
            deliverSavedShare(onReady)
        }
    }

    /** Persists the current scan (if needed), then invokes [onReady] on the main thread. */
    fun saveThenOpenGallery(onReady: () -> Unit) {
        viewModelScope.launch {
            persistPendingToApp(showSuccess = false)
            if (_uiState.value.pendingScan?.savedToDb == true) {
                onReady()
            }
        }
    }

    fun saveToPhone() {
        val pending = _uiState.value.pendingScan ?: return
        viewModelScope.launch {
            try {
                val displayPath = withContext(Dispatchers.IO) {
                    val saved = StorageHelper(app).saveToPublicDownloads(
                        fileName = pending.file.name,
                        mimeType = "application/pdf",
                    ) { out -> pending.file.inputStream().use { it.copyTo(out) } }
                    saved?.displayPath ?: throw IllegalStateException("MediaStore save failed")
                }
                persistPendingToApp(showSuccess = false)
                _uiState.update { it.copy(statusMessage = "scan_saved_phone:$displayPath") }
            } catch (_: SQLiteException) {
                _uiState.update {
                    it.copy(
                        errorKey = if (it.sessionScans.isEmpty() && it.pendingScan == null) {
                            "scan_error"
                        } else {
                            "scan_error_keep"
                        },
                    )
                }
            } catch (_: IOException) {
                _uiState.update {
                    it.copy(
                        errorKey = if (it.sessionScans.isEmpty() && it.pendingScan == null) {
                            "scan_error"
                        } else {
                            "scan_error_keep"
                        },
                    )
                }
            } catch (_: IllegalArgumentException) {
                _uiState.update {
                    it.copy(
                        errorKey = if (it.sessionScans.isEmpty() && it.pendingScan == null) {
                            "scan_error"
                        } else {
                            "scan_error_keep"
                        },
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: IllegalStateException) {
                _uiState.update {
                    it.copy(
                        errorKey = if (it.sessionScans.isEmpty() && it.pendingScan == null) {
                            "scan_error"
                        } else {
                            "scan_error_keep"
                        },
                    )
                }
            }
        }
    }

    private suspend fun persistPendingToApp(showSuccess: Boolean, finishAfter: Boolean = false) = saveMutex.withLock {
        val state = _uiState.value
        val pending = state.pendingScan ?: return@withLock
        if (pending.savedToDb) {
            // Always emit scan_success when finishing so the UI can exit (never leave
            // autoAttachedAndDone=true without a status the LaunchedEffect handles).
            if (showSuccess || finishAfter) {
                _uiState.update {
                    it.copy(
                        statusMessage = "scan_success",
                        autoAttachedAndDone = finishAfter,
                    )
                }
            }
            return@withLock
        }
        try {
            scanRepository.saveScan(
                fileName = pending.file.name,
                filePath = pending.file.absolutePath,
                timestamp = pending.timestamp,
                fileSizeBytes = pending.file.length(),
                pageCount = pending.pageCount,
                ocrText = pending.ocrText,
                loadId = attachLoadId,
                category = pending.category.name,
            )
            val markedSession = if (pending.isMerged) {
                state.sessionScans.map { it.copy(savedToDb = true) }
            } else {
                state.sessionScans.map { scan ->
                    if (scan.file.absolutePath == pending.file.absolutePath) {
                        scan.copy(savedToDb = true)
                    } else {
                        scan
                    }
                }
            }
            _uiState.update {
                it.copy(
                    pendingScan = pending.copy(savedToDb = true),
                    sessionScans = markedSession,
                    statusMessage = if (showSuccess || finishAfter) "scan_success" else it.statusMessage,
                    autoAttachedAndDone = finishAfter,
                )
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: SQLiteException) {
            _uiState.update { it.copy(errorKey = "scan_error_keep") }
        } catch (_: IOException) {
            _uiState.update { it.copy(errorKey = "scan_error_keep") }
        } catch (_: IllegalArgumentException) {
            _uiState.update { it.copy(errorKey = "scan_error_keep") }
        } catch (_: IllegalStateException) {
            _uiState.update { it.copy(errorKey = "scan_error_keep") }
        }
    }

    private fun buildMergedPending(session: List<PendingScan>, timestamp: Long): PendingScan {
        if (session.size == 1) return session.first()
        val existing = session.map { it.file }.filter { it.exists() }
        require(existing.isNotEmpty()) { "No PDF files to merge" }
        val mergedFile = pdfGenerator.mergePdfFiles(
            sources = existing,
            fileName = pdfGenerator.buildScanFileName(
                timestamp = timestamp,
                tripId = attachTripId,
                loadDate = attachLoadDate,
            ),
        )
        val previousCategory = _uiState.value.pendingScan?.category
        val inferred = ScanDocumentFinder.infer(
            attachLoadId,
            mergedFile.name,
            session.joinToString("\n") { it.ocrText },
        )
        return PendingScan(
            file = mergedFile,
            pageCount = session.sumOf { it.pageCount },
            ocrText = session.mapIndexed { index, scan ->
                if (index == 0) scan.ocrText else "---\n\n${scan.ocrText}"
            }.joinToString("\n\n"),
            timestamp = timestamp,
            usedRussianEngine = session.any { it.usedRussianEngine },
            isMerged = true,
            category = previousCategory ?: inferred,
        )
    }

    override fun onCleared() {
        ocrService.close()
        super.onCleared()
    }

    private fun deliverSavedShare(onReady: (File) -> Unit) {
        val pending = _uiState.value.pendingScan
        val file = pending?.file?.takeIf { pending.savedToDb && it.exists() }
        if (file != null) {
            onReady(file)
        } else if (_uiState.value.errorKey == null) {
            onShareUnavailable()
        }
    }

    /** Saves the scan and leaves once the success message is shown. */
    fun saveAndExit() {
        viewModelScope.launch {
            persistPendingToApp(showSuccess = true, finishAfter = true)
        }
    }
}

private const val STOP_TIMEOUT_MS = 5_000L
