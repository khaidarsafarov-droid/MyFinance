package com.truckerload.domain.goal

import com.truckerload.utils.shiftWeekNumberAndYear
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class GoalWeekSelectionTest {

    @Test
    fun `nothing selected follows the current week`() {
        val window = GoalWeekSelection.window(selected = null, current = 12 to 2026)
        assertTrue(window.viewingCurrentWeek)
        assertEquals(12, window.weekNumber)
        assertEquals(2026, window.year)
    }

    @Test
    fun `step back then forward returns to the clock`() {
        val current = 10 to 2026
        val previous = GoalWeekSelection.step(null, -1, current)
        assertEquals(shiftWeekNumberAndYear(10, 2026, -1), previous)
        assertNull(GoalWeekSelection.step(previous, 1, current))
        assertTrue(GoalWeekSelection.window(null, current).viewingCurrentWeek)
    }

    @Test
    fun `the forward step cannot enter a future week`() {
        val current = 10 to 2026
        assertNull(GoalWeekSelection.step(null, 1, current))
        val previous = GoalWeekSelection.step(null, -1, current)
        assertNull(GoalWeekSelection.step(previous, 5, current))
    }

    @Test
    fun `two steps back stay on that closed week`() {
        val current = 10 to 2026
        val once = GoalWeekSelection.step(null, -1, current)
        val twice = GoalWeekSelection.step(once, -1, current)
        assertEquals(shiftWeekNumberAndYear(10, 2026, -2), twice)
        val window = GoalWeekSelection.window(twice, current)
        assertFalse(window.viewingCurrentWeek)
        assertEquals(twice!!.first, window.weekNumber)
        assertEquals(twice.second, window.year)
    }

    @Test
    fun `a pin the clock has caught is the current week again`() {
        val current = 10 to 2026
        val window = GoalWeekSelection.window(selected = current, current = current)
        assertTrue(window.viewingCurrentWeek)
        assertEquals(10, window.weekNumber)
        assertNull(GoalWeekSelection.step(current, 0, current))
    }

    @Test
    fun `week 1 steps into the previous week-year`() {
        val current = 1 to 2026
        val previous = GoalWeekSelection.step(null, -1, current)
        val window = GoalWeekSelection.window(previous, current)
        assertFalse(window.viewingCurrentWeek)
        assertEquals(previous!!.first, window.weekNumber)
        assertEquals(previous.second, window.year)
        assertTrue(previous.second < current.second || previous.first != current.first)
    }
}
