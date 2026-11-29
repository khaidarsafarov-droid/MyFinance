package com.truckerload.presentation.di

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.truckerload.data.local.entities.LoadStatsAgg
import com.truckerload.data.repository.DieselRepository
import com.truckerload.data.repository.LoadRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import javax.inject.Inject

/** All-time journal size for the newcomer checklist on Home. */
@HiltViewModel
@Suppress("MaxLineLength")
class HomeJournalStatsViewModel @Inject constructor(loadRepository: LoadRepository, dieselRepository: DieselRepository) : ViewModel() {
    val totalStats: StateFlow<LoadStatsAgg> = loadRepository.watchTotalLoadStats()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), LoadStatsAgg(0, 0.0, 0L))
    val hasDiesel: StateFlow<Boolean> = dieselRepository.getAllDiesel()
        .map { fills -> fills.isNotEmpty() }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), false)
    private companion object {
        const val STOP_TIMEOUT_MS = 5_000L
    }
}
