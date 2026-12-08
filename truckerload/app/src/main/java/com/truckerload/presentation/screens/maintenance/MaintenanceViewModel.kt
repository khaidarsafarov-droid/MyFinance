@file:Suppress("ktlint")

package com.truckerload.presentation.screens.maintenance

import android.app.Application
import android.content.Context
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import com.truckerload.data.repository.MaintenanceRepository
import com.truckerload.domain.maintenance.MaintenanceCompletion
import com.truckerload.domain.maintenance.MaintenanceReminderPlanner
import com.truckerload.domain.model.MaintenanceArchiveEntry
import com.truckerload.domain.model.MaintenanceProgress
import com.truckerload.domain.model.MaintenanceTask
import com.truckerload.domain.parser.DecimalInput
import com.truckerload.domain.parser.ServiceReceiptTextParser
import com.truckerload.domain.units.DisplayUnits
import com.truckerload.domain.units.MeasurementUnits
import com.truckerload.utils.MaintenanceReceiptFiles
import com.truckerload.utils.OCRService
import com.truckerload.utils.runCatchingCancellable
import com.truckerload.utils.suspendRunCatching
import dagger.hilt.android.lifecycle.HiltViewModel
import java.io.File
import java.time.LocalDate
import javax.inject.Inject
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
    /** Done waiting for an odometer check and an optional history entry. */
    val pendingDone: MaintenancePendingDone? = null,
)

/** Odometer confirmation shown before a reminder is closed or rolled forward. */
data class MaintenancePendingDone(
    val taskId: Long,
    val title: String,
    val odometerText: String,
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
    savedStateHandle: SavedStateHandle = SavedStateHandle(),
) : AndroidViewModel(app) {

    private val ocrService = OCRService(app)
    private val cameraSession = MaintenanceCameraSession(app, savedStateHandle)

    /** Tests replace this so a Done tap does not arm real alarms. */
    internal var onTaskCompleted: (Context, MaintenanceCompletion.Outcome) -> Unit =
        MaintenanceDoneSync::publish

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

    fun openEditTask(id: Long) {
        val task = knownTasks().firstOrNull { it.id == id } ?: return
        _formState.update {
            it.copy(
                showAddTask = true,
                taskDraft = MaintenanceTaskEditor.draftFrom(task, DisplayUnits.isMetric),
                errorMessage = null,
            )
        }
    }

    fun saveTask() {
        val draft = _formState.value.taskDraft
        val built = when (val resolved = MaintenanceTaskEditor.resolve(draft)) {
            is TaskBuild.Invalid -> {
                _formState.update { it.copy(errorMessage = resolved.errorKey) }
                return
            }
            is TaskBuild.Ready -> resolved.task
        }
        val existing = draft.editingTaskId?.let { id -> knownTasks().firstOrNull { it.id == id } }
        if (draft.editingTaskId != null && existing == null) {
            _formState.update { it.copy(errorMessage = "save_failed") }
            return
        }
        persistTask(MaintenanceTaskEditor.withIdentity(built, existing, System.currentTimeMillis()), existing == null)
    }

    private fun persistTask(task: MaintenanceTask, isNew: Boolean) {
        var accepted = false
        _formState.update { state ->
            if (state.isSaving) return@update state
            accepted = true
            state.copy(isSaving = true)
        }
        if (!accepted) return
        viewModelScope.launch {
            suspendRunCatching {
                if (isNew) repository.insertTask(task) else repository.updateTask(task)
            }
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

    /** Opens the odometer dialog. The row is not closed until [confirmComplete]. */
    fun requestComplete(id: Long) {
        val progress = uiState.value.activeProgress.firstOrNull { it.task.id == id } ?: return
        val reading = progress.estimatedOdometer ?: progress.task.odometerAtStart
        _formState.update {
            it.copy(
                pendingDone = MaintenancePendingDone(
                    taskId = id,
                    title = progress.task.title,
                    odometerText = reading?.let { miles -> formatStoredMiles(miles, DisplayUnits.isMetric) }.orEmpty(),
                ),
                errorMessage = null,
            )
        }
    }

    fun updatePendingOdometer(text: String) {
        _formState.update { state ->
            val pending = state.pendingDone ?: return@update state
            state.copy(
                pendingDone = pending.copy(odometerText = text.filter { it.isDigit() || it == '.' || it == ',' }),
                errorMessage = null,
            )
        }
    }

    fun dismissPendingDone() {
        _formState.update { it.copy(pendingDone = null, errorMessage = null) }
    }

    /**
     * Same roll-or-close as the notification's Done action. [logVisit] then opens
     * the visit form with the reminder title and today's date filled in.
     */
    fun confirmComplete(logVisit: Boolean) {
        val pending = _formState.value.pendingDone
        if (pending == null || _formState.value.isSaving) return
        when (val parsed = parseConfirmedOdometer(pending.odometerText)) {
            is ConfirmedOdometer.Invalid ->
                _formState.update { it.copy(errorMessage = "invalid_odometer") }
            is ConfirmedOdometer.Value -> launchComplete(pending, parsed.miles, logVisit)
        }
    }

    private fun launchComplete(pending: MaintenancePendingDone, confirmed: Double?, logVisit: Boolean) {
        val progress = uiState.value.activeProgress.firstOrNull { it.task.id == pending.taskId }
        _formState.update { it.copy(isSaving = true, errorMessage = null) }
        viewModelScope.launch {
            val task = repository.getTask(pending.taskId) ?: progress?.task
            if (task == null) {
                _formState.update { it.copy(isSaving = false) }
                return@launch
            }
            val outcome = MaintenanceCompletion.apply(
                MaintenanceCompletion.Request(
                    task = task,
                    state = MaintenanceReminderPlanner.FireState(),
                    today = LocalDate.now(),
                    estimatedOdometer = progress?.estimatedOdometer,
                    confirmedOdometer = confirmed,
                    nowMillis = System.currentTimeMillis(),
                ),
            )
            suspendRunCatching { repository.updateTask(outcome.task) }
                .onSuccess {
                    onTaskCompleted(getApplication(), outcome)
                    _formState.update { state ->
                        state.copy(isSaving = false, pendingDone = null, errorMessage = null)
                    }
                    if (logVisit) openVisitForCompleted(outcome.task)
                }
                .onFailure { error ->
                    _formState.update {
                        it.copy(isSaving = false, errorMessage = error.message ?: "save_failed")
                    }
                }
        }
    }

    /** Kept so older call sites still mark a row done through the same dialog. */
    fun completeTask(id: Long) = requestComplete(id)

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

    fun openEditVisit(ids: List<Long>) {
        if (ids.isEmpty()) return
        val entries = uiState.value.archive.filter { it.id in ids }
        if (entries.isEmpty()) return
        _formState.update {
            it.copy(
                showAddArchive = true,
                archiveDraft = ArchiveDraft.fromVisit(entries),
                errorMessage = null,
            )
        }
    }

    fun dismissAddArchive() {
        val draft = _formState.value.archiveDraft
        discardUnsavedReceipt(draft.photoPath, draft.originalPhotoPath)
        _formState.update { it.copy(showAddArchive = false, archiveDraft = ArchiveDraft(), errorMessage = null) }
    }

    fun prepareCameraCapture(): Uri = cameraSession.prepareCapture()

    fun onCameraResult(success: Boolean) {
        val file = cameraSession.takeResult(success) ?: return
        processReceiptPhoto(Uri.fromFile(file), deleteAfterCopy = file)
    }

    fun consumeError() {
        _formState.update { it.copy(errorMessage = null) }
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
                var savedPath: String? = null
                runCatching {
                    val saved = copyPhotoToProtectedStorage(uri)
                    savedPath = saved.absolutePath
                    deleteAfterCopy?.delete()
                    val ocr = ocrService.recognizeFromUri(
                        getApplication(),
                        Uri.fromFile(saved),
                    )
                    Triple(saved.absolutePath, ocr.text, ServiceReceiptTextParser.parse(ocr.text))
                }.also { outcome ->
                    if (outcome.isFailure) {
                        deleteAfterCopy?.delete()
                        MaintenanceReceiptFiles.deleteQuietly(savedPath)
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
                .onFailure {
                    _formState.update {
                        it.copy(isProcessingPhoto = false, errorMessage = "photo_failed")
                    }
                }
        }
    }

    fun saveArchive() {
        val pending = beginArchiveSave() ?: return
        viewModelScope.launch {
            runCatchingCancellable {
                if (pending.editingIds.isEmpty()) {
                    repository.insertArchives(pending.entries)
                } else {
                    repository.replaceVisit(pending.editingIds, pending.entries)
                }
            }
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
        if (existing.photoPath != photoPath) {
            discardUnsavedReceipt(existing.photoPath, existing.originalPhotoPath)
        }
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
        return MaintenanceReceiptFiles.import(context, uri, File(context.filesDir, "receipts"))
    }

    private fun beginArchiveSave(): ArchiveSave? {
        val snapshot = _formState.value
        val draft = snapshot.archiveDraft
        val blocked = snapshot.isSaving || snapshot.isProcessingPhoto
        val error = if (blocked) null else draft.validationError()
        if (!blocked && error != null) {
            _formState.update { it.copy(errorMessage = error) }
        }
        if (blocked || error != null) return null
        var accepted = false
        _formState.update { state ->
            if (state.isSaving || state.isProcessingPhoto) return@update state
            accepted = true
            state.copy(isSaving = true)
        }
        val entries = draft.toEntries()
        return if (accepted && entries.isNotEmpty()) {
            ArchiveSave(draft.editingIds, entries)
        } else {
            null
        }
    }

    private fun knownTasks(): List<MaintenanceTask> {
        val state = uiState.value
        return state.activeProgress.map { it.task } + state.completedTasks
    }

    private fun openVisitForCompleted(task: MaintenanceTask) {
        val today = LocalDate.now().format(java.time.format.DateTimeFormatter.ISO_LOCAL_DATE)
        _formState.update {
            it.copy(
                showAddArchive = true,
                archiveDraft = ArchiveDraft(
                    serviceName = "",
                    serviceDate = today,
                    lines = listOf(ArchiveLineDraft(description = task.title)),
                ),
                errorMessage = null,
            )
        }
    }

    override fun onCleared() {
        cameraSession.clearPendingFile()
        ocrService.close()
        super.onCleared()
    }
}

private data class ArchiveSave(
    val editingIds: List<Long>,
    val entries: List<MaintenanceArchiveEntry>,
)

private sealed interface ConfirmedOdometer {
    data class Value(val miles: Double?) : ConfirmedOdometer
    data object Invalid : ConfirmedOdometer
}

/** Blank keeps the journal estimate. A typed value is stored miles. */
private fun parseConfirmedOdometer(text: String): ConfirmedOdometer {
    if (text.isBlank()) return ConfirmedOdometer.Value(null)
    val miles = DecimalInput.parse(text)?.let(MeasurementUnits::storedDistance)
    return if (miles == null || miles < 0.0) ConfirmedOdometer.Invalid else ConfirmedOdometer.Value(miles)
}

private fun discardUnsavedReceipt(path: String?, original: String?) {
    if (path.isNullOrBlank() || path == original) return
    MaintenanceReceiptFiles.deleteQuietly(path)
}
