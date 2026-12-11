@file:Suppress("ktlint")

package com.truckerload.presentation.screens.maintenance

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import androidx.lifecycle.viewModelScope
import com.truckerload.data.repository.MaintenanceRepository
import com.truckerload.domain.maintenance.MaintenanceVisits
import com.truckerload.domain.model.MaintenanceArchiveEntry
import com.truckerload.domain.model.MaintenanceProgress
import com.truckerload.domain.model.MaintenanceReminderType
import com.truckerload.domain.model.MaintenanceTask
import com.truckerload.domain.model.MaintenanceVisitPhoto
import com.truckerload.utils.MaintenancePhotoStore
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
import com.truckerload.domain.parser.DecimalInput
import com.truckerload.utils.suspendRunCatching

data class MaintenanceUiState(
    val activeProgress: List<MaintenanceProgress> = emptyList(),
    val completedTasks: List<MaintenanceTask> = emptyList(),
    val archive: List<MaintenanceArchiveEntry> = emptyList(),
    val visitPhotos: List<MaintenanceVisitPhoto> = emptyList(),
    val showAddTask: Boolean = false,
    val showAddArchive: Boolean = false,
    /** Camera / gallery chooser. [photoTargetVisit] null means the photos go to the open new-visit form. */
    val showPhotoSource: Boolean = false,
    val photoTargetVisit: Long? = null,
    val viewer: PhotoViewerTarget? = null,
    val photoFailed: Boolean = false,
    val taskDraft: TaskDraft = TaskDraft(),
    val archiveDraft: ArchiveDraft = ArchiveDraft(),
    val isSaving: Boolean = false,
    val errorMessage: String? = null,
    /** Delete waiting for "Delete / Cancel"; kept here so the dialog survives rotation. */
    val pendingDelete: MaintenancePendingDelete? = null,
)

/** What the confirm dialog is about to delete (audit G5-01/04). */
sealed interface MaintenancePendingDelete {
    data class Task(val id: Long, val title: String) : MaintenancePendingDelete

    data class Visit(val ids: List<Long>, val name: String, val hasReceipt: Boolean) : MaintenancePendingDelete

    data class Photo(val photo: MaintenanceVisitPhoto) : MaintenancePendingDelete
}

/** Full-screen viewer: which visit's photos to page through and which one opens first. */
data class PhotoViewerTarget(val visitCreatedAt: Long, val startPath: String)

@HiltViewModel
class MaintenanceViewModel @Inject constructor(
    app: Application,
    private val repository: MaintenanceRepository,
) : AndroidViewModel(app) {

    private val _formState = MutableStateFlow(MaintenanceUiState())
    val formState: StateFlow<MaintenanceUiState> = _formState.asStateFlow()

    private val _taskSaved = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    val taskSaved: SharedFlow<Unit> = _taskSaved.asSharedFlow()

    val uiState: StateFlow<MaintenanceUiState> = combine(
        repository.watchActiveProgress(),
        repository.watchTasks(),
        repository.watchArchive(),
        repository.watchVisitPhotos(),
        _formState,
    ) { progress, tasks, archive, photos, form ->
        form.copy(
            activeProgress = progress,
            completedTasks = tasks.filter { it.isCompleted },
            archive = archive,
            visitPhotos = photos,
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
        val hasReceipt = MaintenanceVisits.group(entries, uiState.value.visitPhotos).any { it.photos.isNotEmpty() }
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
            is MaintenancePendingDelete.Photo -> viewModelScope.launch { repository.deleteVisitPhoto(pending.photo) }
        }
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
        val unsaved = _formState.value.archiveDraft.photoPaths
        _formState.update { it.copy(showAddArchive = false, archiveDraft = ArchiveDraft(), errorMessage = null) }
        unsaved.forEach(::deletePrivateFile)
    }

    fun updateArchiveDraft(transform: (ArchiveDraft) -> ArchiveDraft) {
        _formState.update { it.copy(archiveDraft = transform(it.archiveDraft), errorMessage = null) }
    }

    fun openEditVisit(ids: List<Long>) {
        val state = uiState.value
        val rows = state.archive.filter { it.id in ids }
        val visit = MaintenanceVisits.group(rows).firstOrNull() ?: return
        _formState.update {
            it.copy(showAddArchive = true, archiveDraft = ArchiveDraft.fromVisit(visit), errorMessage = null)
        }
    }

    /** Opens the camera / gallery chooser for a saved visit, or for the open form when [visitCreatedAt] is null. */
    fun openPhotoSource(visitCreatedAt: Long?) {
        _formState.update { it.copy(showPhotoSource = true, photoTargetVisit = visitCreatedAt, photoFailed = false) }
    }

    fun dismissPhotoSource() {
        _formState.update { it.copy(showPhotoSource = false) }
    }

    fun dismissPhotoFailed() {
        _formState.update { it.copy(photoFailed = false) }
    }

    fun openPhotoViewer(visitCreatedAt: Long, path: String) {
        _formState.update { it.copy(viewer = PhotoViewerTarget(visitCreatedAt, path)) }
    }

    fun dismissPhotoViewer() {
        _formState.update { it.copy(viewer = null) }
    }

    fun requestDeletePhoto(photo: MaintenanceVisitPhoto) {
        _formState.update { it.copy(pendingDelete = MaintenancePendingDelete.Photo(photo)) }
    }

    /** Removes a photo that is only in the open new-visit form (nothing saved yet). */
    fun removeDraftPhoto(path: String) {
        _formState.update {
            it.copy(archiveDraft = it.archiveDraft.copy(photoPaths = it.archiveDraft.photoPaths - path))
        }
        deletePrivateFile(path)
    }

    /**
     * Copies picked pictures into app-private storage and attaches them, with no recognition.
     * Each copy is kept or dropped on its own, so one unreadable picture does not lose the rest.
     */
    fun attachPickedPhotos(uris: List<Uri>) {
        if (uris.isEmpty()) return
        val context = getApplication<Application>()
        viewModelScope.launch {
            val paths = withContext(Dispatchers.IO) {
                uris.mapNotNull { MaintenancePhotoStore.persistFromUri(context, it) }
            }
            attachStoredPhotos(paths, failed = paths.size < uris.size)
        }
    }

    /** Pictures shared into Maintenance from another app: they open a new visit with the photos attached. */
    fun attachSharedPhotos(uris: List<Uri>) {
        _formState.update { it.copy(photoTargetVisit = null) }
        attachPickedPhotos(uris)
    }

    /** A camera picture that was written straight into app-private storage. */
    fun attachCapturedPhoto(file: File, success: Boolean) {
        viewModelScope.launch {
            val kept = withContext(Dispatchers.IO) {
                val good = success && file.isFile && file.length() > 0L
                if (!good) file.delete()
                good
            }
            if (kept) attachStoredPhotos(listOf(file.absolutePath), failed = false) else if (success) markPhotoFailed()
        }
    }

    private suspend fun attachStoredPhotos(paths: List<String>, failed: Boolean) {
        val target = _formState.value.photoTargetVisit
        if (paths.isNotEmpty()) {
            if (target != null) {
                paths.forEach { repository.addVisitPhoto(target, it) }
            } else {
                _formState.update {
                    it.copy(
                        showAddArchive = true,
                        archiveDraft = it.archiveDraft.copy(photoPaths = it.archiveDraft.photoPaths + paths),
                    )
                }
            }
        }
        _formState.update { it.copy(showPhotoSource = false, photoFailed = failed) }
    }

    private fun markPhotoFailed() {
        _formState.update { it.copy(showPhotoSource = false, photoFailed = true) }
    }

    private fun deletePrivateFile(path: String) {
        val context = getApplication<Application>()
        viewModelScope.launch(Dispatchers.IO) { MaintenancePhotoStore.deleteIfManaged(context, path) }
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
            runCatchingCancellable {
                if (draft.isEditing) {
                    repository.replaceVisit(draft.editingIds, entries)
                } else {
                    repository.addVisit(entries, draft.photoPaths)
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
}
