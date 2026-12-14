package com.truckerload.domain.ux

/**
 * "Quick setup" checklist shared by Android and iOS: four real steps, no pre-completed
 * "account created" step, so a new driver starts at 0 of 4.
 */
enum class ActivationStep {
    FIRST_LOAD,
    WEEKLY_GOAL,
    FIRST_DIESEL,
    PROFILE_SETUP,
}

data class ActivationChecklist(val steps: List<Pair<ActivationStep, Boolean>>) {
    val completedCount: Int get() = steps.count { it.second }
    val totalCount: Int get() = steps.size
    val allDone: Boolean get() = steps.isNotEmpty() && steps.all { it.second }

    val progressFraction: Float
        get() = if (totalCount == 0) 0f else completedCount.toFloat() / totalCount.toFloat()

    val incompleteSteps: List<ActivationStep>
        get() = steps.filterNot { it.second }.map { it.first }

    /** The step the collapsed banner points at. */
    val nextStep: ActivationStep?
        get() = incompleteSteps.firstOrNull()
}

@Suppress("MaxLineLength")
object ActivationChecklistFactory {
    fun build(profileComplete: Boolean, hasLoad: Boolean, hasWeeklyGoal: Boolean, hasDiesel: Boolean): ActivationChecklist =
        ActivationChecklist(
            steps = listOf(
                ActivationStep.FIRST_LOAD to hasLoad,
                ActivationStep.WEEKLY_GOAL to hasWeeklyGoal,
                ActivationStep.FIRST_DIESEL to hasDiesel,
                ActivationStep.PROFILE_SETUP to profileComplete,
            ),
        )
}

/** How the checklist appears on Home. */
enum class ChecklistDisplay {
    HIDDEN,
    FULL,
    COLLAPSED,
    ;

    companion object {
        /**
         * Full card while the journal has no loads, one-line banner after the first load.
         * Hidden when all steps are done or the driver closed it. Works offline (local-first).
         */
        fun resolve(totalLoads: Int, allDone: Boolean, dismissed: Boolean): ChecklistDisplay = when {
            allDone || dismissed -> HIDDEN
            totalLoads <= 0 -> FULL
            else -> COLLAPSED
        }
    }
}
