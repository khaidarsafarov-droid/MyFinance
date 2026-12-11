package com.truckerload.data.preferences

import android.content.Context
import android.content.SharedPreferences
import androidx.core.content.edit
import com.truckerload.domain.goal.GoalViewMode
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.time.LocalDate

private const val KEY_VIEW_MODE = "goal_view_mode"
private const val KEY_FIXED_COSTS = "goal_weekly_fixed_costs"
private const val KEY_OFF_DAYS = "goal_off_days"
private const val OFF_DAYS_KEEP_DAYS = 70L
private const val KEY_NUDGES = "goal_nudges_enabled"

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

    private val _offDays = MutableStateFlow(readOffDays())

    /** Days marked "off / 34h reset" on the day plan (recent weeks only). */
    val offDays: StateFlow<Set<LocalDate>> = _offDays.asStateFlow()

    fun toggleOffDay(date: LocalDate, today: LocalDate) {
        val keepFrom = today.minusDays(OFF_DAYS_KEEP_DAYS)
        val next = _offDays.value.filter { !it.isBefore(keepFrom) }.toMutableSet()
        if (!next.add(date)) next.remove(date)
        prefs.edit { putStringSet(KEY_OFF_DAYS, next.map(LocalDate::toString).toSet()) }
        _offDays.value = next
    }

    private fun readOffDays(): Set<LocalDate> = prefs.getStringSet(KEY_OFF_DAYS, emptySet()).orEmpty()
        .mapNotNull { runCatching { LocalDate.parse(it) }.getOrNull() }
        .toSet()

    private val _nudgesEnabled = MutableStateFlow(prefs.getBoolean(KEY_NUDGES, true))

    /** Thursday / Saturday goal pushes; on by default, off from the goal edit form. */
    val nudgesEnabled: StateFlow<Boolean> = _nudgesEnabled.asStateFlow()

    fun setNudgesEnabled(on: Boolean) {
        prefs.edit { putBoolean(KEY_NUDGES, on) }
        _nudgesEnabled.value = on
    }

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
