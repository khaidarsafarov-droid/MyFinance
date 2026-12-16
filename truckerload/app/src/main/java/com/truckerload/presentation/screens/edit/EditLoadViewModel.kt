package com.truckerload.presentation.screens.edit
import android.app.Application
import android.database.sqlite.SQLiteException
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import com.truckerload.R
import com.truckerload.data.preferences.SettingsDataStore
import com.truckerload.data.repository.LoadRepository
import com.truckerload.domain.model.ActualFinishDate
import com.truckerload.domain.model.EquipmentType
import com.truckerload.domain.model.Load
import com.truckerload.domain.model.Penalty
import com.truckerload.domain.model.Stop
import com.truckerload.domain.model.lastDelDateFromStops
import com.truckerload.domain.model.lastDelDateTimeFromStops
import com.truckerload.domain.units.DisplayUnits
import com.truckerload.presentation.screens.add.BookingText
import com.truckerload.presentation.screens.add.FormDraft
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.IOException
import java.time.LocalDate
import javax.inject.Inject

data class EditLoadUiState(
    val isLoading: Boolean = true,
    val loadError: String? = null,
    val original: Load? = null,
    val tripId: String = "",
    val loadDate: String = "",
    /** Finish override: `YYYY-MM-DD` or `YYYY-MM-DD HH:mm`. */
    val finishDate: String = "",
    val lastDelDate: String? = null,
    val totalRate: String = "",
    val totalMiles: String = "",
    val pointA: String = "",
    val pointB: String = "",
    val equipmentType: EquipmentType? = null,
    val disputeLoad: Load? = null,
    val deadhead: String = "",
    val booking: BookingText = BookingText(),
    val stops: List<Stop> = emptyList(),
    val penalties: List<Penalty> = emptyList(),
    val focusFinish: Boolean = false,
    val focusMiles: Boolean = false,
    val isSaving: Boolean = false,
    val saveError: String? = null,
    val saved: Boolean = false,
    val showFieldErrors: Boolean = false,
    val fieldErrorNonce: Int = 0,
    val draftBaseline: String? = null,
) {
    fun draftSignature(): String = FormDraft.editLoad(
        tripId = tripId,
        loadDate = loadDate,
        finishDate = finishDate,
        totalRate = totalRate,
        totalMiles = totalMiles,
        pointA = pointA,
        pointB = pointB,
        equipment = equipmentType?.name.orEmpty(),
        dispute = disputeLoad,
    ) + "|deadhead=" + deadhead + "|" + booking + "|stops=" + StopEdits.signature(stops) +
        "|penalties=" + PenaltyEdits.signature(penalties)

    val isDirty: Boolean
        get() = FormDraft.isDirty(draftBaseline, draftSignature())
}

@HiltViewModel
class EditLoadViewModel @Inject constructor(
    application: Application,
    private val loadRepository: LoadRepository,
    private val settingsDataStore: SettingsDataStore,
    private val savedStateHandle: SavedStateHandle,
) : AndroidViewModel(application) {

    private val loadId = Uri.decode(savedStateHandle.get<String>("loadId").orEmpty())
    private val focusFinish = savedStateHandle.get<Boolean>("focusFinish") ?: false
    private val focusMiles = savedStateHandle.get<Boolean>("focusMiles") ?: false

    private val _uiState = MutableStateFlow(
        EditLoadUiState(focusFinish = focusFinish, focusMiles = focusMiles),
    )
    val uiState: StateFlow<EditLoadUiState> = _uiState.asStateFlow()
    private var loadJob: Job? = null
    private var loadGeneration = 0

    init {
        load()
    }

    fun refresh() = load()

    fun setTripId(value: String) {
        savedStateHandle[KEY_TRIP] = value
        _uiState.update { it.copy(tripId = value, saveError = null) }
    }

    fun setLoadDate(value: String) {
        savedStateHandle[KEY_DATE] = value
        _uiState.update { it.copy(loadDate = value, saveError = null) }
    }

    fun setFinishDate(value: String) {
        savedStateHandle[KEY_FINISH] = value
        _uiState.update { it.copy(finishDate = value, saveError = null) }
    }

    fun setFinishDatePart(isoDate: String) {
        val date = isoDate.trim().take(10)
        if (date.length < 10) return
        val current = _uiState.value.finishDate
        val time = ActualFinishDate.timeParts(current)
        val next = if (time != null) {
            ActualFinishDate.combine(date, time.first, time.second)
        } else {
            // Picker path: keep a clock so early finish today drops the route immediately.
            ActualFinishDate.combineNow(date)
        }
        setFinishDate(next)
    }

    fun setFinishTime(hour: Int, minute: Int) {
        val date = ActualFinishDate.datePart(_uiState.value.finishDate)
            ?: LocalDate.now().toString()
        setFinishDate(ActualFinishDate.combine(date, hour, minute))
    }

    fun setTotalRate(value: String) {
        savedStateHandle[KEY_RATE] = value
        _uiState.update { it.copy(totalRate = value, saveError = null) }
    }

    fun setTotalMiles(value: String) {
        savedStateHandle[KEY_MILES] = value
        _uiState.update { it.copy(totalMiles = value, saveError = null) }
    }

    fun setPointA(value: String) {
        savedStateHandle[KEY_A] = value
        _uiState.update { it.copy(pointA = value, saveError = null) }
    }

    fun setDeadhead(value: String) {
        savedStateHandle[KEY_DEADHEAD] = value
        _uiState.update { it.copy(deadhead = value, saveError = null) }
    }

    fun setStops(value: List<Stop>) {
        _uiState.update { it.copy(stops = value, saveError = null) }
    }

    fun setBooking(value: BookingText) {
        _uiState.update { it.copy(booking = value, saveError = null) }
    }

    fun setPenalties(value: List<Penalty>) {
        _uiState.update { it.copy(penalties = value, saveError = null) }
    }

    fun setPointB(value: String) {
        savedStateHandle[KEY_B] = value
        _uiState.update { it.copy(pointB = value, saveError = null) }
    }

    fun setEquipmentType(type: EquipmentType?) {
        _uiState.update { it.copy(equipmentType = type, saveError = null) }
    }

    fun setDisputeLoad(updated: Load) {
        _uiState.update { it.copy(disputeLoad = updated, saveError = null) }
    }

    fun clearSaved() {
        _uiState.update { it.copy(saved = false) }
    }

    /** GB-137 area 1 #6: a changed Trip ID must not collide with another load in the journal. */
    private suspend fun tripIdTaken(original: Load, updated: Load): Boolean = updated.tripId != original.tripId &&
        loadRepository.getByTripId(updated.tripId)?.let { it.id != original.id } == true

    /** Writes the edit unless the new Trip ID belongs to another load (GB-137 area 1 #6). */
    private suspend fun persistEdit(original: Load, updated: Load, onOptimisticUpdate: ((Load) -> Unit)?) {
        if (tripIdTaken(original, updated)) {
            _uiState.update {
                it.copy(
                    isSaving = false,
                    saveError = getApplication<Application>()
                        .getString(R.string.edit_load_trip_id_taken, updated.tripId),
                )
            }
            return
        }
        loadRepository.updateLoad(updated, recomputeDerived = false)
        updated.equipmentType?.let { settingsDataStore.saveLastEquipmentType(it) }
        val reloaded = loadRepository.getLoadById(loadId) ?: updated
        onOptimisticUpdate?.invoke(reloaded)
        _uiState.update {
            it.copy(
                isSaving = false,
                saved = true,
                original = reloaded,
                finishDate = reloaded.actualFinishDate
                    ?: reloaded.lastDelDateTimeFromStops().orEmpty(),
                lastDelDate = reloaded.lastDelDateFromStops(),
                disputeLoad = reloaded,
            )
        }
    }

    fun save(
        saveErrorFormatter: (String) -> String,
        onOptimisticUpdate: ((Load) -> Unit)?,
    ) {
        val state = _uiState.value
        val original = state.original ?: return
        if (state.isSaving) return
        val updated = EditLoadForm.apply(
            original = original,
            form = EditLoadFormState(
                tripId = state.tripId,
                loadDate = state.loadDate,
                finishDate = state.finishDate,
                totalRate = state.totalRate,
                totalMiles = state.totalMiles,
                pointA = state.pointA,
                pointB = state.pointB,
                equipmentType = state.equipmentType,
                disputeLoad = state.disputeLoad ?: original,
                deadhead = state.deadhead,
                booking = state.booking,
                stops = state.stops.takeIf { it.isNotEmpty() },
                penalties = state.penalties,
            ),
            metric = DisplayUnits.isMetric,
            nowMillis = System.currentTimeMillis(),
            focusFinish = state.focusFinish,
        )
        if (updated == null) {
            val message = EditLoadForm.invalidMessageRes(state.loadDate)
            _uiState.update {
                it.copy(
                    saveError = getApplication<Application>().getString(message),
                    showFieldErrors = true,
                    fieldErrorNonce = it.fieldErrorNonce + 1,
                )
            }
            return
        }
        if (updated == original) {
            _uiState.update { it.copy(saved = true, saveError = null) }
            return
        }
        _uiState.update { it.copy(isSaving = true, saveError = null) }
        viewModelScope.launch {
            try {
                persistEdit(original, updated, onOptimisticUpdate)
            } catch (e: CancellationException) {
                throw e
            } catch (e: SQLiteException) {
                _uiState.update {
                    it.copy(saveError = saveErrorFormatter(e.message.orEmpty()))
                }
            
            } catch (e: IOException) {
                _uiState.update {
                    it.copy(saveError = saveErrorFormatter(e.message.orEmpty()))
                }
            
            } catch (e: IllegalArgumentException) {
                _uiState.update {
                    it.copy(saveError = saveErrorFormatter(e.message.orEmpty()))
                }
            
            } catch (e: IllegalStateException) {
                _uiState.update {
                    it.copy(saveError = saveErrorFormatter(e.message.orEmpty()))
                }
            
            } finally {
                _uiState.update { it.copy(isSaving = false) }
            }
        }
    }

    private fun load() {
        val app = getApplication<Application>()
        if (loadId.isBlank()) {
            _uiState.update {
                it.copy(isLoading = false, loadError = app.getString(R.string.load_invalid))
            }
            return
        }
        loadJob?.cancel()
        val generation = ++loadGeneration
        loadJob = viewModelScope.launch {
            try {
                val loaded = loadRepository.getLoadById(loadId)
                if (generation != loadGeneration) return@launch
                if (loaded == null) {
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            loadError = app.getString(R.string.load_detail_not_found),
                        )
                    }
                    return@launch
                }
                val lastDel = loaded.lastDelDateFromStops()
                val tripId = savedStateHandle[KEY_TRIP] ?: loaded.tripId
                val loadDate = savedStateHandle[KEY_DATE] ?: loaded.date
                val finishDate = savedStateHandle[KEY_FINISH]
                    ?: EditLoadForm.finishText(loaded, focusFinish, System.currentTimeMillis())
                val totalRate = EditLoadForm.rateField(savedStateHandle[KEY_RATE], loaded.totalRate)
                val totalMiles = savedStateHandle[KEY_MILES]
                    ?: EditLoadForm.milesText(loaded.totalMiles, DisplayUnits.isMetric)
                val pointA = savedStateHandle[KEY_A] ?: loaded.pointA
                val pointB = savedStateHandle[KEY_B] ?: loaded.pointB
                val deadhead = savedStateHandle[KEY_DEADHEAD]
                    ?: EditLoadForm.deadheadText(loaded.deadheadMiles, DisplayUnits.isMetric)
                _uiState.update { state ->
                    val opened = state.copy(
                        isLoading = false,
                        original = loaded,
                        tripId = tripId,
                        loadDate = loadDate,
                        finishDate = finishDate,
                        lastDelDate = lastDel,
                        totalRate = totalRate,
                        totalMiles = totalMiles,
                        pointA = pointA,
                        pointB = pointB,
                        equipmentType = loaded.equipmentType,
                        disputeLoad = loaded,
                        deadhead = deadhead,
                        booking = BookingText.of(loaded),
                        stops = loaded.stops,
                        penalties = loaded.penalties,
                        focusFinish = focusFinish,
                    )
                    val baseline = savedStateHandle.get<String>(KEY_DRAFT) ?: opened.draftSignature().also {
                        savedStateHandle[KEY_DRAFT] = it
                    }
                    opened.copy(draftBaseline = baseline)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: SQLiteException) {
                if (generation != loadGeneration) return@launch
                _uiState.update {
                    it.copy(isLoading = false, loadError = e.message)
                }
            
            } catch (e: IOException) {
                if (generation != loadGeneration) return@launch
                _uiState.update {
                    it.copy(isLoading = false, loadError = e.message)
                }
            
            } catch (e: IllegalArgumentException) {
                if (generation != loadGeneration) return@launch
                _uiState.update {
                    it.copy(isLoading = false, loadError = e.message)
                }
            
            } catch (e: IllegalStateException) {
                if (generation != loadGeneration) return@launch
                _uiState.update {
                    it.copy(isLoading = false, loadError = e.message)
                }
            
            }
        }
    }

    companion object {
        private const val KEY_TRIP = "edit_trip_id"
        private const val KEY_DATE = "edit_load_date"
        private const val KEY_FINISH = "edit_finish_date"
        private const val KEY_RATE = "edit_total_rate"
        private const val KEY_MILES = "edit_total_miles"
        private const val KEY_A = "edit_point_a"
        private const val KEY_B = "edit_point_b"
        private const val KEY_DEADHEAD = "edit_deadhead"
        private const val KEY_DRAFT = "edit_load_draft_baseline"
    }
}
