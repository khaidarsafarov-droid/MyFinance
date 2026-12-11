package com.truckerload.presentation.screens.analytics

import android.app.Application
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.truckerload.R
import com.truckerload.data.preferences.AnalyticsShareNameStore
import com.truckerload.data.preferences.UserProfileStore
import com.truckerload.data.repository.FinanceRecordsRepository
import com.truckerload.data.repository.FinanceSnapshot
import com.truckerload.data.repository.social.ProfileRepository
import com.truckerload.domain.finance.MyNumbers
import com.truckerload.domain.finance.MyNumbersView
import com.truckerload.domain.finance.PeriodKind
import com.truckerload.domain.model.Load
import com.truckerload.domain.week.WeekStartRuntime
import com.truckerload.utils.AnalyticsExportShare
import com.truckerload.utils.AnalyticsOwnerName
import com.truckerload.utils.AnalyticsShareFormat
import com.truckerload.utils.BrandConstants
import com.truckerload.utils.MyNumbersExport
import com.truckerload.utils.analyticsExportLabels
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.time.LocalDate
import javax.inject.Inject

data class AnalyticsShareReady(val file: File, val format: AnalyticsShareFormat, val caption: String)

enum class ChartMode { GROSS, NET }

enum class RouteSort { PER_MILE, GROSS }

enum class WeekdayMode { AVG_PER_ACTIVE_DAY, TOTAL }

/** My numbers period pills. */
val NUMBERS_PERIODS: List<PeriodKind> = listOf(
    PeriodKind.WEEK,
    PeriodKind.TWELVE_WEEKS,
    PeriodKind.MONTH,
    PeriodKind.QUARTER,
    PeriodKind.YTD,
    PeriodKind.ALL,
)

data class AnalyticsUiState(
    val isLoading: Boolean = true,
    val kind: PeriodKind = PeriodKind.TWELVE_WEEKS,
    val offset: Int = 0,
    val view: MyNumbersView? = null,
    val loads: List<Load> = emptyList(),
    val chartMode: ChartMode = ChartMode.GROSS,
    val routeSort: RouteSort = RouteSort.PER_MILE,
    val weekdayMode: WeekdayMode = WeekdayMode.AVG_PER_ACTIVE_DAY,
    val selectedBucketIndex: Int? = null,
    /** Years with data for the stepper picker. */
    val years: List<Int> = emptyList(),
    val ownerGivenName: String = "",
    val ownerFamilyName: String = "",
    val shareReady: AnalyticsShareReady? = null,
    val error: String? = null,
) {
    val selectedBucketLoads: List<Load>
        get() {
            val ids = selectedBucketIndex?.let { view?.buckets?.getOrNull(it)?.loadIds }?.toSet() ?: return emptyList()
            return loads.filter { it.id in ids }
        }
}

@HiltViewModel
class AnalyticsViewModel @Inject constructor(
    private val finance: FinanceRecordsRepository,
    private val profileRepository: ProfileRepository,
    private val userProfileStore: UserProfileStore,
    private val shareNameStore: AnalyticsShareNameStore,
    private val app: Application,
) : ViewModel() {

    private val _uiState = MutableStateFlow(AnalyticsUiState())
    val uiState: StateFlow<AnalyticsUiState> = _uiState.asStateFlow()
    private var snapshot: FinanceSnapshot? = null

    init {
        viewModelScope.launch {
            finance.observeWithLoads()
                .catch { e ->
                    val message = e.message ?: app.getString(R.string.analytics_error_loading)
                    _uiState.update { it.copy(isLoading = false, error = message) }
                }
                .collect { snap ->
                    snapshot = snap
                    recompute(resetSelection = false)
                }
        }
        viewModelScope.launch {
            combine(userProfileStore.profile, profileRepository.watchMyProfile()) { user, social ->
                AnalyticsOwnerName.fromProfile(
                    givenName = user?.givenName,
                    familyName = user?.familyName,
                    email = user?.email,
                    socialDisplayName = social.displayName,
                )
            }.collect { (profileGiven, profileFamily) ->
                val given = shareNameStore.given().ifBlank { profileGiven }
                val family = shareNameStore.family().ifBlank { profileFamily }
                _uiState.update { it.copy(ownerGivenName = given, ownerFamilyName = family) }
            }
        }
    }

    private fun recompute(resetSelection: Boolean) {
        val snap = snapshot ?: return
        val state = _uiState.value
        val wsd = WeekStartRuntime.loads.javaDayOfWeek
        val view = MyNumbers.view(snap.records, state.kind, state.offset, LocalDate.now(), wsd)
        val years = snap.records.allDates().mapNotNull { it.take(YEAR_LEN).toIntOrNull() }.distinct().sortedDescending()
        val lastWithLoads = view.buckets.indexOfLast { it.loadIds.isNotEmpty() }.takeIf { it >= 0 }
        _uiState.update {
            it.copy(
                isLoading = false,
                error = null,
                view = view,
                loads = snap.loads,
                years = years,
                selectedBucketIndex = if (resetSelection || it.selectedBucketIndex == null) {
                    lastWithLoads
                } else {
                    it.selectedBucketIndex.takeIf { idx -> idx < view.buckets.size } ?: lastWithLoads
                },
            )
        }
    }

    fun selectPeriod(kind: PeriodKind) {
        _uiState.update { it.copy(kind = kind, offset = 0) }
        recompute(resetSelection = true)
    }

    fun stepPeriod(delta: Int) {
        _uiState.update { it.copy(offset = (it.offset + delta).coerceAtMost(0)) }
        recompute(resetSelection = true)
    }

    /** Stepper label picker: jump to [year] (YTD/whole year for past years). */
    fun jumpToYear(year: Int) {
        val now = LocalDate.now().year
        _uiState.update { it.copy(kind = PeriodKind.YTD, offset = (year - now).coerceAtMost(0)) }
        recompute(resetSelection = true)
    }

    fun setChartMode(mode: ChartMode) = _uiState.update { it.copy(chartMode = mode) }

    fun setRouteSort(sort: RouteSort) = _uiState.update { it.copy(routeSort = sort) }

    fun setWeekdayMode(mode: WeekdayMode) = _uiState.update { it.copy(weekdayMode = mode) }

    fun selectBucket(index: Int) = _uiState.update { it.copy(selectedBucketIndex = index) }

    fun refresh() = recompute(resetSelection = false)

    fun shareAnalytics(format: AnalyticsShareFormat, givenName: String, familyName: String, periodLabel: String) {
        val state = _uiState.value
        val view = state.view ?: return
        viewModelScope.launch {
            val given = givenName.trim()
            val family = familyName.trim()
            _uiState.update { it.copy(ownerGivenName = given, ownerFamilyName = family) }
            val owner = AnalyticsOwnerName.display(given, family)
            runCatching {
                withContext(Dispatchers.IO) {
                    shareNameStore.save(given, family)
                    val labels = analyticsExportLabels(app, periodLabel, owner)
                    val dashboard = MyNumbersExport.dashboard(view, state.loads)
                    val key = "${view.kind.key}_${view.window.startIso}_${view.window.endIso}"
                    val file = AnalyticsExportShare.writeReport(app, dashboard, labels, format, key)
                    AnalyticsShareReady(file, format, caption(labels.title, labels.period, owner))
                }
            }.onSuccess { ready ->
                _uiState.update { it.copy(shareReady = ready, error = null) }
            }.onFailure {
                _uiState.update { it.copy(shareReady = null, error = app.getString(R.string.analytics_share_failed)) }
            }
        }
    }

    private fun caption(title: String, period: String, owner: String): String = if (owner.isBlank()) {
        app.getString(R.string.analytics_share_caption, BrandConstants.DISPLAY_NAME, title, period)
    } else {
        app.getString(R.string.analytics_share_caption_named, BrandConstants.DISPLAY_NAME, title, period, owner)
    }

    fun clearShareReady() {
        _uiState.update { it.copy(shareReady = null) }
    }

    private companion object {
        const val YEAR_LEN = 4
    }
}
