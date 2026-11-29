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
        else -> context.getString(R.string.widget_goal_remaining, full(remaining))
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

/** Dashboard HUD: gauge, goal lines, week + RPM pill, trip-day line, Camera / Scanner / Diesel. */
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
                style = hudFace(c.colors.muted, s.weekSp, FontWeight.Medium, TextAlign.Center),
                maxLines = 1,
                modifier = GlanceModifier.fillMaxWidth().padding(bottom = s.gap.dp),
            )
        }
        Spacer(modifier = GlanceModifier.defaultWeight())
        HudGauge(c)
        if (s.goalLines > 0) {
            HudGoalLines(c, GlanceModifier.fillMaxWidth().padding(top = s.gap.dp), center = true)
        }
        Spacer(modifier = GlanceModifier.defaultWeight())
        if (s.days != HudDays.NONE) HudDayLine(c, GlanceModifier.fillMaxWidth().padding(top = s.gap.dp))
        if (s.days != HudDays.NONE && s.buttonCount > 0) Spacer(modifier = GlanceModifier.defaultWeight())
        if (s.buttonCount > 0) HudButtons(c, GlanceModifier.fillMaxWidth().padding(top = s.gap.dp))
    }
}

@Composable
private fun HudStrip(c: HudCtx) {
    val s = c.spec
    Row(modifier = GlanceModifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically) {
        HudGauge(c)
        if (s.goalLines > 0) {
            Spacer(modifier = GlanceModifier.width(s.gap.dp))
            HudGoalLines(c, GlanceModifier.defaultWeight(), center = false)
        } else {
            Spacer(modifier = GlanceModifier.defaultWeight())
        }
        if (s.buttonCount > 0) {
            Spacer(modifier = GlanceModifier.width(s.gap.dp))
            HudButtons(c, GlanceModifier.width(s.rightW.dp))
        }
    }
}

@Composable
private fun HudWide(c: HudCtx) {
    val s = c.spec
    Column(modifier = GlanceModifier.fillMaxSize()) {
        Row(modifier = GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
            Column(modifier = GlanceModifier.width(s.leftW.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                HudGauge(c)
                if (s.goalLines > 0) {
                    HudGoalLines(c, GlanceModifier.fillMaxWidth().padding(top = s.gap.dp), center = true)
                }
            }
            Spacer(modifier = GlanceModifier.width((s.gap * 2f).dp))
            Column(modifier = GlanceModifier.defaultWeight()) {
                Text(
                    text = c.model.texts.week,
                    style = hudFace(c.colors.muted, s.weekSp, FontWeight.Medium),
                    maxLines = 1,
                    modifier = GlanceModifier.fillMaxWidth()
                        .clickable(actionStartActivity(routeIntent(c.context, WidgetDeepLink.ROUTE_HOME))),
                )
                if (s.showRpm) {
                    Spacer(modifier = GlanceModifier.height(s.gap.dp))
                    HudRpmPill(c)
                }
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
    val bitmap = WidgetHudBitmaps.gauge(
        widthPx = wPx,
        heightPx = hPx,
        strokeRatio = s.stroke / s.gaugeW,
        fraction = c.model.fraction,
        fill = if (c.model.goalMet) c.colors.success else c.colors.accent,
        track = c.colors.track,
        tick = (c.colors.muted and 0x00FFFFFF) or (0x66 shl 24),
    )
    val t = c.model.texts
    val gross = if (s.shortGross) t.grossShort else t.grossFull
    Box(
        modifier = GlanceModifier.width(s.gaugeW.dp).height(s.gaugeH.dp)
            .clickable(actionStartActivity(routeIntent(c.context, WidgetDeepLink.ROUTE_HOME))),
        contentAlignment = Alignment.BottomCenter,
    ) {
        Image(
            provider = ImageProvider(bitmap),
            contentDescription = "${t.percent} · $gross",
            modifier = GlanceModifier.fillMaxSize(),
        )
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = t.percent,
                style = hudFace(if (c.model.goalMet) c.colors.success else c.colors.accent, s.percentSp, FontWeight.Bold, TextAlign.Center),
                maxLines = 1,
            )
            Text(
                text = gross,
                style = hudFace(c.colors.hero, s.grossSp, FontWeight.Bold, TextAlign.Center),
                maxLines = 1,
            )
        }
    }
}

@Composable
private fun HudGoalLines(c: HudCtx, modifier: GlanceModifier, center: Boolean) {
    val s = c.spec
    val t = c.model.texts
    val lines = when (s.goalLines) {
        1 -> listOf(if (s.shortGoal) t.singleShort else t.singleFull)

        else -> listOfNotNull(
            if (s.shortGoal) t.goalShort else t.goalFull,
            if (s.shortGoal) t.secondShort else t.secondFull,
        )
    }
    val align = if (center) TextAlign.Center else TextAlign.Start
    Column(
        modifier = modifier.clickable(actionStartActivity(routeIntent(c.context, WidgetDeepLink.ROUTE_WEEKLY_GOAL))),
        horizontalAlignment = if (center) Alignment.CenterHorizontally else Alignment.Start,
    ) {
        lines.forEachIndexed { i, line ->
            val color = when {
                c.model.goalMet -> c.colors.success
                i == 0 && lines.size > 1 -> c.colors.text
                else -> c.colors.muted
            }
            Text(
                text = line,
                style = hudFace(color, s.goalSp, if (i == 0) FontWeight.Medium else FontWeight.Normal, align),
                maxLines = 1,
                modifier = GlanceModifier.fillMaxWidth(),
            )
        }
    }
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
                text = day.amount,
                style = hudFace(if (day.isToday) c.colors.accent else c.colors.muted, s.dayAmountSp, FontWeight.Medium, TextAlign.Center),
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
                if (day.isToday || selected) c.colors.accent else c.colors.muted,
                s.dayLabelSp,
                if (day.isToday) FontWeight.Bold else FontWeight.Medium,
                TextAlign.Center,
            ),
            maxLines = 1,
            modifier = GlanceModifier.fillMaxWidth(),
        )
    }
}

@Composable
private fun HudButtons(c: HudCtx, modifier: GlanceModifier) {
    val s = c.spec
    val actions = CabinQuickAction.priority.take(s.buttonCount)
    val rows = actions.chunked(s.buttonCols.coerceAtLeast(1))
    Column(modifier = modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        rows.forEachIndexed { r, rowActions ->
            if (r > 0) Spacer(modifier = GlanceModifier.height(s.buttonGap.dp))
            Row(modifier = GlanceModifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                rowActions.forEachIndexed { i, action ->
                    if (i > 0) Spacer(modifier = GlanceModifier.width(s.buttonGap.dp))
                    HudButton(c, action, buttonWidthMod(s, rowActions.size))
                }
            }
        }
    }
}

/** Full rows share the width; a short last row keeps the same button width (centred). */
@Composable
private fun RowScope.buttonWidthMod(s: HudSpec, inRow: Int): GlanceModifier = if (s.form == HudForm.STRIP || inRow < s.buttonCols) {
    GlanceModifier.width(hudButtonWidth(s).dp)
} else {
    GlanceModifier.defaultWeight()
}

internal fun hudButtonWidth(s: HudSpec): Float = s.boxes.firstOrNull { it.name == "button-0" }?.w ?: HUD_MIN_TAP_DP

@Composable
private fun HudButton(c: HudCtx, action: CabinQuickAction, modifier: GlanceModifier) {
    val s = c.spec
    val label = c.context.getString(action.labelRes)
    Box(
        modifier = modifier.height(s.buttonH.dp)
            .hudSurface(R.drawable.hud_round_button, c.colors.buttonRim)
            .cornerRadius(18.dp)
            .padding(1.5.dp)
            .clickable(actionStartActivity(action.launchIntent(c.context))),
    ) {
        Box(
            modifier = GlanceModifier.fillMaxSize()
                .hudSurface(R.drawable.hud_round_button, c.colors.actionChip)
                .cornerRadius(17.dp),
            contentAlignment = Alignment.Center,
        ) {
            when (s.buttonStyle) {
                HudButtonStyle.STACKED -> Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    HudIcon(c, action, label)
                    Text(text = label, style = hudFace(c.colors.text, s.buttonLabelSp, FontWeight.Medium, TextAlign.Center), maxLines = 1)
                    Spacer(modifier = GlanceModifier.height(3.dp))
                    Box(
                        modifier = GlanceModifier.width(18.dp).height(3.dp).cornerRadius(2.dp).background(cabinColor(c.colors.accent)),
                    ) {}
                }

                HudButtonStyle.ROW -> Row(verticalAlignment = Alignment.CenterVertically) {
                    HudIcon(c, action, label)
                    Spacer(modifier = GlanceModifier.width(6.dp))
                    Text(text = label, style = hudFace(c.colors.text, s.buttonLabelSp, FontWeight.Medium), maxLines = 1)
                }

                HudButtonStyle.ICON -> HudIcon(c, action, label)
            }
        }
    }
}

@Composable
private fun HudIcon(c: HudCtx, action: CabinQuickAction, label: String) {
    Image(
        provider = ImageProvider(action.iconRes),
        contentDescription = label,
        colorFilter = ColorFilter.tint(cabinColor(c.colors.accent)),
        modifier = GlanceModifier.size(c.spec.buttonIcon.dp),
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
