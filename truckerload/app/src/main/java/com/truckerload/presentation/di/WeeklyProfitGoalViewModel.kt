package com.truckerload.presentation.di

import androidx.lifecycle.ViewModel
import com.truckerload.data.preferences.WeeklyProfitGoalStore
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.StateFlow
import javax.inject.Inject

/** Weekly profit-goal amount for home and tablet dashboards. */
@HiltViewModel
class WeeklyProfitGoalViewModel @Inject constructor(private val store: WeeklyProfitGoalStore) : ViewModel() {
    val goalAmount: StateFlow<Double> = store.goalAmount

    /** Saves the weekly goal entered from the Home "Set goal" sheet. */
    fun saveGoal(amount: Double): Boolean = amount > 0.0 && store.save(amount).isSuccess
}
