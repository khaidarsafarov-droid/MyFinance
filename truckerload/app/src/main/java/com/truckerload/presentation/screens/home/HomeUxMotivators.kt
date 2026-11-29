package com.truckerload.presentation.screens.home

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import com.truckerload.domain.ux.ActivationChecklistFactory
import com.truckerload.domain.ux.ActivationStep
import com.truckerload.presentation.components.ActivationChecklistCard

/**
 * Newcomer-only next steps. The week hero lives in [PeriodSummarySection] so Home
 * has one place the eye lands first.
 */
@Composable
fun HomeUxMotivators(
    onAddLoad: () -> Unit,
    onWeeklyGoal: () -> Unit,
    onAddDiesel: () -> Unit,
    onOpenProfile: () -> Unit,
    totalLoadCount: Int,
    profileComplete: Boolean,
    weeklyGoal: Double,
    hasDiesel: Boolean = false,
    isOffline: Boolean = false,
) {
    // Offline banner on Home takes priority so the two messages are not stacked.
    if (isOffline) return

    val hasLoad = totalLoadCount > 0
    val checklist = remember(profileComplete, weeklyGoal, hasLoad, hasDiesel) {
        ActivationChecklistFactory.build(
            profileComplete = profileComplete,
            hasLoad = hasLoad,
            hasWeeklyGoal = weeklyGoal > 0,
            hasDiesel = hasDiesel,
        )
    }
    if (checklist.allDone) return

    Column(modifier = Modifier.fillMaxWidth()) {
        ActivationChecklistCard(
            checklist = checklist,
            onStepClick = { step ->
                when (step) {
                    ActivationStep.ACCOUNT_READY -> Unit
                    ActivationStep.PROFILE_SETUP -> onOpenProfile()
                    ActivationStep.FIRST_LOAD -> onAddLoad()
                    ActivationStep.WEEKLY_GOAL -> onWeeklyGoal()
                    ActivationStep.FIRST_DIESEL -> onAddDiesel()
                }
            },
        )
    }
}
