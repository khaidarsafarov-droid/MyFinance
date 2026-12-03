@file:Suppress("MagicNumber", "MaxLineLength")

package com.truckerload.widget.glance

import android.content.Context
import android.graphics.Typeface
import android.text.TextPaint
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.ColorFilter
import androidx.glance.GlanceModifier
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.LocalSize
import androidx.glance.action.actionParametersOf
import androidx.glance.action.clickable
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.cornerRadius
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.ContentScale
import androidx.glance.layout.Row
import androidx.glance.layout.RowScope
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.layout.width
import androidx.glance.text.FontFamily
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextAlign
import androidx.glance.text.TextStyle
import com.truckerload.R
import com.truckerload.domain.goal.PaceStatus
import com.truckerload.domain.week.WeekStartDay
import com.truckerload.widget.WidgetCabinColors
import com.truckerload.widget.WidgetDeepLink
import com.truckerload.widget.WidgetHudBitmaps
import com.truckerload.widget.WidgetStats
import com.truckerload.widget.WidgetStatsFormatter
import com.truckerload.widget.WidgetWeekDayHelper
import com.truckerload.widget.formatSplitWeekRange
import java.time.LocalDate
import java.util.Locale

/** Glance has no res-font hook; widgets use the system sans. */
private val HudFace = FontFamily("sans-serif")

/** Real text metrics (system sans, user font scale); never narrower than [ApproxHudMeasure]. */
internal class PaintHudMeasure(private val fontScale: Float) : HudMeasure {
    private val regular = TextPaint(TextPaint.ANTI_ALIAS_FLAG).apply { typeface = Typeface.SANS_SERIF }
    private val bold = TextPaint(TextPaint.ANTI_ALIAS_FLAG).apply { typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD) }

    override fun widthDp(text: String, sp: Float, bold: Boolean): Float {
        val paint = if (bold) this.bold else regular
        paint.textSize = sp * fontScale
        val real = paint.measureText(text) * 1.03f + 2f
        return maxOf(real, ApproxHudMeasure.widthDp(text, sp * fontScale, bold))
    }

    override fun lineDp(sp: Float): Float = ApproxHudMeasure.lineDp(sp * fontScale)
}

/** One day on the trip-day line. */
internal data class HudDay(val label: String, val amount: String, val isToday: Boolean, val isFuture: Boolean, val hasLoad: Boolean)

internal data class HudModel(val texts: HudTexts, val fraction: Float, val goalMet: Boolean, val hasGoal: Boolean, val days: List<HudDay>)

/** «$6,800 left · $2,267/day» or «· ahead» — the long goal line also tells the pace (GB-73 widget). */
internal fun remainingWithPace(context: Context, shown: WidgetStats, remaining: String): String = when {
    shown.goalPaceStatus == PaceStatus.AHEAD.name -> context.getString(R.string.widget_goal_remaining_ahead, remaining)

    shown.goalPaceStatus == PaceStatus.BEHIND.name && shown.goalDailyNeeded > 0.0 -> {
        val perDay = WidgetStatsFormatter.formatShortUsd(shown.goalDailyNeeded)
        context.getString(R.string.widget_goal_remaining_behind, remaining, perDay)
    }

    else -> context.getString(R.string.widget_goal_remaining, remaining)
}

@Suppress("LongMethod", "CyclomaticComplexMethod")
internal fun hudModel(
    context: Context,
    shown: WidgetStats,
    week: WidgetStats,
    today: LocalDate = LocalDate.now(),
    weekRange: String? = null,
): HudModel {
    val gross = shown.totalLoadRate
    val goal = shown.weeklyProfitGoal
    val hasGoal = goal > 0.0
    val goalMet = hasGoal && gross >= goal
    val remaining = if (shown.goalRemainingAmount > 0.0) shown.goalRemainingAmount else (goal - gross).coerceAtLeast(0.0)
    val over = (gross - goal).coerceAtLeast(0.0)
    val full = WidgetStatsFormatter::formatGrossUsd
    val short = WidgetStatsFormatter::formatShortUsd
    val goalMetText = context.getString(R.string.widget_goal_met)
    val noGoal = context.getString(R.string.widget_goal_not_set)
    val goalFull = when {
        !hasGoal -> noGoal
        goalMet -> goalMetText
        else -> context.getString(R.string.widget_metric_goal_value, full(goal))
    }
    val goalShort = when {
        !hasGoal -> noGoal
        goalMet -> goalMetText
        else -> context.getString(R.string.widget_metric_goal_value, short(goal))
    }
    val secondFull = when {
        !hasGoal -> null
        goalMet -> context.getString(R.string.widget_goal_over, full(over))
        else -> remainingWithPace(context, shown, full(remaining))
    }
    val secondShort = when {
        !hasGoal -> null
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
    val range = weekRange?.takeIf { it.isNotBlank() }
        ?: formatSplitWeekRange(weekStart, weekStart.plusDays(6), Locale.getDefault()).ifBlank { shown.weekLabel }
    val texts = HudTexts(
        percent = if (hasGoal) "${kotlin.math.round(shown.goalProgressPercent.coerceAtLeast(0f)).toInt()}%" else "—",
        grossFull = full(gross),
        grossShort = short(gross),
        goalFull = goalFull,
        goalShort = goalShort,
        secondFull = secondFull,
        secondShort = secondShort,
        singleFull = if (hasGoal && !goalMet) secondFull!! else goalFull,
        singleShort = if (hasGoal && !goalMet) secondShort!! else goalShort,
        week = range,
        rpm = context.getString(R.string.widget_rpm_pill, WidgetStatsFormatter.formatUsdRpm(shown.currentWeeklyRpm)),
        dayLabels = days.map { it.label },
        dayAmounts = days.map { it.amount },
        buttonLabels = CabinQuickAction.priority.map { context.getString(it.labelRes) },
    )
    val fraction = if (hasGoal) (shown.goalProgressPercent / 100f).coerceIn(0f, 1f) else 0f
    return HudModel(texts, fraction, goalMet, hasGoal, days)
}

/** Dashboard HUD: gauge, week + RPM pill, goal lines, trip-day line, Camera / Scanner / Diesel. */
@Composable
internal fun HudBody(
    context: Context,
    shown: WidgetStats,
    week: WidgetStats,
    selectedOffset: Int,
    today: LocalDate = LocalDate.now(),
    weekRange: String? = null,
) {
    val size = LocalSize.current
    val colors = LocalCabinColors.current
    val model = hudModel(context, shown, week, today, weekRange)
    val measure = PaintHudMeasure(context.resources.configuration.fontScale.coerceAtLeast(0.5f))
    val spec = hudLayoutFor(size.width.value, size.height.value, model.texts, measure, LocalWidgetSizeMode.current)
    val ctx = HudCtx(context, spec, model, colors, selectedOffset)
    Box(
        modifier = GlanceModifier.fillMaxSize()
            .hudSurface(R.drawable.hud_round_plate, colors.bg)
            .cornerRadius(spec.corner.dp)
            .padding(horizontal = spec.padH.dp, vertical = spec.padV.dp),
    ) {
        when (spec.form) {
            HudForm.STACK -> HudStack(ctx)
            HudForm.STRIP -> HudStrip(ctx)
            HudForm.WIDE -> HudWide(ctx)
        }
    }
}

private class HudCtx(val context: Context, val spec: HudSpec, val model: HudModel, val colors: WidgetCabinColors, val selectedOffset: Int)

@Composable
private fun HudStack(c: HudCtx) {
    val s = c.spec
    Column(modifier = GlanceModifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
        if (s.showWeek) {
            Text(
                text = c.model.texts.week,
                style = hudFace(c.colors.secondary, s.weekSp, FontWeight.Medium, TextAlign.Center),
                maxLines = 1,
                modifier = GlanceModifier.fillMaxWidth().padding(bottom = s.gap.dp),
            )
        }
        Spacer(modifier = GlanceModifier.defaultWeight())
        HudGauge(c)
        if (s.showRpm || s.goalLines > 0) {
            HudInfo(c, GlanceModifier.fillMaxWidth().padding(top = s.gap.dp), week = false, center = true)
        }
        Spacer(modifier = GlanceModifier.defaultWeight())
        if (s.buttonCount > 0) HudButtons(c, GlanceModifier.fillMaxWidth().padding(top = s.gap.dp))
    }
}

@Composable
private fun HudStrip(c: HudCtx) {
    val s = c.spec
    Row(modifier = GlanceModifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically) {
        HudGauge(c)
        if (s.showRpm || s.goalLines > 0) {
            Spacer(modifier = GlanceModifier.width(s.gap.dp))
            HudInfo(c, GlanceModifier.width(s.infoW.dp), week = false, center = false)
        }
        // Buttons hug the right edge; whatever width is left stays between the info and the buttons.
        Spacer(modifier = GlanceModifier.defaultWeight())
        if (s.buttonCount > 0) HudButtons(c, GlanceModifier)
    }
}

@Composable
private fun HudWide(c: HudCtx) {
    val s = c.spec
    Column(modifier = GlanceModifier.fillMaxSize()) {
        Row(modifier = GlanceModifier.fillMaxWidth().height(s.topH.dp), verticalAlignment = Alignment.CenterVertically) {
            HudGauge(c)
            Spacer(modifier = GlanceModifier.width((s.gap * 2f).dp))
            Column(modifier = GlanceModifier.defaultWeight()) {
                HudInfo(c, GlanceModifier.fillMaxWidth(), week = s.showWeek, center = false)
                if (s.days == HudDays.INLINE) {
                    Spacer(modifier = GlanceModifier.height(s.gap.dp))
                    HudDayLine(c, GlanceModifier.fillMaxWidth())
                }
            }
        }
        Spacer(modifier = GlanceModifier.defaultWeight())
        if (s.days == HudDays.ROW) {
            HudDayLine(c, GlanceModifier.fillMaxWidth().padding(top = s.gap.dp))
            Spacer(modifier = GlanceModifier.defaultWeight())
        }
        if (s.buttonCount > 0) HudButtons(c, GlanceModifier.fillMaxWidth().padding(top = s.gap.dp))
    }
}

@Composable
private fun HudGauge(c: HudCtx) {
    val s = c.spec
    val density = c.context.resources.displayMetrics.density
    val (wPx, hPx) = WidgetHudBitmaps.gaugePx(s.gaugeW, s.gaugeH, density)
    val fill = if (c.model.goalMet) c.colors.success else c.colors.accent
    val bitmap = WidgetHudBitmaps.gauge(
        widthPx = wPx,
        heightPx = hPx,
        fraction = c.model.fraction,
        fill = fill,
        track = c.colors.track,
        tick = (c.colors.secondary and 0x00FFFFFF) or (0x99 shl 24),
        notch = (c.colors.bg and 0x00FFFFFF) or (0xB3 shl 24),
    )
    val t = c.model.texts
    val gross = if (s.shortGross) t.grossShort else t.grossFull
    Box(
        modifier = GlanceModifier.width(s.gaugeW.dp).height(s.gaugeH.dp)
            .clickable(actionStartActivity(routeIntent(c.context, WidgetDeepLink.ROUTE_HOME))),
        contentAlignment = Alignment.TopCenter,
    ) {
        Image(
            provider = ImageProvider(bitmap),
            contentDescription = "${t.percent} · $gross",
            modifier = GlanceModifier.fillMaxSize(),
        )
        Column(
            modifier = GlanceModifier.fillMaxWidth().padding(top = s.gaugeTextTop.coerceAtLeast(0f).dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                text = t.percent,
                style = hudFace(fill, s.percentSp, FontWeight.Bold, TextAlign.Center),
                maxLines = 1,
            )
            Text(
                text = gross,
                style = hudFace(if (c.model.goalMet) c.colors.success else c.colors.hero, s.grossSp, FontWeight.Bold, TextAlign.Center),
                maxLines = 1,
            )
        }
    }
}

/** Week dates + RPM pill, then «Цель» / «Осталось»; each pair stacked or side by side as the spec decides. */
@Composable
private fun HudInfo(c: HudCtx, modifier: GlanceModifier, week: Boolean, center: Boolean) {
    val s = c.spec
    val hAlign = if (center) Alignment.CenterHorizontally else Alignment.Start
    val inlineHeader = s.headerInline && week && s.showRpm
    val parts = buildList {
        if (inlineHeader) add(InfoPart.HEADER)
        if (!inlineHeader && week) add(InfoPart.WEEK)
        if (!inlineHeader && s.showRpm) add(InfoPart.RPM)
        if (s.goalLines > 0) add(InfoPart.GOAL)
    }
    Column(modifier = modifier, horizontalAlignment = hAlign) {
        parts.forEachIndexed { i, part ->
            if (i > 0) Spacer(modifier = GlanceModifier.height(s.gap.dp))
            when (part) {
                InfoPart.HEADER -> Row(modifier = GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    HudWeek(c, center = false)
                    Spacer(modifier = GlanceModifier.defaultWeight())
                    HudRpmPill(c)
                }

                InfoPart.WEEK -> HudWeek(c, center)

                InfoPart.RPM -> HudRpmPill(c)

                InfoPart.GOAL -> HudGoalLines(c, center)
            }
        }
    }
}

private enum class InfoPart { HEADER, WEEK, RPM, GOAL }

@Composable
private fun HudWeek(c: HudCtx, center: Boolean) {
    Text(
        text = c.model.texts.week,
        style = hudFace(c.colors.secondary, c.spec.weekSp, FontWeight.Medium, if (center) TextAlign.Center else TextAlign.Start),
        maxLines = 1,
        modifier = GlanceModifier.clickable(actionStartActivity(routeIntent(c.context, WidgetDeepLink.ROUTE_HOME))),
    )
}

@Composable
private fun HudGoalLines(c: HudCtx, center: Boolean) {
    val s = c.spec
    val t = c.model.texts
    val lines = when (s.goalLines) {
        1 -> listOf(if (s.shortGoal) t.singleShort else t.singleFull)

        else -> listOfNotNull(
            if (s.shortGoal) t.goalShort else t.goalFull,
            if (s.shortGoal) t.secondShort else t.secondFull,
        )
    }
    val click = GlanceModifier.clickable(actionStartActivity(routeIntent(c.context, WidgetDeepLink.ROUTE_WEEKLY_GOAL)))
    if (s.linesInline && lines.size > 1) {
        Row(modifier = click, verticalAlignment = Alignment.CenterVertically) {
            HudGoalLine(c, lines[0], emphasis = false, center)
            Spacer(modifier = GlanceModifier.width((s.gap * 2f).dp))
            HudGoalLine(c, lines[1], emphasis = true, center)
        }
    } else {
        Column(modifier = click, horizontalAlignment = if (center) Alignment.CenterHorizontally else Alignment.Start) {
            lines.forEachIndexed { i, text -> HudGoalLine(c, text, emphasis = lines.size == 1 || i == 1, center) }
        }
    }
}

/** «Осталось» (or the single line) is bold ink; «Цель» is secondary; everything turns success-green once the goal is met. */
@Composable
private fun HudGoalLine(c: HudCtx, text: String, emphasis: Boolean, center: Boolean) {
    val color = when {
        c.model.goalMet -> c.colors.success
        emphasis -> c.colors.text
        else -> c.colors.secondary
    }
    Text(
        text = text,
        style = hudFace(
            color,
            c.spec.goalSp,
            if (emphasis) FontWeight.Bold else FontWeight.Medium,
            if (center) TextAlign.Center else TextAlign.Start,
        ),
        maxLines = 1,
    )
}

@Composable
private fun HudRpmPill(c: HudCtx) {
    val s = c.spec
    Box(
        modifier = GlanceModifier
            .hudSurface(R.drawable.hud_round_pill, c.colors.pillBg)
            .cornerRadius(999.dp)
            .padding(horizontal = s.rpmPadH.dp, vertical = s.rpmPadV.dp)
            .clickable(actionStartActivity(routeIntent(c.context, WidgetDeepLink.ROUTE_STATS))),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = c.model.texts.rpm,
            style = hudFace(c.colors.pillText, s.rpmSp, FontWeight.Bold),
            maxLines = 1,
        )
    }
}

@Composable
private fun HudDayLine(c: HudCtx, modifier: GlanceModifier) {
    val todayLabel = c.context.getString(R.string.widget_day_today)
    val todayIndex = c.model.days.indexOfFirst { it.isToday }
    Row(modifier = modifier, verticalAlignment = Alignment.Top) {
        c.model.days.forEachIndexed { i, day ->
            HudDayCell(c, i, day, todayIndex, todayLabel, GlanceModifier.defaultWeight())
        }
    }
}

/** Day amount as drawn: `10.2k` without the `$` when the cells are tight (see [HudSpec.dayAmountsBare]). */
internal fun hudDayAmount(s: HudSpec, amount: String): String = if (s.dayAmountsBare) amount.removePrefix("$") else amount

@Suppress("LongParameterList")
@Composable
private fun RowScope.HudDayCell(c: HudCtx, i: Int, day: HudDay, todayIndex: Int, todayLabel: String, modifier: GlanceModifier) {
    val s = c.spec
    val selected = i == c.selectedOffset && !day.isToday
    val cell = if (day.isFuture) {
        modifier
    } else {
        modifier.clickable(actionRunCallback<SelectWidgetDayAction>(actionParametersOf(SelectWidgetDayAction.DAY_OFFSET to i)))
    }
    val passed = todayIndex < 0 || i <= todayIndex
    val dotColor = when {
        day.isToday || selected -> c.colors.accent
        day.hasLoad -> c.colors.text
        else -> c.colors.track
    }
    val dot = if (day.isToday || selected) s.todayDotDp else s.dotDp
    Column(modifier = cell, horizontalAlignment = Alignment.CenterHorizontally) {
        if (s.showDayAmounts) {
            Text(
                text = hudDayAmount(s, day.amount),
                style = hudFace(
                    if (day.isToday || selected) c.colors.accent else c.colors.secondary,
                    s.dayAmountSp,
                    if (day.isToday) FontWeight.Bold else FontWeight.Medium,
                    TextAlign.Center,
                ),
                maxLines = 1,
                modifier = GlanceModifier.fillMaxWidth(),
            )
        }
        Box(modifier = GlanceModifier.fillMaxWidth().height(s.dotAreaDp.dp), contentAlignment = Alignment.Center) {
            Box(
                modifier = GlanceModifier.fillMaxWidth().height(2.dp)
                    .background(cabinColor(if (passed) c.colors.accent else c.colors.track)),
            ) {}
            Image(
                provider = ImageProvider(R.drawable.hud_dot),
                contentDescription = if (day.isToday) todayLabel else day.label,
                colorFilter = ColorFilter.tint(cabinColor(dotColor)),
                modifier = GlanceModifier.size(dot.dp),
            )
        }
        Text(
            text = day.label,
            style = hudFace(
                if (day.isToday || selected) c.colors.accent else c.colors.secondary,
                s.dayLabelSp,
                if (day.isToday) FontWeight.Bold else FontWeight.Medium,
                TextAlign.Center,
            ),
            maxLines = 1,
            modifier = GlanceModifier.fillMaxWidth(),
        )
    }
}

/** Full rows use the spec width; a short last row stretches to the block width (a lone Diesel spans it all). */
@Composable
private fun HudButtons(c: HudCtx, modifier: GlanceModifier) {
    val s = c.spec
    val actions = CabinQuickAction.priority.take(s.buttonCount)
    val rows = actions.chunked(s.buttonCols.coerceAtLeast(1))
    Column(modifier = modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        rows.forEachIndexed { r, rowActions ->
            if (r > 0) Spacer(modifier = GlanceModifier.height(s.buttonGap.dp))
            val rowMod = if (s.form == HudForm.STRIP) GlanceModifier else GlanceModifier.fillMaxWidth()
            Row(modifier = rowMod, horizontalAlignment = Alignment.CenterHorizontally) {
                rowActions.forEachIndexed { i, action ->
                    if (i > 0) Spacer(modifier = GlanceModifier.width(s.buttonGap.dp))
                    HudButton(c, action, buttonWidthMod(s, rowActions.size))
                }
            }
        }
    }
}

@Composable
private fun RowScope.buttonWidthMod(s: HudSpec, inRow: Int): GlanceModifier = if (s.form == HudForm.STRIP || inRow == s.buttonCols) {
    GlanceModifier.width(hudButtonWidth(s).dp)
} else {
    GlanceModifier.defaultWeight()
}

internal fun hudButtonWidth(s: HudSpec): Float = s.boxes.firstOrNull { it.name == "button-0" }?.w ?: HUD_MIN_TAP_DP

/** Accent bar on top only when a stacked button has room for it. */
internal fun hudButtonBar(s: HudSpec): Boolean = s.buttonStyle == HudButtonStyle.STACKED && s.buttonH >= 56f

@Composable
private fun HudButton(c: HudCtx, action: CabinQuickAction, modifier: GlanceModifier) {
    val s = c.spec
    val label = c.context.getString(action.labelRes)
    Box(
        modifier = modifier.height(s.buttonH.dp)
            .hudSurface(R.drawable.hud_round_button, c.colors.buttonRim)
            .cornerRadius(14.dp)
            .padding(1.dp)
            .clickable(actionStartActivity(action.launchIntent(c.context))),
    ) {
        Box(
            modifier = GlanceModifier.fillMaxSize()
                .hudSurface(R.drawable.hud_round_button, c.colors.actionChip)
                .cornerRadius(13.dp),
            contentAlignment = Alignment.Center,
        ) {
            when (s.buttonStyle) {
                HudButtonStyle.STACKED -> Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    if (hudButtonBar(s)) {
                        Box(
                            modifier = GlanceModifier.width(18.dp).height(3.dp)
                                .hudSurface(R.drawable.hud_round_pill, c.colors.accent).cornerRadius(2.dp),
                        ) {}
                        Spacer(modifier = GlanceModifier.height(4.dp))
                    }
                    HudIcon(c, action, label, s.buttonIcon)
                    Text(text = label, style = hudFace(c.colors.text, s.buttonLabelSp, FontWeight.Medium, TextAlign.Center), maxLines = 1)
                }

                HudButtonStyle.ROW -> Row(verticalAlignment = Alignment.CenterVertically) {
                    HudIcon(c, action, label, s.buttonIcon)
                    Spacer(modifier = GlanceModifier.width(6.dp))
                    Text(text = label, style = hudFace(c.colors.text, s.buttonLabelSp, FontWeight.Medium), maxLines = 1)
                }

                HudButtonStyle.ICON -> HudIcon(c, action, label, hudIconOnly(s))
            }
        }
    }
}

/** Icon-only buttons get a larger glyph (no label competes for the space). */
internal fun hudIconOnly(s: HudSpec): Float = minOf(s.buttonH * 0.5f, hudButtonWidth(s) * 0.5f, 28f).coerceAtLeast(s.buttonIcon)

@Composable
private fun HudIcon(c: HudCtx, action: CabinQuickAction, label: String, sizeDp: Float) {
    Image(
        provider = ImageProvider(action.iconRes),
        contentDescription = label,
        colorFilter = ColorFilter.tint(cabinColor(c.colors.accent)),
        modifier = GlanceModifier.size(sizeDp.dp),
    )
}

/** Tinted rounded shape: corners render on every API (cornerRadius clips only on 31+). */
@Composable
private fun GlanceModifier.hudSurface(shape: Int, argb: Int): GlanceModifier =
    background(ImageProvider(shape), ContentScale.FillBounds, ColorFilter.tint(cabinColor(argb)))

@Composable
private fun hudFace(argb: Int, sp: Float, weight: FontWeight, align: TextAlign = TextAlign.Start): TextStyle = TextStyle(
    color = cabinColor(argb),
    fontSize = sp.sp,
    fontWeight = weight,
    fontFamily = HudFace,
    textAlign = align,
)
