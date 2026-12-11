@file:Suppress("MaxLineLength")

package com.truckerload.presentation.screens.map

import android.app.Application
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.truckerload.data.preferences.RateMapPrefsStore
import com.truckerload.data.repository.FinanceRecordsRepository
import com.truckerload.data.repository.FinanceSnapshot
import com.truckerload.domain.ratemap.RateMapDirection
import com.truckerload.domain.ratemap.RateMapLoad
import com.truckerload.domain.ratemap.RateMapMilesBasis
import com.truckerload.domain.ratemap.RateMapPeriod
import com.truckerload.domain.ratemap.RateMapPrefs
import com.truckerload.domain.ratemap.RateMapResult
import com.truckerload.domain.week.WeekStartRuntime
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.LocalDate
import javax.inject.Inject

data class MapUiState(
    val isLoading: Boolean = true,
    val errorMessage: String? = null,
    val prefs: RateMapPrefs = RateMapPrefs(),
    val view: RateMapView = RateMapView.EMPTY,
    val hasAnyLoads: Boolean = false,
) {
    val result: RateMapResult get() = view.result

    /** Saved state, shown only while it has trips in the period. */
    val selectedStateCode: String get() = view.selectedCode.orEmpty()
}

/** Rate map: the driver's own $/mi by pickup (outbound) or delivery (inbound) state; live from Room. */
@HiltViewModel
class MapViewModel @Inject constructor(private val finance: FinanceRecordsRepository, app: Application) : ViewModel() {

    private val prefsStore = RateMapPrefsStore(app)
    private val _uiState = MutableStateFlow(MapUiState(prefs = prefsStore.current.value))
    val uiState: StateFlow<MapUiState> = _uiState.asStateFlow()

    /** True once the driver taps a period chip; then an empty period is shown as is, not widened. */
    private val pickedThisSession = MutableStateFlow(false)
    private var job: Job? = null

    init {
        collect()
    }

    fun refresh() {
        _uiState.update { it.copy(isLoading = true, errorMessage = null) }
        collect()
    }

    private fun collect() {
        job?.cancel()
        job = viewModelScope.launch {
            combine(finance.observeWithLoads(), prefsStore.current, pickedThisSession) { snap, prefs, picked ->
                val loads = rateMapLoads(snap)
                val view = RateMapView.build(loads, prefs, picked, LocalDate.now(), WeekStartRuntime.loads.javaDayOfWeek)
                MapUiState(isLoading = false, prefs = prefs, view = view, hasAnyLoads = snap.records.loads.isNotEmpty())
            }.catch { e ->
                _uiState.update { it.copy(isLoading = false, errorMessage = e.localizedMessage ?: e.javaClass.simpleName) }
            }.collect { state -> _uiState.value = state }
        }
    }

    fun setPeriod(period: RateMapPeriod) {
        pickedThisSession.value = true
        prefsStore.update { it.copy(period = period) }
    }

    fun setDirection(direction: RateMapDirection) = prefsStore.update { it.copy(direction = direction) }

    fun setMilesBasis(basis: RateMapMilesBasis) = prefsStore.update { it.copy(milesBasis = basis) }

    fun setSelectedState(code: String) = prefsStore.update { it.copy(selectedState = code.takeIf { c -> c.isNotBlank() }) }

    companion object {
        /** Joins finance loads (dates, cents, miles) with the load's pickup/delivery state by id. */
        fun rateMapLoads(snap: FinanceSnapshot): List<RateMapLoad> {
            val byId = snap.loads.associateBy { it.id }
            return snap.records.loads.map { f ->
                val load = byId[f.id]
                RateMapLoad(
                    id = f.id,
                    businessDate = f.businessDate,
                    originState = load?.let(StateOfLoad::origin),
                    destState = load?.let(StateOfLoad::dest),
                    rateCents = f.rateCents,
                    loadedMiles = f.loadedMiles,
                    deadheadMiles = f.deadheadMiles,
                )
            }
        }
    }
}
