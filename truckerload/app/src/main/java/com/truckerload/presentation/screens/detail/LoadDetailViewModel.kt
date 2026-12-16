package com.truckerload.presentation.screens.detail
import android.app.Application
import android.database.sqlite.SQLiteException
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import com.truckerload.R
import com.truckerload.data.local.entities.PhotoEntity
import com.truckerload.data.local.entities.ScanEntity
import com.truckerload.data.repository.LoadRepository
import com.truckerload.data.repository.PhotoRepository
import com.truckerload.data.repository.ScanRepository
import com.truckerload.domain.model.ActualFinishDate
import com.truckerload.domain.model.DeadheadMiles
import com.truckerload.domain.model.DisputePayout
import com.truckerload.domain.model.Load
import com.truckerload.domain.model.LoadCancellation
import com.truckerload.domain.model.withRouteMetrics
import com.truckerload.domain.money.Money
import com.truckerload.presentation.screens.add.LoadSourceDocument
import com.truckerload.presentation.screens.edit.EditLoadForm
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.IOException
import java.util.concurrent.atomic.AtomicBoolean
import javax.inject.Inject

data class LoadDetailUiState(val isLoading: Boolean = true, val load: Load? = null, val loadError: String? = null)

sealed class LoadDetailEvent {
    data object Deleted : LoadDetailEvent()
    data class Message(val text: String) : LoadDetailEvent()
}

@HiltViewModel
class LoadDetailViewModel @Inject constructor(
    application: Application,
    private val loadRepository: LoadRepository,
    private val photoRepository: PhotoRepository,
    private val scanRepository: ScanRepository,
    savedStateHandle: SavedStateHandle,
) : AndroidViewModel(application) {

    private val loadId = Uri.decode(savedStateHandle.get<String>("loadId").orEmpty())

    val linkedPhotos: StateFlow<List<PhotoEntity>> =
        photoRepository.watchPhotosByLoadId(loadId).stateIn(
            viewModelScope,
            SharingStarted.WhileSubscribed(LINKED_MEDIA_STOP_MS),
            emptyList(),
        )

    val linkedScans: StateFlow<List<ScanEntity>> =
        scanRepository.watchScansByLoadId(loadId).stateIn(
            viewModelScope,
            SharingStarted.WhileSubscribed(LINKED_MEDIA_STOP_MS),
            emptyList(),
        )

    private val _uiState = MutableStateFlow(LoadDetailUiState())
    private val deleting = AtomicBoolean(false)
    private val removed = AtomicBoolean(false)
    val uiState: StateFlow<LoadDetailUiState> = _uiState.asStateFlow()

    private val eventsChannel = Channel<LoadDetailEvent>(Channel.BUFFERED)
    val events: Flow<LoadDetailEvent> = eventsChannel.receiveAsFlow()
    private val persistMutex = Mutex()
    private var refreshJob: Job? = null
    private var refreshGeneration = 0

    init {
        if (loadId.isBlank()) {
            refresh()
        } else {
            viewModelScope.launch {
                loadRepository.watchLoadById(loadId).collect { refresh() }
            }
        }
    }

    fun refresh() {
        val app = getApplication<Application>()
        if (loadId.isBlank()) {
            _uiState.update {
                it.copy(
                    isLoading = false,
                    loadError = app.getString(R.string.load_invalid),
                    load = null,
                )
            }
            return
        }
        refreshJob?.cancel()
        val generation = ++refreshGeneration
        refreshJob = viewModelScope.launch {
            persistMutex.withLock {
                if (removed.get() || generation != refreshGeneration) return@withLock
                if (_uiState.value.load == null) {
                    _uiState.update { it.copy(isLoading = true, loadError = null) }
                }
                try {
                    // Always recompute duration/pace from stops + actualFinishDate so the
                    // detail stats stay in sync even if denormalized DB fields were stale.
                    val loaded = loadRepository.getLoadById(loadId)?.withRouteMetrics()
                    if (generation != refreshGeneration || removed.get()) return@withLock
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            load = loaded,
                            loadError = if (loaded == null) {
                                app.getString(R.string.load_detail_not_found)
                            } else {
                                null
                            },
                        )
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: SQLiteException) {
                    if (generation != refreshGeneration || removed.get()) return@withLock
                    applyLoadFailure(app, e.message)
                } catch (e: IOException) {
                    if (generation != refreshGeneration || removed.get()) return@withLock
                    applyLoadFailure(app, e.message)
                } catch (e: IllegalArgumentException) {
                    if (generation != refreshGeneration || removed.get()) return@withLock
                    applyLoadFailure(app, e.message)
                } catch (e: IllegalStateException) {
                    if (generation != refreshGeneration || removed.get()) return@withLock
                    applyLoadFailure(app, e.message)
                }
            }
        }
    }

    private fun applyLoadFailure(app: Application, message: String?) {
        _uiState.update {
            it.copy(
                isLoading = false,
                loadError = message ?: app.getString(R.string.load_error_loading),
                load = null,
            )
        }
    }

    fun delete(fallbackMessage: String) {
        if (!deleting.compareAndSet(false, true)) return
        viewModelScope.launch {
            try {
                persistMutex.withLock {
                    try {
                        loadRepository.deleteLoad(loadId)
                        removed.set(true)
                        eventsChannel.send(LoadDetailEvent.Deleted)
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: SQLiteException) {
                        eventsChannel.send(LoadDetailEvent.Message(e.message ?: fallbackMessage))
                    } catch (e: IOException) {
                        eventsChannel.send(LoadDetailEvent.Message(e.message ?: fallbackMessage))
                    } catch (e: IllegalArgumentException) {
                        eventsChannel.send(LoadDetailEvent.Message(e.message ?: fallbackMessage))
                    } catch (e: IllegalStateException) {
                        eventsChannel.send(LoadDetailEvent.Message(e.message ?: fallbackMessage))
                    }
                }
            } finally {
                deleting.set(false)
            }
        }
    }

    fun setDeadheadMiles(miles: Double, saveErrorFallback: String) {
        viewModelScope.launch {
            persistMutex.withLock {
                try {
                    val current = loadRepository.getLoadById(loadId)
                        ?: _uiState.value.load
                        ?: return@withLock
                    val next = current.copy(
                        deadheadMiles = DeadheadMiles.normalize(miles),
                        updatedAt = System.currentTimeMillis(),
                    ).withRouteMetrics()
                    loadRepository.updateLoad(next)
                    val reloaded = loadRepository.getLoadById(loadId)?.withRouteMetrics() ?: next
                    _uiState.update { it.copy(load = reloaded) }
                } catch (e: SQLiteException) {
                    eventsChannel.send(LoadDetailEvent.Message(e.message ?: saveErrorFallback))
                } catch (e: IOException) {
                    eventsChannel.send(LoadDetailEvent.Message(e.message ?: saveErrorFallback))
                } catch (e: IllegalArgumentException) {
                    eventsChannel.send(LoadDetailEvent.Message(e.message ?: saveErrorFallback))
                } catch (e: CancellationException) {
                    throw e
                } catch (e: IllegalStateException) {
                    eventsChannel.send(LoadDetailEvent.Message(e.message ?: saveErrorFallback))
                }
            }
        }
    }

    /** Copies a picked PDF or image into Documents and links it to this load (GB-137 area 2 #7). */
    fun importDocument(uri: Uri, mimeType: String?, doneMessage: String, failedMessage: String) {
        viewModelScope.launch {
            val doc = LoadSourceDocument(getApplication())
            doc.stage(uri, mimeType, null)
            val name = withContext(Dispatchers.IO) { doc.attach(loadId, "", scanRepository) }
            eventsChannel.send(LoadDetailEvent.Message(if (name != null) doneMessage else failedMessage))
        }
    }

    /** GB-137 area 2 #6: one tap marks the load delivered at the last DEL time, or now. */
    fun completeNow(doneMessage: String, saveErrorFallback: String) {
        val load = _uiState.value.load ?: return
        val finish = EditLoadForm.finishText(load, focusFinish = true, nowMillis = System.currentTimeMillis())
        setActualFinishDate(finish, saveErrorFallback, doneMessage)
    }

    fun setActualFinishDate(isoDate: String?, saveErrorFallback: String, doneMessage: String? = null) {
        viewModelScope.launch {
            persistMutex.withLock {
                try {
                    val current = loadRepository.getLoadById(loadId)
                        ?: _uiState.value.load
                        ?: return@withLock
                    val normalizedDate = ActualFinishDate.normalize(isoDate)
                    val next = current.copy(
                        actualFinishDate = normalizedDate,
                        updatedAt = System.currentTimeMillis(),
                    ).withRouteMetrics()
                    loadRepository.updateLoad(next)
                    val reloaded = loadRepository.getLoadById(loadId)?.withRouteMetrics() ?: next
                    _uiState.update { it.copy(load = reloaded) }
                    doneMessage?.let { eventsChannel.send(LoadDetailEvent.Message(it)) }
                } catch (e: SQLiteException) {
                    eventsChannel.send(LoadDetailEvent.Message(e.message ?: saveErrorFallback))
                } catch (e: IOException) {
                    eventsChannel.send(LoadDetailEvent.Message(e.message ?: saveErrorFallback))
                } catch (e: IllegalArgumentException) {
                    eventsChannel.send(LoadDetailEvent.Message(e.message ?: saveErrorFallback))
                } catch (e: CancellationException) {
                    throw e
                } catch (e: IllegalStateException) {
                    eventsChannel.send(LoadDetailEvent.Message(e.message ?: saveErrorFallback))
                }
            }
        }
    }

    fun updateDispute(updated: Load, saveErrorFallback: String) {
        viewModelScope.launch {
            persistMutex.withLock {
                try {
                    val previous = loadRepository.getLoadById(loadId)
                        ?: _uiState.value.load
                        ?: updated
                    val merged = DisputePayout.mergeIncoming(previous, updated)
                    val settled = DisputePayout.settleFrom(previous, merged).withRouteMetrics()
                    loadRepository.updateLoad(settled)
                    val reloaded = loadRepository.getLoadById(loadId)?.withRouteMetrics() ?: settled
                    _uiState.update { it.copy(load = reloaded) }
                } catch (e: SQLiteException) {
                    eventsChannel.send(LoadDetailEvent.Message(e.message ?: saveErrorFallback))
                } catch (e: IOException) {
                    eventsChannel.send(LoadDetailEvent.Message(e.message ?: saveErrorFallback))
                } catch (e: IllegalArgumentException) {
                    eventsChannel.send(LoadDetailEvent.Message(e.message ?: saveErrorFallback))
                } catch (e: CancellationException) {
                    throw e
                } catch (e: IllegalStateException) {
                    eventsChannel.send(LoadDetailEvent.Message(e.message ?: saveErrorFallback))
                }
            }
        }
    }

    /** Marks the load cancelled with [tonu] pay (0 = broker pays nothing), or changes the TONU. */
    fun cancelLoad(tonu: Money, doneMessage: String, saveErrorFallback: String) {
        persistTransform(doneMessage, saveErrorFallback) { current, now ->
            LoadCancellation.cancel(current, tonu, now)
        }
    }

    /** Restores the rate and loaded miles from before the cancellation. */
    fun undoCancel(doneMessage: String, saveErrorFallback: String) {
        persistTransform(doneMessage, saveErrorFallback) { current, now ->
            LoadCancellation.undo(current, now)
        }
    }

    private fun persistTransform(doneMessage: String, saveErrorFallback: String, transform: (Load, Long) -> Load) {
        viewModelScope.launch {
            persistMutex.withLock {
                try {
                    val current = loadRepository.getLoadById(loadId)
                        ?: _uiState.value.load
                        ?: return@withLock
                    val next = transform(current, System.currentTimeMillis()).withRouteMetrics()
                    loadRepository.updateLoad(next)
                    val reloaded = loadRepository.getLoadById(loadId)?.withRouteMetrics() ?: next
                    _uiState.update { it.copy(load = reloaded) }
                    eventsChannel.send(LoadDetailEvent.Message(doneMessage))
                } catch (e: SQLiteException) {
                    eventsChannel.send(LoadDetailEvent.Message(e.message ?: saveErrorFallback))
                } catch (e: IOException) {
                    eventsChannel.send(LoadDetailEvent.Message(e.message ?: saveErrorFallback))
                } catch (e: IllegalArgumentException) {
                    eventsChannel.send(LoadDetailEvent.Message(e.message ?: saveErrorFallback))
                } catch (e: CancellationException) {
                    throw e
                } catch (e: IllegalStateException) {
                    eventsChannel.send(LoadDetailEvent.Message(e.message ?: saveErrorFallback))
                }
            }
        }
    }
}

private const val LINKED_MEDIA_STOP_MS = 5_000L
