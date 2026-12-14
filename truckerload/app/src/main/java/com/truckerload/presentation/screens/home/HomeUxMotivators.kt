package com.truckerload.presentation.screens.home

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import com.truckerload.domain.ux.ActivationChecklistFactory
import com.truckerload.domain.ux.ActivationStep
import com.truckerload.domain.ux.ChecklistDisplay
import com.truckerload.presentation.components.ActivationChecklistBanner
import com.truckerload.presentation.components.ActivationChecklistCard

/**
 * "Quick setup" checklist. Full card while the journal has no loads, a one-line banner after the
 * first load, hidden at 4 of 4 or after the driver closes it. Shown offline too (local-first).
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
) {
    val context = LocalContext.current
    val dismissed = rememberChecklistDismissed()
    var expanded by rememberSaveable { mutableStateOf(false) }
    val hasLoad = totalLoadCount > 0
    val checklist = remember(profileComplete, weeklyGoal, hasLoad, hasDiesel) {
        ActivationChecklistFactory.build(
            profileComplete = profileComplete,
            hasLoad = hasLoad,
            hasWeeklyGoal = weeklyGoal > 0,
            hasDiesel = hasDiesel,
        )
    }
    val display = ChecklistDisplay.resolve(totalLoadCount, checklist.allDone, dismissed)
    if (display == ChecklistDisplay.HIDDEN) return
    val onStep: (ActivationStep) -> Unit = { step ->
        when (step) {
            ActivationStep.PROFILE_SETUP -> onOpenProfile()
            ActivationStep.FIRST_LOAD -> onAddLoad()
            ActivationStep.WEEKLY_GOAL -> onWeeklyGoal()
            ActivationStep.FIRST_DIESEL -> onAddDiesel()
        }
    }
    val close = { HomeChecklistDismiss.dismiss(context) }

    Column(modifier = Modifier.fillMaxWidth()) {
        if (display == ChecklistDisplay.FULL || expanded) {
            ActivationChecklistCard(checklist = checklist, onStepClick = onStep, onDismiss = close)
        } else {
            ActivationChecklistBanner(checklist = checklist, onClick = { expanded = true }, onDismiss = close)
        }
    }
}
