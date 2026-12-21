@file:Suppress("ktlint")

package com.truckerload.presentation.screens.maintenance

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.truckerload.data.preferences.AuthStore
import com.truckerload.data.repository.MaintenanceRepository
import com.truckerload.data.repository.ScanRepository
import com.truckerload.domain.ingest.MaintenanceScanSeed
import com.truckerload.domain.ingest.ScanLinkType
import com.truckerload.domain.maintenance.MaintenanceActions
import com.truckerload.domain.maintenance.MaintenanceCategory
import com.truckerload.domain.maintenance.MaintenanceVisits
import com.truckerload.domain.model.MaintenanceArchiveEntry
import com.truckerload.domain.model.MaintenanceProgress
import com.truckerload.domain.model.MaintenanceTask
import com.truckerload.domain.model.MaintenanceVisitPhoto
import com.truckerload.domain.money.Money
import com.truckerload.domain.units.DisplayUnits
import com.truckerload.sync.MaintenanceReminderNotifier
import com.truckerload.utils.MaintenancePhotoStore
import com.truckerload.utils.runCatchingCancellable
import com.truckerload.utils.suspendRunCatching
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.time.LocalDate
import javax.inject.Inject

data class MaintenanceUiState(
    val loaded: Boolean = false,
    val activeProgress: List<MaintenanceProgress> = emptyList(),
    /** Every reminder, completed ones too (they are kept, only not listed). */
    val tasks: List<MaintenanceTask> = emptyList(),
    val archive: List<MaintenanceArchiveEntry> = emptyList(),
    val visitPhotos: List<MaintenanceVisitPhoto> = emptyList(),
    /** The truck's estimated odometer now, miles (null until any real reading exists). */
    val odometerEstimate: Long? = null,
    val showAddTask: Boolean = false,
    val showAddArchive: Boolean = false,
    val doneDraft: DoneDraft? = null,
    val odometerDraft: OdometerDraft? = null,
    /** createdAt of the visit open in the detail view. */
    val detailVisit: Long? = null,
    /** Null = all categories. */
    val historyFilter: MaintenanceCategory? = null,
    /** Camera / gallery chooser and where the picked photos go. */
    val showPhotoSource: Boolean = false,
    val photoTarget: PhotoTarget = PhotoTarget.NewVisitForm,
    val viewer: PhotoViewerTarget? = null,
    val photoFailed: Boolean = false,
    val taskDraft: TaskDraft = TaskDraft(),
    val archiveDraft: ArchiveDraft = ArchiveDraft(),
    val isSaving: Boolean = false,
    val errorMessage: String? = null,
    /** Delete waiting for "Delete / Cancel"; kept here so the dialog survives rotation. */
    val pendingDelete: MaintenancePendingDelete? = null,
)

/** Where picked photos go. */
sealed interface PhotoTarget {
    data class Visit(val createdAt: Long) : PhotoTarget

    data object NewVisitForm : PhotoTarget

    data object DoneForm : PhotoTarget
}

/** What the confirm dialog is about to delete (audit G5-01/04). */
sealed interface MaintenancePendingDelete {
    data class Task(val id: Long, val title: String) : MaintenancePendingDelete

    data class Visit(val ids: List<Long>, val name: String, val hasReceipt: Boolean) : MaintenancePendingDelete

    data class Photo(val photo: MaintenanceVisitPhoto) : MaintenancePendingDelete
}

/** Full-screen viewer: which visit's photos to page through and which one opens first. */
data class PhotoViewerTarget(val visitCreatedAt: Long, val startPath: String)

private data class MaintenanceData(
    val progress: List<MaintenanceProgress>,
    val tasks: List<MaintenanceTask>,
    val archive: List<MaintenanceArchiveEntry>,
    val photos: List<MaintenanceVisitPhoto>,
    val estimate: Long?,
)

@Suppress("TooManyFunctions", "LargeClass")
@HiltViewModel
class MaintenanceViewModel @Inject constructor(
    app: Application,
    private val repository: MaintenanceRepository,
    private val scanRepository: ScanRepository,
) : AndroidViewModel(app) {

    private val _formState = MutableStateFlow(MaintenanceUiState())
    val formState: StateFlow<MaintenanceUiState> = _formState.asStateFlow()

    private val _taskSaved = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    val taskSaved: SharedFlow<Unit> = _taskSaved.asSharedFlow()

    private val _doneSaved = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    val doneSaved: SharedFlow<Unit> = _doneSaved.asSharedFlow()

    private val data = combine(
        repository.watchActiveProgress(),
        repository.watchTasks(),
        repository.watchArchive(),
        repository.watchVisitPhotos(),
        repository.watchOdometerEstimate().map { it?.value },
    ) { progress, tasks, archive, photos, estimate -> MaintenanceData(progress, tasks, archive, photos, estimate) }

    val uiState: StateFlow<MaintenanceUiState> = combine(data, _formState) { d, form ->
        form.copy(
            loaded = true,
            activeProgress = d.progress,
            tasks = d.tasks,
            archive = d.archive,
            visitPhotos = d.photos,
            odometerEstimate = d.estimate,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = MaintenanceUiState(),
    )

    private val metric: Boolean get() = DisplayUnits.isMetric

    // ---- Reminder sheet (add / edit) ----

    fun openAddTask(template: QuickReminder? = null, title: String = "") {
        val estimate = uiState.value.odometerEstimate
        val draft = TaskDraft(
            title = title,
            intervalMiles = template?.miles?.let { DistanceInput.fromMiles(it, metric) }.orEmpty(),
            intervalDays = template?.days?.toString().orEmpty(),
            odometerAtStart = DistanceInput.fromMiles(estimate, metric),
        )
        _formState.update { it.copy(showAddTask = true, taskDraft = draft, errorMessage = null) }
    }

    fun openEditTask(id: Long) {
        val task = uiState.value.tasks.firstOrNull { it.id == id } ?: return
        _formState.update {
            it.copy(showAddTask = true, taskDraft = TaskDraft.fromTask(task, metric), errorMessage = null)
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
        val existing = if (draft.isEditing) uiState.value.tasks.firstOrNull { it.id == draft.editingId } else null
        when (val result = MaintenanceTaskForm.build(draft, existing, metric)) {
            is MaintenanceTaskForm.Result.Error -> _formState.update { it.copy(errorMessage = result.key) }
            is MaintenanceTaskForm.Result.Ok -> persistTask(result.task, isNew = existing == null)
        }
    }

    private fun persistTask(task: MaintenanceTask, isNew: Boolean) {
        if (!beginSaving()) return
        viewModelScope.launch {
            suspendRunCatching { if (isNew) repository.insertTask(task) else repository.updateTask(task) }
                .onSuccess {
                    _formState.update { it.copy(isSaving = false, showAddTask = false, taskDraft = TaskDraft()) }
                    if (isNew) _taskSaved.tryEmit(Unit)
                }
                .onFailure { e -> failSave(e) }
        }
    }

    // ---- "Done" sheet ----

    /** Opens the service sheet for a reminder (from the card or the notification). */
    fun openDone(taskId: Long) {
        viewModelScope.launch {
            val state = uiState.first { it.loaded }
            val task = state.tasks.firstOrNull { it.id == taskId } ?: repository.getTask(taskId) ?: return@launch
            if (task.isCompleted) return@launch
            val progress = state.activeProgress.firstOrNull { it.task.id == taskId }
            val estimate = (progress?.estimatedOdometer?.toLong()?.takeIf { it > 0L } ?: state.odometerEstimate)
            val canSchedule = MaintenanceActions.canSchedule(task)
            _formState.update {
                it.copy(
                    doneDraft = DoneDraft(
                        taskId = task.id,
                        title = task.title,
                        odometer = DistanceInput.fromMiles(estimate, metric),
                        estimateMiles = estimate,
                        previousMiles = task.odometerAtStart?.toLong()?.takeIf { odo -> odo > 0L },
                        canSchedule = canSchedule,
                        scheduleNext = canSchedule,
                    ),
                    errorMessage = null,
                )
            }
            MaintenanceDoneRequests.consume(taskId)
        }
    }

    fun updateDoneDraft(transform: (DoneDraft) -> DoneDraft) {
        _formState.update { state -> state.copy(doneDraft = state.doneDraft?.let(transform), errorMessage = null) }
    }

    fun dismissDone() {
        val unsaved = _formState.value.doneDraft?.photoPaths.orEmpty()
        _formState.update { it.copy(doneDraft = null, errorMessage = null) }
        unsaved.forEach(::deletePrivateFile)
    }

    @Suppress("ReturnCount")
    fun saveDone() {
        val draft = _formState.value.doneDraft ?: return
        val task = uiState.value.tasks.firstOrNull { it.id == draft.taskId } ?: return
        val needsOdometer = draft.scheduleNext && task.hasMileTarget
        draft.validationError(metric, needsOdometer)?.let { key ->
            _formState.update { it.copy(errorMessage = key) }
            return
        }
        if (!beginSaving()) return
        val now = System.currentTimeMillis()
        val date = runCatching { LocalDate.parse(draft.date.take(ISO_DATE_LENGTH)) }.getOrDefault(LocalDate.now())
        val odometer = DistanceInput.toMiles(draft.odometer, metric)?.takeIf { it > 0L }
        val updated = MaintenanceActions.complete(task, date, odometer, draft.scheduleNext, now)
        val entries = draft.toEntries(now, metric)
        viewModelScope.launch {
            runCatchingCancellable { repository.completeWithService(updated, entries, draft.photoPaths) }
                .onSuccess {
                    _formState.update { it.copy(isSaving = false, doneDraft = null) }
                    cancelNotification(task.id)
                    _doneSaved.tryEmit(Unit)
                }
                .onFailure { e -> failSave(e) }
        }
    }

    private fun cancelNotification(taskId: Long) {
        val app = getApplication<Application>()
        viewModelScope.launch(Dispatchers.IO) {
            runCatching {
                val userId = AuthStore(app).currentUserIdOrNull() ?: return@runCatching
                MaintenanceReminderNotifier.cancel(app, userId, taskId)
            }
        }
    }

    // ---- Snooze / update odometer ----

    fun snoozeTask(id: Long) {
        val state = uiState.value
        val task = state.tasks.firstOrNull { it.id == id } ?: return
        val current = state.activeProgress.firstOrNull { it.task.id == id }?.estimatedOdometer?.toLong()
            ?: state.odometerEstimate
        val snoozed = MaintenanceActions.snooze(task, current, LocalDate.now(), System.currentTimeMillis())
        viewModelScope.launch { suspendRunCatching { repository.updateTask(snoozed) } }
    }

    fun openOdometer() {
        val estimate = uiState.value.odometerEstimate
        _formState.update {
            it.copy(
                odometerDraft = OdometerDraft(DistanceInput.fromMiles(estimate, metric), estimate),
                errorMessage = null,
            )
        }
    }

    fun updateOdometerDraft(value: String) {
        _formState.update { s ->
            s.copy(odometerDraft = s.odometerDraft?.copy(value = DistanceInput.digits(value)), errorMessage = null)
        }
    }

    fun dismissOdometer() {
        _formState.update { it.copy(odometerDraft = null, errorMessage = null) }
    }

    @Suppress("ReturnCount")
    fun saveOdometer() {
        val draft = _formState.value.odometerDraft ?: return
        val miles = DistanceInput.toMiles(draft.value, metric)?.takeIf { it > 0L }
        if (miles == null) {
            _formState.update { it.copy(errorMessage = "invalid_odometer") }
            return
        }
        if (!beginSaving()) return
        viewModelScope.launch {
            suspendRunCatching { repository.setCalibration(miles) }
                .onSuccess { _formState.update { it.copy(isSaving = false, odometerDraft = null) } }
                .onFailure { e -> failSave(e) }
        }
    }

    // ---- History ----

    fun setHistoryFilter(category: MaintenanceCategory?) {
        _formState.update { it.copy(historyFilter = category) }
    }

    fun openVisitDetail(createdAt: Long) {
        _formState.update { it.copy(detailVisit = createdAt) }
    }

    fun dismissVisitDetail() {
        _formState.update { it.copy(detailVisit = null) }
    }

    // ---- Delete ----

    fun deleteTask(id: Long) {
        viewModelScope.launch { repository.deleteTask(id) }
    }

    /** One tap on Delete only asks; nothing is deleted until [confirmPendingDelete]. */
    fun requestDeleteTask(id: Long) {
        val state = uiState.value
        val title = (state.activeProgress.map { it.task } + state.tasks).firstOrNull { it.id == id }?.title.orEmpty()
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
            is MaintenancePendingDelete.Visit -> {
                _formState.update { it.copy(detailVisit = null) }
                deleteVisit(pending.ids)
            }
            is MaintenancePendingDelete.Photo -> viewModelScope.launch { repository.deleteVisitPhoto(pending.photo) }
        }
    }

    // ---- Visit sheet (add / edit) ----

    fun openAddArchive() {
        _formState.update {
            it.copy(
                showAddArchive = true,
                archiveDraft = ArchiveDraft(),
                errorMessage = null,
            )
        }
    }

    /** Scan -> repair: a new visit prefilled with the shop, date and total read from the invoice. */
    fun openNewVisitFromScan(seed: MaintenanceScanSeed, scanFileName: String?) {
        val amount = seed.totalCents?.let { Money(it).formatPlain() }.orEmpty()
        val base = ArchiveDraft()
        _formState.update {
            it.copy(
                showAddArchive = true,
                archiveDraft = base.copy(
                    serviceName = seed.vendor.orEmpty(),
                    serviceDate = seed.date?.takeIf { day -> day.isNotBlank() } ?: base.serviceDate,
                    lines = listOf(ArchiveLineDraft(amount = amount)),
                    scanFileName = scanFileName,
                ),
                errorMessage = null,
            )
        }
    }

    fun dismissAddArchive() {
        val draft = _formState.value.archiveDraft
        val unsaved = if (draft.isEditing) emptyList() else draft.photoPaths
        _formState.update { it.copy(showAddArchive = false, archiveDraft = ArchiveDraft(), errorMessage = null) }
        unsaved.forEach(::deletePrivateFile)
    }

    fun updateArchiveDraft(transform: (ArchiveDraft) -> ArchiveDraft) {
        _formState.update { it.copy(archiveDraft = transform(it.archiveDraft), errorMessage = null) }
    }

    fun openEditVisit(ids: List<Long>) {
        val rows = uiState.value.archive.filter { it.id in ids }
        val visit = MaintenanceVisits.group(rows).firstOrNull() ?: return
        _formState.update {
            it.copy(showAddArchive = true, archiveDraft = ArchiveDraft.fromVisit(visit, metric), errorMessage = null)
        }
    }

    fun saveArchive() {
        val draft = _formState.value.archiveDraft
        val error = draft.validationError()
        if (error != null) {
            _formState.update { it.copy(errorMessage = error) }
            return
        }
        val entries = draft.toEntries(metric = metric)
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
                    draft.scanFileName?.let { name ->
                        val visitKey = entries.first().createdAt.toString()
                        scanRepository.linkEntityByFileName(name, ScanLinkType.MAINTENANCE, visitKey)
                    }
                }
            }
                .onSuccess {
                    _formState.update { it.copy(
                        isSaving = false,
                        showAddArchive = false,
                        archiveDraft = ArchiveDraft(),
                    ) }
                }
                .onFailure { e -> failSave(e) }
        }
    }

    fun deleteArchive(id: Long) {
        viewModelScope.launch { repository.deleteArchive(id) }
    }

    fun deleteVisit(ids: List<Long>) {
        viewModelScope.launch { repository.deleteArchives(ids) }
    }

    // ---- Photos ----

    /** Opens the camera / gallery chooser for a saved visit, or for the open new-visit form when null. */
    fun openPhotoSource(visitCreatedAt: Long?) {
        openPhotoSource(if (visitCreatedAt != null) PhotoTarget.Visit(visitCreatedAt) else PhotoTarget.NewVisitForm)
    }

    fun openPhotoSource(target: PhotoTarget) {
        _formState.update { it.copy(showPhotoSource = true, photoTarget = target, photoFailed = false) }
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

    /** Removes a photo that is only in an open form (nothing saved yet). */
    fun removeDraftPhoto(path: String) {
        _formState.update {
            it.copy(
                archiveDraft = it.archiveDraft.copy(photoPaths = it.archiveDraft.photoPaths - path),
                doneDraft = it.doneDraft?.copy(photoPaths = it.doneDraft.photoPaths - path),
            )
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
        _formState.update { it.copy(photoTarget = PhotoTarget.NewVisitForm) }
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
        if (paths.isNotEmpty()) {
            when (val target = _formState.value.photoTarget) {
                is PhotoTarget.Visit -> paths.forEach { repository.addVisitPhoto(target.createdAt, it) }
                PhotoTarget.DoneForm -> _formState.update { s ->
                    s.copy(doneDraft = s.doneDraft?.copy(photoPaths = s.doneDraft.photoPaths + paths))
                }
                PhotoTarget.NewVisitForm -> _formState.update {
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

    // ---- Helpers ----

    private fun beginSaving(): Boolean {
        var accepted = false
        _formState.update { state ->
            if (state.isSaving) return@update state
            accepted = true
            state.copy(isSaving = true)
        }
        return accepted
    }

    private fun failSave(e: Throwable) {
        _formState.update { it.copy(isSaving = false, errorMessage = e.message ?: "save_failed") }
    }
}
