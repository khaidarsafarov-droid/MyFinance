package com.truckerload.domain.ux

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ActivationChecklistTest {

    @Test
    fun `new driver starts at 0 of 4 with no pre-completed step`() {
        val checklist = ActivationChecklistFactory.build(
            profileComplete = false,
            hasLoad = false,
            hasWeeklyGoal = false,
            hasDiesel = false,
        )
        assertEquals(0, checklist.completedCount)
        assertEquals(4, checklist.totalCount)
        assertEquals(0f, checklist.progressFraction, 0.001f)
        assertEquals(ActivationStep.FIRST_LOAD, checklist.nextStep)
        assertFalse(checklist.allDone)
    }

    @Test
    fun `step order is first load, goal, fuel stop, name`() {
        val checklist = ActivationChecklistFactory.build(
            profileComplete = false,
            hasLoad = true,
            hasWeeklyGoal = false,
            hasDiesel = false,
        )
        assertEquals(
            listOf(
                ActivationStep.FIRST_LOAD,
                ActivationStep.WEEKLY_GOAL,
                ActivationStep.FIRST_DIESEL,
                ActivationStep.PROFILE_SETUP,
            ),
            checklist.steps.map { it.first },
        )
        assertEquals(1, checklist.completedCount)
        assertEquals(ActivationStep.WEEKLY_GOAL, checklist.nextStep)
    }

    @Test
    fun `progress increases with each completed step`() {
        val half = ActivationChecklistFactory.build(
            profileComplete = false,
            hasLoad = true,
            hasWeeklyGoal = true,
            hasDiesel = false,
        )
        assertEquals(2, half.completedCount)
        assertEquals(0.5f, half.progressFraction, 0.001f)

        val done = ActivationChecklistFactory.build(
            profileComplete = true,
            hasLoad = true,
            hasWeeklyGoal = true,
            hasDiesel = true,
        )
        assertTrue(done.allDone)
        assertEquals(1f, done.progressFraction, 0.001f)
        assertNull(done.nextStep)
    }

    @Test
    fun `display is full before the first load, collapsed after, hidden when done or dismissed`() {
        assertEquals(ChecklistDisplay.FULL, ChecklistDisplay.resolve(0, allDone = false, dismissed = false))
        assertEquals(ChecklistDisplay.COLLAPSED, ChecklistDisplay.resolve(3, allDone = false, dismissed = false))
        assertEquals(ChecklistDisplay.HIDDEN, ChecklistDisplay.resolve(3, allDone = true, dismissed = false))
        assertEquals(ChecklistDisplay.HIDDEN, ChecklistDisplay.resolve(0, allDone = false, dismissed = true))
    }
}
