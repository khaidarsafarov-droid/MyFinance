package com.truckerload.data.preferences

import android.content.Context
import android.content.SharedPreferences
import androidx.core.content.edit
import com.truckerload.domain.goal.GoalViewMode
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

private const val KEY_VIEW_MODE = "goal_view_mode"
private const val KEY_FIXED_COSTS = "goal_weekly_fixed_costs"

/**
 * Goal-screen options that are not the goal amount itself: gross vs after-diesel
 * basis and weekly fixed truck costs for the breakeven mark. Per account, like
 * [WeeklyProfitGoalStore].
 */
class GoalPlanPrefs(context: Context, userId: String = defaultGoalUserId(context)) {
    private val prefs: SharedPreferences = context.applicationContext.getSharedPreferences(
        "truckerload_goal_plan_${AccountIds.sanitizeFilePart(userId)}",
        Context.MODE_PRIVATE,
    )

    private val _viewMode = MutableStateFlow(readMode())
    val viewMode: StateFlow<GoalViewMode> = _viewMode.asStateFlow()

    private val _fixedCosts = MutableStateFlow(prefs.getString(KEY_FIXED_COSTS, null)?.toDoubleOrNull() ?: 0.0)

    /** Dollars per week; 0 means "not set". */
    val fixedCosts: StateFlow<Double> = _fixedCosts.asStateFlow()

    fun setViewMode(mode: GoalViewMode) {
        prefs.edit { putString(KEY_VIEW_MODE, mode.name) }
        _viewMode.value = mode
    }

    fun setFixedCosts(dollars: Double) {
        val value = dollars.coerceAtLeast(0.0)
        prefs.edit { putString(KEY_FIXED_COSTS, value.toString()) }
        _fixedCosts.value = value
    }

    private fun readMode(): GoalViewMode {
        val raw = prefs.getString(KEY_VIEW_MODE, null)
        return GoalViewMode.entries.firstOrNull { it.name == raw } ?: GoalViewMode.GROSS
    }
}

private fun defaultGoalUserId(ctx: Context): String = AuthStore(ctx).currentUserIdOrNull() ?: AccountIds.LOCAL_DEV
