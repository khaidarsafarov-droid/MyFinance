@file:Suppress("MagicNumber", "MaxLineLength")

package com.truckerload.widget.glance

import android.content.Context
import com.truckerload.R
import com.truckerload.domain.goal.PaceStatus
import com.truckerload.domain.week.WeekStartDay
import com.truckerload.widget.WidgetStats
import com.truckerload.widget.WidgetStatsFormatter
import com.truckerload.widget.WidgetWeekDayHelper
import com.truckerload.widget.formatSplitWeekRange
import java.time.LocalDate
import java.util.Locale

/** Which configured metrics the HUD is allowed to paint. */
internal data class HudDisplayPrefs(
    val showGross: Boolean = true,
    val showPace: Boolean = true,
    val showGoal: Boolean = true,
    val weekRange: String? = null,
)

/** One day on the trip-day line. */
internal data class HudDay(val label: String, val amount: String, val isToday: Boolean, val isFuture: Boolean, val hasLoad: Boolean)

internal data class HudModel(val texts: HudTexts, val fraction: Float, val goalMet: Boolean, val hasGoal: Boolean, val days: List<HudDay>)

/** «$6,800 left · $2,267/day» or «· ahead» — the long goal line also tells the pace. */
internal fun remainingWithPace(context: Context, shown: WidgetStats, remaining: String, perDay: String): String = when {
    shown.goalPaceStatus == PaceStatus.AHEAD.name -> context.getString(R.string.widget_goal_remaining_ahead, remaining)

    shown.goalPaceStatus == PaceStatus.BEHIND.name && shown.goalDailyNeeded > 0.0 ->
        context.getString(R.string.widget_goal_remaining_behind, remaining, perDay)

    else -> context.getString(R.string.widget_goal_remaining, remaining)
}

/** Locale of an [com.truckerload.utils.AppLocale.wrap] context, not the raw device default. */
internal fun widgetLocale(context: Context): Locale {
    val locales = context.resources.configuration.locales
    return if (locales.isEmpty) Locale.getDefault() else locales[0]
}

@Suppress("LongMethod", "CyclomaticComplexMethod")
internal fun hudModel(
    context: Context,
    shown: WidgetStats,
    week: WidgetStats,
    today: LocalDate = LocalDate.now(),
    prefs: HudDisplayPrefs = HudDisplayPrefs(),
): HudModel {
    val gross = shown.totalLoadRate
    val goal = shown.weeklyProfitGoal
    val goalDefined = goal > 0.0
    val goalMet = prefs.showGoal && HudGoalMath.goalMet(gross, goal)
    val remaining = if (shown.goalRemainingAmount > 0.0) shown.goalRemainingAmount else (goal - gross).coerceAtLeast(0.0)
    val over = (gross - goal).coerceAtLeast(0.0)
    val hidden = context.getString(R.string.widget_amount_hidden)
    fun full(value: Double) = if (prefs.showGross) WidgetStatsFormatter.formatGrossUsd(value) else hidden
    fun short(value: Double) = if (prefs.showGross) WidgetStatsFormatter.formatShortUsd(value) else hidden
    val goalMetText = context.getString(R.string.widget_goal_met)
    val noGoal = context.getString(R.string.widget_goal_not_set)
    val goalFull = when {
        !prefs.showGoal -> ""
        !goalDefined -> noGoal
        goalMet -> goalMetText
        else -> context.getString(R.string.widget_metric_goal_value, full(goal))
    }
    val goalShort = when {
        !prefs.showGoal -> ""
        !goalDefined -> noGoal
        goalMet -> goalMetText
        else -> context.getString(R.string.widget_metric_goal_value, short(goal))
    }
    val secondFull = when {
        !prefs.showGoal || !goalDefined -> null
        goalMet -> context.getString(R.string.widget_goal_over, full(over))
        prefs.showPace -> remainingWithPace(context, shown, full(remaining), short(shown.goalDailyNeeded))
        else -> context.getString(R.string.widget_goal_remaining, full(remaining))
    }
    val secondShort = when {
        !prefs.showGoal || !goalDefined -> null
        goalMet -> context.getString(R.string.widget_goal_over, short(over))
        else -> context.getString(R.string.widget_goal_remaining, short(remaining))
    }
    val weekStart = WidgetWeekDayHelper.startOfWeek(today)
    val labels = WidgetWeekDayHelper.localizedLabels(context, WeekStartDay.fromJavaDayOfWeek(weekStart.dayOfWeek))
    val chips = WidgetWeekDayHelper.chips(week.weekLoadMask, today = today, weekStart = weekStart, labels = labels)
    val days = chips.mapIndexed { i, chip ->
        val g = week.dayGross.getOrElse(i) { 0.0 }
        HudDay(chip.label, if (g > 0.0) short(g) else "—", chip.isToday, chip.isFuture, chip.hasLoad || g > 0.0)
    }
    val locale = widgetLocale(context)
    val range = prefs.weekRange?.takeIf { it.isNotBlank() }
        ?: formatSplitWeekRange(weekStart, weekStart.plusDays(6), locale).ifBlank { shown.weekLabel }
    val rpmAmount = if (prefs.showGross) WidgetStatsFormatter.formatUsdRpm(shown.currentWeeklyRpm) else hidden
    val texts = HudTexts(
        percent = if (prefs.showGoal && goalDefined) "${HudGoalMath.percent(gross, goal)}%" else "—",
        grossFull = full(gross),
        grossShort = short(gross),
        goalFull = goalFull,
        goalShort = goalShort,
        secondFull = secondFull,
        secondShort = secondShort,
        singleFull = if (prefs.showGoal && goalDefined && !goalMet) secondFull!! else goalFull,
        singleShort = if (prefs.showGoal && goalDefined && !goalMet) secondShort!! else goalShort,
        week = range,
        rpm = context.getString(R.string.widget_rpm_pill, rpmAmount),
        dayLabels = days.map { it.label },
        dayAmounts = days.map { it.amount },
        buttonLabels = CabinQuickAction.priority.map { context.getString(it.labelRes) },
    )
    val fraction = if (prefs.showGoal && goalDefined) HudGoalMath.fraction(gross, goal) else 0f
    return HudModel(texts, fraction, goalMet, prefs.showGoal && goalDefined, days)
}
