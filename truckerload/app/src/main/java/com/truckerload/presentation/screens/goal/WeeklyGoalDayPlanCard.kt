package com.truckerload.presentation.screens.goal

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalLocale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.truckerload.R
import com.truckerload.domain.goal.DayLoadShare
import com.truckerload.domain.goal.DayPlanRow
import com.truckerload.domain.goal.DayPlanStatus
import com.truckerload.domain.goal.GoalHeadline
import com.truckerload.domain.goal.WeeklyGoalProgress
import com.truckerload.domain.money.Money
import com.truckerload.presentation.icons.AppIcons
import com.truckerload.presentation.theme.LocalBrandPalette
import com.truckerload.presentation.theme.LocalReduceMotion
import com.truckerload.presentation.theme.LocalSemantics
import java.time.LocalDate
import java.time.format.DateTimeFormatter

@Composable
internal fun WeeklyGoalDayPlanCard(
    progress: WeeklyGoalProgress,
    dayPlan: List<DayPlanRow>?,
    motionSettled: Boolean,
    modifier: Modifier = Modifier,
    tools: GoalPlanToolsUi = GoalPlanToolsUi(),
    onToggleOffDay: (LocalDate) -> Unit = {},
    viewingCurrentWeek: Boolean = true,
) {
    val brand = LocalBrandPalette.current
    val shape = RoundedCornerShape(24.dp)
    var expandedDate by rememberSaveable { mutableStateOf<String?>(null) }
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .clip(shape)
            .background(brand.card)
            .border(1.dp, brand.cardBorder, shape)
            .padding(horizontal = 16.dp, vertical = 16.dp),
    ) {
        DayPlanHeader(progress = progress, workDays = tools.workDays, showDaysLeft = viewingCurrentWeek)
        if (dayPlan != null) {
            DayPlanRows(
                progress = progress,
                dayPlan = dayPlan,
                motionSettled = motionSettled,
                tools = tools,
                expandedDate = expandedDate,
                onExpand = { expandedDate = it },
                onToggleOffDay = onToggleOffDay,
                viewingCurrentWeek = viewingCurrentWeek,
            )
        }
    }
}

@Composable
private fun DayPlanRows(
    progress: WeeklyGoalProgress,
    dayPlan: List<DayPlanRow>,
    motionSettled: Boolean,
    tools: GoalPlanToolsUi,
    expandedDate: String?,
    onExpand: (String?) -> Unit,
    onToggleOffDay: (LocalDate) -> Unit,
    viewingCurrentWeek: Boolean,
) {
    val brand = LocalBrandPalette.current
    val mode = when {
        !progress.targetAmount.isPositive() -> DayPlanMode.NO_GOAL
        GoalHeadline.isGoalMet(progress) -> DayPlanMode.GOAL_MET
        else -> DayPlanMode.PLAN
    }
    Column(modifier = Modifier.padding(top = 8.dp)) {
        dayPlan.forEachIndexed { index, row ->
            key(row.date) {
                val dateKey = row.date.toString()
                DayPlanLine(
                    row = row,
                    motionSettled = motionSettled,
                    index = index,
                    mode = mode,
                    ex = DayExpansion(
                        expanded = expandedDate == dateKey,
                        loads = tools.dayLoads[row.date].orEmpty(),
                        onToggle = { onExpand(if (expandedDate == dateKey) null else dateKey) },
                        onToggleOff = { onToggleOffDay(row.date) },
                        allowOffToggle = viewingCurrentWeek,
                    ),
                )
            }
        }
        DayPlanReconcile(plan = dayPlan, weekGross = progress.currentGross, color = brand.textSecondary)
    }
}

@Composable
private fun DayPlanReconcile(plan: List<DayPlanRow>, weekGross: Money, color: Color) {
    val planGross = plan.fold(Money.ZERO) { acc, row -> acc + row.gross }
    if (planGross.cents == weekGross.cents) return
    Text(
        text = stringResource(
            R.string.goal_day_plan_reconcile,
            planGross.wholeDollars(),
            weekGross.wholeDollars(),
        ),
        color = color,
        style = MaterialTheme.typography.bodySmall,
        modifier = Modifier.padding(top = 8.dp),
    )
}

@Composable
private fun DayPlanHeader(progress: WeeklyGoalProgress, workDays: Int, showDaysLeft: Boolean) {
    val brand = LocalBrandPalette.current
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = stringResource(R.string.goal_day_plan_title),
                color = brand.textPrimary,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
            )
            Text(
                text = if (workDays < 7) {
                    stringResource(R.string.goal_day_plan_norm_workdays, workDays)
                } else {
                    stringResource(R.string.goal_day_plan_norm)
                },
                color = brand.textSecondary,
                style = MaterialTheme.typography.labelMedium,
            )
        }
        // Once the goal is met the hero badge says so; a "1 day left" chip would read as unfinished work.
        // A closed week has no days left to plan, even though the calendar remainder is clamped to 1.
        if (showDaysLeft && !GoalHeadline.isGoalMet(progress)) {
            DaysLeftChip(daysLeft = progress.daysRemainingInWeek)
        }
    }
}

/** Expand state and actions for one day row. */
internal data class DayExpansion(
    val expanded: Boolean = false,
    val loads: List<DayLoadShare> = emptyList(),
    val onToggle: () -> Unit = {},
    val onToggleOff: () -> Unit = {},
    val allowOffToggle: Boolean = true,
)

@Composable
private fun DaysLeftChip(daysLeft: Int) {
    val semantic = LocalSemantics.current
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .background(semantic.warningContainer)
            .padding(horizontal = 10.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            AppIcons.CalendarMonth,
            contentDescription = null,
            tint = semantic.warning,
            modifier = Modifier.size(16.dp),
        )
        Text(
            text = stringResource(R.string.goal_days_left_chip, daysLeft),
            color = semantic.warning,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(start = 6.dp),
        )
    }
}

@Composable
private fun DayPlanLine(row: DayPlanRow, motionSettled: Boolean, index: Int, mode: DayPlanMode, ex: DayExpansion) {
    val reduce = LocalReduceMotion.current
    var shown by remember(row.date) { mutableStateOf(motionSettled || reduce) }
    LaunchedEffect(motionSettled, row.date) {
        if (motionSettled || reduce) shown = true
    }
    val locale = LocalLocale.current.platformLocale
    val dayName = row.date.format(DateTimeFormatter.ofPattern("EEEE", locale)).replaceFirstChar { char ->
        if (char.isLowerCase()) char.titlecase(locale) else char.toString()
    }
    val dayDate = row.date.format(DateTimeFormatter.ofPattern("d MMM", locale))
        .replace(".", "")
        .lowercase(locale)
    AnimatedVisibility(
        visible = shown,
        enter = if (reduce) {
            fadeIn(tween(0))
        } else {
            fadeIn(tween(durationMillis = 280, delayMillis = 36 * index)) +
                slideInVertically(tween(durationMillis = 280, delayMillis = 36 * index)) { it / 3 }
        },
    ) {
        Column {
            DayPlanRowContent(
                row = row,
                name = dayName,
                date = dayDate,
                mode = mode,
                expanded = ex.expanded,
                onClick = ex.onToggle,
            )
            AnimatedVisibility(visible = ex.expanded) {
                GoalDayLoadsPanel(
                    row = row,
                    loads = ex.loads,
                    onToggleOff = ex.onToggleOff,
                    allowOffToggle = ex.allowOffToggle,
                )
            }
        }
    }
}

@Composable
@Suppress("MaxLineLength")
private fun DayPlanRowContent(row: DayPlanRow, name: String, date: String, mode: DayPlanMode, expanded: Boolean, onClick: () -> Unit) {
    val brand = LocalBrandPalette.current
    val neutral = isNeutralMark(row, mode)
    val statusCd = stringResource(
        when {
            row.offDay -> R.string.goal_day_off_cd
            neutral -> R.string.goal_day_neutral_cd
            else -> row.status.contentDescriptionRes()
        },
    )
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .clickable(onClickLabel = stringResource(R.string.goal_day_expand_cd, name), onClick = onClick)
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        when {
            row.offDay -> OffDayMark(contentDescription = statusCd)
            neutral -> NeutralDayMark(contentDescription = statusCd)
            else -> DayStatusMark(row = row, contentDescription = statusCd)
        }
        Spacer(Modifier.width(12.dp))
        DayPlanDayLabels(row = row, dayName = name, dayDate = date, modifier = Modifier.weight(1f))
        DayPlanAmountColumn(row = row, mode = mode)
        Spacer(Modifier.width(4.dp))
        Icon(
            imageVector = if (expanded) AppIcons.ExpandLess else AppIcons.ExpandMore,
            contentDescription = null,
            tint = brand.primary,
            modifier = Modifier.size(24.dp),
        )
    }
}

/** Day plan copy depends on whether a goal exists and whether it is already met. */
internal enum class DayPlanMode { PLAN, NO_GOAL, GOAL_MET }

/**
 * No goal: no fake check marks or "100% of plan". Goal met: a short day is not
 * shamed with a minus. Today keeps its ring in both cases.
 */
private fun isNeutralMark(row: DayPlanRow, mode: DayPlanMode): Boolean = when (mode) {
    DayPlanMode.PLAN -> false
    DayPlanMode.NO_GOAL -> row.status != DayPlanStatus.TODAY
    DayPlanMode.GOAL_MET -> row.status == DayPlanStatus.PAST_MISSED || row.status == DayPlanStatus.FUTURE
}

private fun DayPlanStatus.contentDescriptionRes(): Int = when (this) {
    DayPlanStatus.TODAY -> R.string.goal_day_today_cd
    DayPlanStatus.PAST_MET -> R.string.goal_day_met_cd
    DayPlanStatus.PAST_MISSED -> R.string.goal_day_missed_cd
    DayPlanStatus.FUTURE -> R.string.goal_day_future_cd
    DayPlanStatus.FUTURE_BOOKED -> R.string.goal_day_booked_cd
}

@Composable
private fun OffDayMark(contentDescription: String) {
    val brand = LocalBrandPalette.current
    Box(
        modifier = Modifier
            .size(28.dp)
            .clip(CircleShape)
            .background(brand.container)
            .semantics { this.contentDescription = contentDescription },
        contentAlignment = Alignment.Center,
    ) {
        Icon(AppIcons.DarkMode, contentDescription = null, tint = brand.textSecondary, modifier = Modifier.size(16.dp))
    }
}

@Composable
private fun NeutralDayMark(contentDescription: String) {
    val brand = LocalBrandPalette.current
    Box(
        modifier = Modifier
            .size(28.dp)
            .semantics { this.contentDescription = contentDescription },
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .size(8.dp)
                .clip(CircleShape)
                .background(brand.textSecondary),
        )
    }
}

@Composable
private fun DayPlanDayLabels(row: DayPlanRow, dayName: String, dayDate: String, modifier: Modifier = Modifier) {
    val brand = LocalBrandPalette.current
    val today = row.status == DayPlanStatus.TODAY
    Column(modifier = modifier) {
        Text(
            text = dayName,
            color = brand.textPrimary,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
        )
        Text(
            text = if (today) stringResource(R.string.goal_day_today, dayDate) else dayDate,
            color = if (today) brand.primary else brand.textSecondary,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = if (today) FontWeight.SemiBold else FontWeight.Normal,
            maxLines = 1,
        )
    }
}

@Composable
private fun DayPlanAmountColumn(row: DayPlanRow, mode: DayPlanMode) {
    val brand = LocalBrandPalette.current
    val futureEmpty = row.status == DayPlanStatus.FUTURE
    val booked = row.status == DayPlanStatus.FUTURE_BOOKED
    val amount = when {
        row.offDay && !row.gross.isPositive() -> "—"
        row.offDay -> row.gross.wholeDollars()
        futureEmpty && mode != DayPlanMode.PLAN -> "—"
        futureEmpty -> row.needed.wholeDollars()
        else -> row.gross.wholeDollars()
    }
    val caption = when {
        row.offDay -> stringResource(R.string.goal_day_off)
        futureEmpty && mode == DayPlanMode.GOAL_MET -> stringResource(R.string.goal_day_goal_closed)
        futureEmpty && mode == DayPlanMode.NO_GOAL -> ""
        futureEmpty -> stringResource(R.string.goal_day_needed)
        mode == DayPlanMode.NO_GOAL -> stringResource(R.string.goal_day_fact_plain)
        booked -> stringResource(R.string.goal_day_by_load, row.planPercent)
        else -> stringResource(R.string.goal_day_fact, row.planPercent)
    }
    Column(horizontalAlignment = Alignment.End) {
        Text(
            text = amount,
            color = if (booked) brand.textSecondary else brand.textPrimary,
            style = MaterialTheme.typography.titleMedium.copy(fontFeatureSettings = "tnum"),
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.End,
            maxLines = 1,
        )
        if (caption.isNotEmpty()) {
            Text(
                text = caption,
                color = brand.textSecondary,
                style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                textAlign = TextAlign.End,
                maxLines = 1,
            )
        }
    }
}

@Composable
private fun DayStatusMark(row: DayPlanRow, contentDescription: String) {
    val brand = LocalBrandPalette.current
    val mark = Modifier.semantics { this.contentDescription = contentDescription }
    when (row.status) {
        DayPlanStatus.PAST_MET -> Box(
            modifier = mark
                .size(28.dp)
                .clip(CircleShape)
                .background(brand.primary),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                AppIcons.Check,
                contentDescription = null,
                tint = brand.onPrimary,
                modifier = Modifier.size(16.dp),
            )
        }

        DayPlanStatus.TODAY -> {
            val track = brand.container
            val fill = brand.primary
            Canvas(modifier = mark.size(28.dp)) {
                val stroke = 3.dp.toPx()
                val arc = Size(size.width - stroke, size.height - stroke)
                val topLeft = Offset(stroke / 2f, stroke / 2f)
                drawArc(
                    color = track,
                    startAngle = -90f,
                    sweepAngle = 360f,
                    useCenter = false,
                    topLeft = topLeft,
                    size = arc,
                    style = Stroke(width = stroke, cap = StrokeCap.Round),
                )
                if (row.planFraction > 0f) {
                    drawArc(
                        color = fill,
                        startAngle = -90f,
                        sweepAngle = 360f * row.planFraction,
                        useCenter = false,
                        topLeft = topLeft,
                        size = arc,
                        style = Stroke(width = stroke, cap = StrokeCap.Round),
                    )
                }
            }
        }

        DayPlanStatus.PAST_MISSED -> Box(
            modifier = mark.size(28.dp),
            contentAlignment = Alignment.Center,
        ) {
            Box(
                modifier = Modifier
                    .size(28.dp)
                    .border(2.dp, brand.textSecondary, CircleShape),
            )
            Box(
                modifier = Modifier
                    .width(10.dp)
                    .height(2.dp)
                    .background(brand.textSecondary),
            )
        }

        DayPlanStatus.FUTURE -> Box(
            modifier = mark
                .size(28.dp)
                .border(2.dp, brand.textSecondary, CircleShape),
        )

        DayPlanStatus.FUTURE_BOOKED -> {
            val track = brand.container
            val fill = brand.primary.copy(alpha = 0.55f)
            Canvas(modifier = mark.size(28.dp)) {
                val stroke = 3.dp.toPx()
                val arc = Size(size.width - stroke, size.height - stroke)
                val topLeft = Offset(stroke / 2f, stroke / 2f)
                drawArc(
                    color = track,
                    startAngle = -90f,
                    sweepAngle = 360f,
                    useCenter = false,
                    topLeft = topLeft,
                    size = arc,
                    style = Stroke(width = stroke, cap = StrokeCap.Round),
                )
                if (row.planFraction > 0f) {
                    drawArc(
                        color = fill,
                        startAngle = -90f,
                        sweepAngle = 360f * row.planFraction,
                        useCenter = false,
                        topLeft = topLeft,
                        size = arc,
                        style = Stroke(width = stroke, cap = StrokeCap.Round),
                    )
                }
            }
        }
    }
}
