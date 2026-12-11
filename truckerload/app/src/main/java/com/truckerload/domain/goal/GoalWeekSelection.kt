package com.truckerload.domain.goal

import com.truckerload.utils.shiftWeekNumberAndYear

/** The reporting week the goal screen is showing. */
data class GoalWeekWindow(
    val weekNumber: Int,
    val year: Int,
    /** False when the driver is browsing a closed week. Stats stay read-only there. */
    val viewingCurrentWeek: Boolean,
)

/**
 * Week paging for the goal screen, matching the iOS goal tab.
 *
 * A null selection follows the clock, so Saturday night rolls into the new week
 * on its own. Stepping onto the current week clears the pin. Weeks after the
 * current one are not selectable.
 */
object GoalWeekSelection {
    /** Week numbers stay under 54, so year × 100 orders weeks across the new year. */
    private const val WEEKS_KEY_STRIDE = 100L

    fun window(selected: Pair<Int, Int>?, current: Pair<Int, Int>): GoalWeekWindow {
        val pinned = pinnedPast(selected, current)
        return if (pinned == null) {
            GoalWeekWindow(current.first, current.second, viewingCurrentWeek = true)
        } else {
            GoalWeekWindow(pinned.first, pinned.second, viewingCurrentWeek = false)
        }
    }

    /**
     * Move [delta] reporting weeks from the week on screen.
     * Returns null when the result is the current week or would land in the future.
     */
    fun step(selected: Pair<Int, Int>?, delta: Int, current: Pair<Int, Int>): Pair<Int, Int>? {
        if (delta == 0) return pinnedPast(selected, current)
        val base = window(selected, current)
        val next = shiftWeekNumberAndYear(base.weekNumber, base.year, delta)
        return pinnedPast(next, current)
    }

    /** A selection that is still strictly before [current], or null to follow the clock. */
    private fun pinnedPast(selected: Pair<Int, Int>?, current: Pair<Int, Int>): Pair<Int, Int>? =
        selected?.takeIf { weekKey(it) < weekKey(current) }

    private fun weekKey(week: Pair<Int, Int>): Long = week.second * WEEKS_KEY_STRIDE + week.first
}
