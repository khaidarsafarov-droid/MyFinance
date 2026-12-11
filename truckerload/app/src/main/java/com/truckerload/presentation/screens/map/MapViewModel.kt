package com.truckerload.presentation.screens.map

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.truckerload.data.preferences.SelectedStateStore
import com.truckerload.data.repository.LoadRepository
import com.truckerload.domain.crowd.CrowdLaneAggregate
import com.truckerload.domain.crowd.CrowdRateReport
import com.truckerload.domain.crowd.CrowdStateSummary
import com.truckerload.presentation.components.USStateMetric
import com.truckerload.utils.runCatchingCancellable
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import javax.inject.Inject

data class MapUiState(
    val metrics: List<USStateMetric> = emptyList(),
    val selectedStateCode: String = "",
    val period: MapPeriod = MapPeriod.WEEK,
    val isLoading: Boolean = true,
    val totalReports: Int = 0,
    val hasAnyLoads: Boolean = false,
    val widenedFromEmptyWeek: Boolean = false,
    val stateSummary: CrowdStateSummary? = null,
    val topLanes: List<CrowdLaneAggregate> = emptyList(),
    val errorMessage: String? = null,
)

@HiltViewModel
@Suppress("MaxLineLength")
class MapViewModel @Inject constructor(private val loadRepository: LoadRepository, private val selectedStateStore: SelectedStateStore) :
    ViewModel() {

    private val _uiState = MutableStateFlow(
        MapUiState(selectedStateCode = selectedStateStore.current()),
    )
    val uiState = _uiState.asStateFlow()

    private var allLoadsReports: List<CrowdRateReport> = emptyList()
    private var knownLoadCount: Int = 0
    private var refreshJob: Job? = null
    private var refreshGeneration = 0
    private var periodChosenByUser = false
    private var requestedPeriod: MapPeriod = MapPeriod.WEEK

    init {
        refresh()
    }

    fun refresh() {
        refreshJob?.cancel()
        val generation = ++refreshGeneration
        refreshJob = viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, errorMessage = null) }
            runCatchingCancellable {
                val loads = withContext(Dispatchers.IO) { loadRepository.getAllLoadsOnce() }
                val reports = withContext(Dispatchers.Default) {
                    CrowdMapAggregator.reportsFromLoads(
                        loads,
                        windowMs = MapPeriod.YEAR.windowMs,
                    )
                }
                if (generation != refreshGeneration) return@runCatchingCancellable
                allLoadsReports = reports
                knownLoadCount = loads.size
                applySelection(_uiState.value.selectedStateCode)
            }.onFailure { error ->
                if (generation != refreshGeneration) return@onFailure
                _uiState.update {
                    it.copy(isLoading = false, errorMessage = error.toUiMessage())
                }
            }
        }
    }

    fun setSelectedState(code: String) {
        selectedStateStore.save(code)
        applySelection(code)
    }

    fun setPeriod(period: MapPeriod) {
        periodChosenByUser = true
        requestedPeriod = period
        if (refreshJob?.isActive == true) {
            _uiState.update { it.copy(period = period, widenedFromEmptyWeek = false) }
            return
        }
        val current = _uiState.value
        if (period == current.period && !current.widenedFromEmptyWeek) return
        applySelection(current.selectedStateCode)
    }

    private fun applySelection(selectedCode: String) {
        val now = System.currentTimeMillis()
        val choice = chooseMapPeriod(
            requested = if (periodChosenByUser) requestedPeriod else MapPeriod.WEEK,
            userChosen = periodChosenByUser,
            weekReports = countSince(now, MapPeriod.WEEK),
            monthReports = countSince(now, MapPeriod.MONTH),
            yearReports = countSince(now, MapPeriod.YEAR),
        )
        val cutoff = now - choice.period.windowMs
        val reports = allLoadsReports.filter { it.reportedAtMillis >= cutoff }
        publish(selectedCode, choice, reports)
    }

    private fun publish(selectedCode: String, choice: MapPeriodChoice, reports: List<CrowdRateReport>) {
        val summary = selectedCode.takeIf { it.isNotBlank() }?.let {
            CrowdMapAggregator.stateSummary(reports, it)
        }
        _uiState.update {
            it.copy(
                metrics = CrowdMapAggregator.heatmapFromOutbound(reports),
                selectedStateCode = selectedCode,
                period = choice.period,
                totalReports = reports.size,
                hasAnyLoads = knownLoadCount > 0,
                widenedFromEmptyWeek = choice.widenedFromEmptyWeek,
                stateSummary = summary,
                topLanes = CrowdMapAggregator.topLanes(reports),
                isLoading = false,
                errorMessage = null,
            )
        }
    }

    private fun countSince(now: Long, period: MapPeriod): Int {
        val cutoff = now - period.windowMs
        return allLoadsReports.count { it.reportedAtMillis >= cutoff }
    }

    private fun Throwable.toUiMessage(): String = localizedMessage ?: message ?: javaClass.simpleName
}
