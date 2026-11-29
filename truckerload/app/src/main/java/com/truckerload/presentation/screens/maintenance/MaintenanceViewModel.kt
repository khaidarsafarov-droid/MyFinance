@file:Suppress("ktlint")

package com.truckerload.presentation.screens.maintenance

import android.app.Application
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import androidx.lifecycle.viewModelScope
import com.truckerload.data.repository.MaintenanceRepository
import com.truckerload.domain.model.MaintenanceArchiveEntry
import com.truckerload.domain.model.MaintenanceProgress
import com.truckerload.domain.model.MaintenanceReminderType
import com.truckerload.domain.model.MaintenanceTask
import com.truckerload.domain.parser.ServiceReceiptTextParser
import com.truckerload.utils.OCRService
import com.truckerload.utils.runCatchingCancellable
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import com.truckerload.domain.parser.DecimalInput
import com.truckerload.utils.suspendRunCatching

data class MaintenanceUiState(
    val activeProgress: List<MaintenanceProgress> = emptyList(),
    val completedTasks: List<MaintenanceTask> = emptyList(),
    val archive: List<MaintenanceArchiveEntry> = emptyList(),
    val showAddTask: Boolean = false,
    val showAddArchive: Boolean = false,
    val showReceiptSourcePicker: Boolean = false,
    val viewingReceiptPath: String? = null,
    val taskDraft: TaskDraft = TaskDraft(),
    val archiveDraft: ArchiveDraft = ArchiveDraft(),
    val isSaving: Boolean = false,
    val isProcessingPhoto: Boolean = false,
    val errorMessage: String? = null,
    /** Delete waiting for "Delete / Cancel"; kept here so the dialog survives rotation. */
    val pendingDelete: MaintenancePendingDelete? = null,
)

/** What the confirm dialog is about to delete (audit G5-01/04). */
sealed interface MaintenancePendingDelete {
    data class Task(val id: Long, val title: String) : MaintenancePendingDelete

    data class Visit(val ids: List<Long>, val name: String, val hasReceipt: Boolean) : MaintenancePendingDelete
}

@HiltViewModel
class MaintenanceViewModel @Inject constructor(
    app: Application,
    private val repository: MaintenanceRepository,
) : AndroidViewModel(app) {

    private val ocrService = OCRService(app)

    private val _formState = MutableStateFlow(MaintenanceUiState())
    val formState: StateFlow<MaintenanceUiState> = _formState.asStateFlow()

    private val _taskSaved = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    val taskSaved: SharedFlow<Unit> = _taskSaved.asSharedFlow()

    val uiState: StateFlow<MaintenanceUiState> = combine(
        repository.watchActiveProgress(),
        repository.watchTasks(),
        repository.watchArchive(),
        _formState,
    ) { progress, tasks, archive, form ->
        form.copy(
            activeProgress = progress,
            completedTasks = tasks.filter { it.isCompleted },
            archive = archive,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = MaintenanceUiState(),
    )

    fun openAddTask() {
        _formState.update {
            it.copy(
                showAddTask = true,
                taskDraft = TaskDraft(),
                errorMessage = null,
            )
        }
    }

    fun dismissAddTask() {
        _formState.update { it.copy(showAddTask = false, errorMessage = null) }
    }

    fun updateTaskDraft(transform: (TaskDraft) -> TaskDraft) {
        _formState.update { it.copy(taskDraft = transform(it.taskDraft), errorMessage = null) }
    }

    fun saveTask() {
        val draft = _formState.value.taskDraft
        val title = draft.title.trim()
        if (title.isBlank()) {
            _formState.update { it.copy(errorMessage = "empty_title") }
            return
        }
        when (draft.reminderType) {
            MaintenanceReminderType.MILES -> {
                val interval = DecimalInput.parse(draft.intervalMiles)?.let {
                    com.truckerload.domain.units.MeasurementUnits.storedDistance(it)
                }
                val odo = DecimalInput.parse(draft.odometerAtStart)?.let {
                    com.truckerload.domain.units.MeasurementUnits.storedDistance(it)
                }
                if (interval == null || interval <= 0) {
                    _formState.update { it.copy(errorMessage = "invalid_interval") }
                    return
                }
                if (odo == null || odo < 0) {
                    _formState.update { it.copy(errorMessage = "invalid_odometer") }
                    return
                }
                persistTask(
                    MaintenanceTask(
                        title = title,
                        startDate = draft.startDate,
                        reminderType = MaintenanceReminderType.MILES,
                        intervalMiles = interval,
                        odometerAtStart = odo,
                    ),
                )
            }
            MaintenanceReminderType.DATE -> {
                if (draft.dueDate.isBlank()) {
                    _formState.update { it.copy(errorMessage = "invalid_due_date") }
                    return
                }
                val repeatRaw = draft.repeatEveryDays.trim()
                val repeatDays = if (repeatRaw.isEmpty()) {
                    null
                } else {
                    repeatRaw.toIntOrNull()?.takeIf { it in 1..3_650 }
                }
                if (repeatRaw.isNotEmpty() && repeatDays == null) {
                    _formState.update { it.copy(errorMessage = "invalid_repeat") }
                    return
                }
                val odo = DecimalInput.parse(draft.odometerAtStart)?.let {
                    com.truckerload.domain.units.MeasurementUnits.storedDistance(it)
                }
                persistTask(
                    MaintenanceTask(
                        title = title,
                        startDate = draft.startDate,
                        reminderType = MaintenanceReminderType.DATE,
                        dueDate = draft.dueDate,
                        repeatIntervalDays = repeatDays,
                        odometerAtStart = odo,
                    ),
                )
            }
        }
    }

    private fun persistTask(task: MaintenanceTask) {
        var accepted = false
        _formState.update { state ->
            if (state.isSaving) return@update state
            accepted = true
            state.copy(isSaving = true)
        }
        if (!accepted) return
        viewModelScope.launch {
            suspendRunCatching { repository.insertTask(task) }
                .onSuccess {
                    _formState.update {
                        it.copy(isSaving = false, showAddTask = false, taskDraft = TaskDraft())
                    }
                    _taskSaved.tryEmit(Unit)
                }
                .onFailure { e ->
                    _formState.update {
                        it.copy(isSaving = false, errorMessage = e.message ?: "save_failed")
                    }
                }
        }
    }

    fun completeTask(id: Long) {
        viewModelScope.launch { repository.markCompleted(id) }
    }

    fun deleteTask(id: Long) {
        viewModelScope.launch { repository.deleteTask(id) }
    }

    /** One tap on the bin only asks; nothing is deleted until [confirmPendingDelete]. */
    fun requestDeleteTask(id: Long) {
        val state = uiState.value
        val title = (state.activeProgress.map { it.task } + state.completedTasks)
            .firstOrNull { it.id == id }?.title.orEmpty()
        _formState.update { it.copy(pendingDelete = MaintenancePendingDelete.Task(id, title)) }
    }

    fun requestDeleteVisit(ids: List<Long>) {
        if (ids.isEmpty()) return
        val entries = uiState.value.archive.filter { it.id in ids }
        val name = entries.firstOrNull()?.serviceName.orEmpty()
        val hasReceipt = entries.any { !it.photoPath.isNullOrBlank() }
        _formState.update {
            it.copy(pendingDelete = MaintenancePendingDelete.Visit(ids, name, hasReceipt))
        }
    }

    fun dismissPendingDelete() {
        _formState.update { it.copy(pendingDelete = null) }
    }

    fun confirmPendingDelete() {
        val pending = _formState.value.pendingDelete ?: return
        _formState.update { it.copy(pendingDelete = null) }
        when (pending) {
            is MaintenancePendingDelete.Task -> deleteTask(pending.id)
            is MaintenancePendingDelete.Visit -> deleteVisit(pending.ids)
        }
    }

    fun openReceiptSourcePicker() {
        _formState.update {
            it.copy(showReceiptSourcePicker = true, errorMessage = null)
        }
    }

    fun dismissReceiptSourcePicker() {
        _formState.update { it.copy(showReceiptSourcePicker = false) }
    }

    fun openAddArchive() {
        _formState.update {
            it.copy(
                showAddArchive = true,
                archiveDraft = ArchiveDraft(),
                errorMessage = null,
            )
        }
    }

    fun dismissAddArchive() {
        _formState.update { it.copy(showAddArchive = false, errorMessage = null) }
    }

    fun updateArchiveDraft(transform: (ArchiveDraft) -> ArchiveDraft) {
        _formState.update { it.copy(archiveDraft = transform(it.archiveDraft), errorMessage = null) }
    }

    fun openReceiptViewer(path: String) {
        _formState.update { it.copy(viewingReceiptPath = path) }
    }

    fun dismissReceiptViewer() {
        _formState.update { it.copy(viewingReceiptPath = null) }
    }

    /**
     * Runs ML Kit (via [OCRService]) on the receipt image, parses key fields, and opens the
     * editable preview dialog. Photo is copied into protected app storage (`filesDir/receipts`).
     *
     * @param deleteAfterCopy optional camera cache file to remove after a successful copy
     */
    fun processReceiptPhoto(uri: Uri, deleteAfterCopy: File? = null) {
        viewModelScope.launch {
            _formState.update {
                it.copy(
                    isProcessingPhoto = true,
                    showReceiptSourcePicker = false,
                    errorMessage = null,
                )
            }
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    val saved = copyPhotoToProtectedStorage(uri)
                    deleteAfterCopy?.delete()
                    // OCR the protected copy (source may be a transient cache file).
                    val ocr = ocrService.recognizeFromUri(
                        getApplication(),
                        android.net.Uri.fromFile(saved),
                    )
                    val rawText = ocr.text
                    val parsed = ServiceReceiptTextParser.parse(rawText)
                    Triple(saved.absolutePath, rawText, parsed)
                }.also { outcome ->
                    if (outcome.isFailure) {
                        deleteAfterCopy?.delete()
                    }
                }
            }
            result
                .onSuccess { (photoPath, rawText, parsed) ->
                    _formState.update { state ->
                        state.copy(
                            isProcessingPhoto = false,
                            showAddArchive = true,
                            archiveDraft = mergeReceiptParse(
                                existing = state.archiveDraft,
                                alreadyOpen = state.showAddArchive,
                                photoPath = photoPath,
                                rawText = rawText,
                                parsed = parsed,
                            ),
                        )
                    }
                }
                .onFailure { e ->
                    _formState.update {
                        it.copy(
                            isProcessingPhoto = false,
                            errorMessage = e.message ?: "photo_failed",
                        )
                    }
                }
        }
    }

    fun saveArchive() {
        val draft = _formState.value.archiveDraft
        val error = draft.validationError()
        if (error != null) {
            _formState.update { it.copy(errorMessage = error) }
            return
        }
        val entries = draft.toEntries()
        if (entries.isEmpty()) {
            _formState.update { it.copy(errorMessage = "empty_lines") }
            return
        }
        viewModelScope.launch {
            _formState.update { it.copy(isSaving = true) }
            runCatchingCancellable { repository.insertArchives(entries) }
                .onSuccess {
                    _formState.update {
                        it.copy(isSaving = false, showAddArchive = false, archiveDraft = ArchiveDraft())
                    }
                }
                .onFailure { e ->
                    _formState.update {
                        it.copy(isSaving = false, errorMessage = e.message ?: "save_failed")
                    }
                }
        }
    }

    fun deleteArchive(id: Long) {
        viewModelScope.launch { repository.deleteArchive(id) }
    }

    fun deleteVisit(ids: List<Long>) {
        viewModelScope.launch { repository.deleteArchives(ids) }
    }

    private fun mergeReceiptParse(
        existing: ArchiveDraft,
        alreadyOpen: Boolean,
        photoPath: String,
        rawText: String,
        parsed: ServiceReceiptTextParser.ParseResult,
    ): ArchiveDraft {
        val today = java.time.LocalDate.now()
            .format(java.time.format.DateTimeFormatter.ISO_LOCAL_DATE)
        val parsedLines = linesFromParse(parsed)
        if (!alreadyOpen) {
            return ArchiveDraft(
                serviceName = parsed.serviceName.orEmpty(),
                serviceDate = parsed.date ?: today,
                lines = parsedLines,
                photoPath = photoPath,
                ocrText = rawText,
            )
        }
        val keepLines = existing.lines.any { it.description.isNotBlank() || it.amount.isNotBlank() }
        return existing.copy(
            serviceName = existing.serviceName.ifBlank { parsed.serviceName.orEmpty() },
            serviceDate = existing.serviceDate.ifBlank { parsed.date ?: today },
            lines = if (keepLines) existing.lines else parsedLines,
            photoPath = photoPath,
            ocrText = rawText,
        )
    }

    private fun linesFromParse(
        parsed: ServiceReceiptTextParser.ParseResult,
    ): List<ArchiveLineDraft> {
        val items = parsed.lineItems
        if (items.isNotEmpty()) {
            return items.map { item ->
                ArchiveLineDraft(
                    description = item.description,
                    amount = ArchiveDraft.formatAmount(item.amount),
                )
            }
        }
        return listOf(
            ArchiveLineDraft(
                description = parsed.descriptionHint.orEmpty(),
                amount = ArchiveDraft.formatAmount(parsed.amount ?: 0.0),
            ),
        )
    }

    /** Saves receipt photo under [Application.getFilesDir]/receipts — app-private storage. */
    private fun copyPhotoToProtectedStorage(uri: Uri): File {
        val context = getApplication<Application>()
        val dir = File(context.filesDir, "receipts").apply { mkdirs() }
        val dest = File(dir, "receipt_${System.currentTimeMillis()}.jpg")
        context.contentResolver.openInputStream(uri)?.use { input ->
            FileOutputStream(dest).use { output -> input.copyTo(output) }
        } ?: error("Cannot open photo")
        BitmapFactory.decodeFile(dest.absolutePath)
            ?: error("Invalid image")
        return dest
    }

    override fun onCleared() {
        ocrService.close()
        super.onCleared()
    }

}
