package com.truckerload.presentation.screens.home

import androidx.compose.runtime.staticCompositionLocalOf
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.truckerload.data.repository.FinanceRecordsRepository
import com.truckerload.domain.finance.FinanceMetrics
import com.truckerload.domain.finance.FinancePeriods
import com.truckerload.domain.finance.PeriodKind
import com.truckerload.domain.week.WeekStartRuntime
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import java.time.LocalDate
import javax.inject.Inject

/** This week's Est. Operating Net; null until the week has a fuel, expense or maintenance record. */
@HiltViewModel
class HomeWeekNetViewModel @Inject constructor(finance: FinanceRecordsRepository) : ViewModel() {
    val weekNetCents: StateFlow<Long?> = finance.observe()
        .map { records ->
            val wsd = WeekStartRuntime.loads.javaDayOfWeek
            val window = FinancePeriods.window(PeriodKind.WEEK, LocalDate.now(), 0, wsd, null, null)
            val totals = FinanceMetrics.totals(records, window)
            totals.estOperatingNetCents.takeIf { totals.hasCostRecords }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_MS), null)

    private companion object {
        const val STOP_MS = 5_000L
    }
}

/** Provided by [HomeScreen]; previews and screenshot hosts see null (no net line). */
internal val LocalHomeWeekNetCents = staticCompositionLocalOf<Long?> { null }
