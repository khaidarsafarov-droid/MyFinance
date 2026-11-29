@file:Suppress("MagicNumber", "MaxLineLength")

package com.truckerload.widget.glance

import com.truckerload.widget.WidgetSizeMode
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min

/**
 * Dashboard HUD widget layout. Pure: no Android types, so the size decision can be unit-tested
 * across any width × height.
 *
 * The launcher hands us the exact cell size ([androidx.glance.appwidget.SizeMode.Exact] on API 31+).
 * Every candidate in [HudCandidates] (richest first) is sized by one scale `s`; for each we search the
 * largest `s` whose boxes fit BOTH the width and the height. A richer candidate wins only while its
 * gauge stays within [HudFeatures.ratio] of the largest gauge any candidate can reach, so a small cell
 * keeps a readable gauge instead of cramming every block in.
 */
internal interface HudMeasure {
    /** Width of one line of [text] in dp at [sp] (already includes font scale). */
    fun widthDp(text: String, sp: Float, bold: Boolean): Float

    /** Height of one text line in dp at [sp]. */
    fun lineDp(sp: Float): Float
}

/** Conservative Roboto metrics for JVM tests and as a floor for the real measure. */
internal object ApproxHudMeasure : HudMeasure {
    override fun widthDp(text: String, sp: Float, bold: Boolean): Float {
        var em = 0f
        text.forEach { c -> em += charEm(c) }
        return em * sp * (if (bold) BOLD_FACTOR else 1f) + SLACK_DP
    }

    override fun lineDp(sp: Float): Float = sp * LINE_FACTOR + LINE_PAD_DP

    @Suppress("CyclomaticComplexMethod")
    private fun charEm(c: Char): Float = when {
        c.isDigit() || c == '$' -> 0.57f
        c == ',' || c == '.' || c == ' ' || c == '\u00A0' || c == '!' || c == '\'' || c == ':' || c == '¡' -> 0.28f
        c == '%' -> 0.76f
        c == '–' || c == '-' || c == '+' || c == '·' -> 0.6f
        c.isSurrogate() -> 0.62f
        c == 'm' || c == 'M' || c == 'w' || c == 'W' || c == 'ш' || c == 'щ' || c == 'ж' || c == 'Ж' -> 0.86f
        c.isUpperCase() -> 0.68f
        else -> 0.57f
    }

    const val LINE_FACTOR = 1.35f
    const val LINE_PAD_DP = 3f
    private const val BOLD_FACTOR = 1.06f
    private const val SLACK_DP = 2f
}

/** Strings the layout must fit. Built from stats + resources in [hudTexts]. */
internal data class HudTexts(
    val percent: String,
    val grossFull: String,
    val grossShort: String,
    /** «Цель $13,000» · «Цель выполнена! 🎉» · «Цель не задана». */
    val goalFull: String,
    val goalShort: String,
    /** «Осталось $1,394» · «+$1,200 сверх цели» · null when no goal is set. */
    val secondFull: String?,
    val secondShort: String?,
    /** The one line a tiny cell shows: remaining, goal met, or no goal. */
    val singleFull: String,
    val singleShort: String,
    val week: String,
    val rpm: String,
    val dayLabels: List<String>,
    val dayAmounts: List<String>,
    val buttonLabels: List<String>,
)

internal enum class HudForm { STACK, STRIP, WIDE }

internal enum class HudDays { NONE, INLINE, ROW }

internal enum class HudButtonStyle { ICON, ROW, STACKED }

internal data class HudFeatures(
    val name: String,
    val form: HudForm,
    /** 0, 1 (single line) or 2 (goal + remaining/overage). */
    val goalLines: Int = 0,
    val week: Boolean = false,
    val rpm: Boolean = false,
    val days: HudDays = HudDays.NONE,
    val dayAmounts: Boolean = false,
    /** Buttons this candidate needs (0 = none). STACK may wrap three buttons into rows. */
    val buttons: Int = 0,
    val wrapButtons: Boolean = false,
    /** Accept only when scale >= ratio × the largest scale any candidate reaches. */
    val ratio: Float = 0f,
    /** …or when scale >= this absolute floor (a gauge of `120 × floor` dp is readable on its own). */
    val floor: Float = 0f,
)

internal object HudCandidates {
    val all: List<HudFeatures> = listOf(
        HudFeatures(
            "W1",
            HudForm.WIDE,
            2,
            week = true,
            rpm = true,
            days = HudDays.ROW,
            dayAmounts = true,
            buttons = 3,
            ratio = 0.9f,
            floor = 1.0f,
        ),
        HudFeatures("W2", HudForm.WIDE, 2, week = true, rpm = true, days = HudDays.INLINE, buttons = 3, ratio = 0.72f, floor = 0.95f),
        HudFeatures("W3", HudForm.WIDE, 2, week = true, rpm = true, buttons = 3, ratio = 0.72f, floor = 0.95f),
        HudFeatures("K1", HudForm.STACK, 2, week = true, days = HudDays.ROW, buttons = 3, wrapButtons = true, ratio = 0.8f, floor = 0.95f),
        HudFeatures("K2", HudForm.STACK, 2, days = HudDays.ROW, buttons = 3, wrapButtons = true, ratio = 0.8f, floor = 0.95f),
        HudFeatures("S1", HudForm.STRIP, 2, buttons = 3, ratio = 0.7f, floor = 0.9f),
        HudFeatures("K3", HudForm.STACK, 2, buttons = 3, wrapButtons = true, ratio = 0.8f, floor = 0.95f),
        HudFeatures("S2", HudForm.STRIP, 2, buttons = 2, ratio = 0.7f, floor = 0.9f),
        HudFeatures("S3", HudForm.STRIP, 0, buttons = 3, ratio = 0.6f, floor = 0.9f),
        HudFeatures("K4", HudForm.STACK, 2, buttons = 1, ratio = 0.8f, floor = 1.0f),
        HudFeatures("S4", HudForm.STRIP, 0, buttons = 2, ratio = 0.6f, floor = 0.9f),
        HudFeatures("K5", HudForm.STACK, 0, buttons = 2, ratio = 0.6f, floor = 0.9f),
        HudFeatures("S5", HudForm.STRIP, 1, buttons = 1, ratio = 0.6f, floor = 0.9f),
        HudFeatures("K6", HudForm.STACK, 1, buttons = 1, ratio = 0.6f, floor = 0.9f),
        HudFeatures("S6", HudForm.STRIP, 0, buttons = 1, ratio = 0.5f, floor = 0.8f),
        HudFeatures("K7", HudForm.STACK, 1, ratio = 0.5f, floor = 0.6f),
        HudFeatures("G", HudForm.STACK, 0),
    )

    /** Settings → widget size caps what a cell may show. */
    fun allowed(mode: WidgetSizeMode): List<HudFeatures> = when (mode) {
        WidgetSizeMode.AUTO, WidgetSizeMode.LARGE -> all
        WidgetSizeMode.MEDIUM -> all.filter { it.days == HudDays.NONE }
        WidgetSizeMode.SMALL -> all.filter { it.days == HudDays.NONE && !it.rpm && !it.week && it.goalLines <= 1 }
    }
}

/** One laid-out element, in dp from the widget's top-left. Used by tests and by the composable. */
internal data class HudBox(
    val name: String,
    val x: Float,
    val y: Float,
    val w: Float,
    val h: Float,
    val text: String? = null,
    val sp: Float = 0f,
    val bold: Boolean = false,
)

internal data class HudSpec(
    val features: HudFeatures,
    val widthDp: Float,
    val heightDp: Float,
    val scale: Float,
    val padH: Float,
    val padV: Float,
    val gap: Float,
    val corner: Float,
    val gaugeW: Float,
    val gaugeH: Float,
    val stroke: Float,
    val percentSp: Float,
    val grossSp: Float,
    val shortGross: Boolean,
    val goalLines: Int,
    val goalSp: Float,
    val shortGoal: Boolean,
    val weekSp: Float,
    val rpmSp: Float,
    val rpmPadH: Float,
    val rpmPadV: Float,
    val dotDp: Float,
    val todayDotDp: Float,
    val dotAreaDp: Float,
    val dayLabelSp: Float,
    val dayAmountSp: Float,
    val dayCellW: Float,
    val buttonCount: Int,
    val buttonCols: Int,
    val buttonRows: Int,
    val buttonH: Float,
    val buttonGap: Float,
    val buttonIcon: Float,
    val buttonLabelSp: Float,
    val buttonStyle: HudButtonStyle,
    /** WIDE: left (gauge) column width. STRIP: width of the goal-line column. */
    val leftW: Float,
    /** WIDE: right column width. STRIP: width of the button block. */
    val rightW: Float,
    /** WIDE: height of the gauge / info row. */
    val topH: Float,
    /** Height used by content with minimum gaps; the rest is shared out as weighted spacing. */
    val contentH: Float,
    val boxes: List<HudBox>,
) {
    val form: HudForm get() = features.form
    val days: HudDays get() = features.days
    val showWeek: Boolean get() = features.week
    val showRpm: Boolean get() = features.rpm
    val showDayAmounts: Boolean get() = features.dayAmounts
    val leftoverH: Float get() = heightDp - contentH
}

internal const val HUD_MIN_TAP_DP = 48f
private const val S_MIN = 0.6f
private const val TAP_EPS = 0.01f
private const val S_MAX = 1.6f
private const val SEARCH_STEPS = 18

/**
 * Picks the richest candidate that fits [widthDp] × [heightDp] and sizes it to the largest scale
 * that still fits. Never returns a spec whose boxes overflow the cell.
 */
internal fun hudLayoutFor(
    widthDp: Float,
    heightDp: Float,
    texts: HudTexts,
    measure: HudMeasure = ApproxHudMeasure,
    sizeMode: WidgetSizeMode = WidgetSizeMode.AUTO,
): HudSpec {
    val sized = HudCandidates.allowed(sizeMode).mapNotNull { f ->
        maxScale(f, widthDp, heightDp, texts, measure)?.let { s -> f to s }
    }
    val best = sized.maxOfOrNull { it.second } ?: S_MIN
    val pick = sized.firstOrNull { (f, s) -> s >= min(f.ratio * best, f.floor) } ?: sized.lastOrNull()
    if (pick != null) {
        return stretch(buildHud(pick.first, pick.second, widthDp, heightDp, texts, measure)!!, texts, measure)
    }
    // Below the provider minimum: draw the gauge at whatever fits, clamped inside the cell.
    val g = HudCandidates.all.last()
    return buildHud(g, S_MIN, widthDp, heightDp, texts, measure, force = true)!!
}

@Suppress("ReturnCount")
private fun maxScale(f: HudFeatures, w: Float, h: Float, t: HudTexts, m: HudMeasure): Float? {
    if (f.form == HudForm.WIDE && w < 250f) return null
    if (buildHud(f, S_MIN, w, h, t, m) == null) return null
    var lo = S_MIN
    var hi = S_MAX
    if (buildHud(f, hi, w, h, t, m) != null) return hi
    repeat(SEARCH_STEPS) {
        val mid = (lo + hi) / 2f
        if (buildHud(f, mid, w, h, t, m) != null) lo = mid else hi = mid
    }
    return lo
}

/** Extra height after the scale search: taller buttons first (up to 64dp), the rest is spacing. */
@Suppress("ReturnCount")
private fun stretch(spec: HudSpec, t: HudTexts, m: HudMeasure): HudSpec {
    if (spec.buttonCount == 0 || spec.form == HudForm.STRIP) return spec
    val spare = spec.leftoverH
    if (spare < 8f) return spec
    val grow = min(64f - spec.buttonH, spare * 0.35f / spec.buttonRows).coerceAtLeast(0f)
    if (grow < 2f) return spec
    return buildHud(
        spec.features,
        spec.scale,
        spec.widthDp,
        spec.heightDp,
        t,
        m,
        buttonOverride = spec.buttonH + grow,
    ) ?: spec
}

@Suppress("LongMethod", "CyclomaticComplexMethod", "ReturnCount", "LongParameterList")
internal fun buildHud(
    f: HudFeatures,
    s: Float,
    w: Float,
    h: Float,
    t: HudTexts,
    m: HudMeasure,
    force: Boolean = false,
    buttonOverride: Float? = null,
): HudSpec? {
    val padH = (10f * s).coerceIn(6f, 16f)
    val padV = (8f * s).coerceIn(5f, 14f)
    val gap = (6f * s).coerceIn(3f, 10f)
    val innerW = w - padH * 2f
    val innerH = h - padV * 2f
    val corner = if (min(w, h) < 140f) 20f else 26f

    // Gauge: semicircle, figures scale with its width.
    var gaugeW = 120f * s
    if (force) gaugeW = min(gaugeW, innerW).coerceAtLeast(40f)
    val stroke = gaugeW * 0.085f
    val gaugeH = gaugeW / 2f + stroke / 2f + 2f
    val percentSp = gaugeW * 0.095f
    val chord = (gaugeW - stroke * 2f) * 0.76f
    var grossSp = gaugeW * 0.175f
    var shortGross = false
    val fullW = m.widthDp(t.grossFull, grossSp, true)
    if (fullW > chord) {
        val fitted = grossSp * chord / fullW
        if (fitted >= gaugeW * 0.15f) {
            grossSp = fitted * 0.98f
        } else {
            shortGross = true
            val shortW = m.widthDp(t.grossShort, grossSp, true)
            if (shortW > chord) grossSp = grossSp * chord / shortW * 0.98f
        }
    }
    val grossText = if (shortGross) t.grossShort else t.grossFull
    if (!force && m.widthDp(grossText, grossSp, true) > chord) return null
    if (!force && m.lineDp(percentSp) + m.lineDp(grossSp) > gaugeH - stroke - 1f) return null

    // Goal lines.
    val lines = when (f.goalLines) {
        0 -> emptyList()
        1 -> listOf(t.singleFull to t.singleShort)
        else -> listOfNotNull(t.goalFull to t.goalShort, t.secondFull?.let { it to (t.secondShort ?: it) })
    }
    var goalSp = (11f * s).coerceIn(9f, 15f)
    var shortGoal = false
    fun linesWidth(short: Boolean, sp: Float) = lines.maxOfOrNull { (full, sh) -> m.widthDp(if (short) sh else full, sp, false) } ?: 0f
    fun fitLines(colW: Float): Boolean {
        if (lines.isEmpty()) return true
        if (linesWidth(false, goalSp) <= colW) return true
        if (linesWidth(true, goalSp) <= colW) {
            shortGoal = true
            return true
        }
        shortGoal = true
        val shrunk = goalSp * colW / linesWidth(true, goalSp) * 0.98f
        if (shrunk < 8.5f) return false
        goalSp = shrunk
        return true
    }

    // Week + RPM.
    var weekSp = (11f * s).coerceIn(9f, 14f)
    val rpmSp = (12f * s).coerceIn(9.5f, 16f)
    val rpmPadH = rpmSp * 0.85f
    val rpmPadV = rpmSp * 0.3f
    val rpmW = m.widthDp(t.rpm, rpmSp, true) + rpmPadH * 2f
    val rpmH = m.lineDp(rpmSp) + rpmPadV * 2f

    // Day markers.
    val dot = (8f * s).coerceIn(6f, 12f)
    val todayDot = dot * 1.6f
    val dotArea = todayDot + 4f
    val labelSp = (10f * s).coerceIn(8.5f, 13f)
    val amountSp = (9.5f * s).coerceIn(8f, 12f)
    val labelW = t.dayLabels.maxOfOrNull { m.widthDp(it, labelSp, true) } ?: 0f
    val amountW = if (f.dayAmounts) t.dayAmounts.maxOfOrNull { m.widthDp(it, amountSp, false) } ?: 0f else 0f
    val needCell = max(max(labelW, amountW), todayDot) + 2f
    val daysH = (if (f.dayAmounts) m.lineDp(amountSp) else 0f) + dotArea + m.lineDp(labelSp)

    // Buttons.
    val buttonH = buttonOverride ?: (52f * s).coerceIn(HUD_MIN_TAP_DP, 68f)
    val icon = (buttonH * 0.36f).coerceIn(20f, 26f)
    val btnLabelSp = (11.5f * s).coerceIn(10.5f, 13.5f)
    val btnGap = (8f * s).coerceIn(6f, 10f)
    val maxBtnLabel = t.buttonLabels.maxOfOrNull { m.widthDp(it, btnLabelSp, false) } ?: 0f
    data class Buttons(
        val count: Int,
        val cols: Int,
        val rows: Int,
        val btnW: Float,
        val style: HudButtonStyle,
        val blockW: Float,
        val blockH: Float,
    )
    fun buttonsFor(rowW: Float, fill: Boolean): Buttons? {
        if (f.buttons == 0) return Buttons(0, 0, 0, 0f, HudButtonStyle.ICON, 0f, 0f)
        val fit = floor((rowW + btnGap) / (HUD_MIN_TAP_DP + btnGap)).toInt().coerceAtMost(3)
        if (fit < 1) return null
        val cols: Int
        val rows: Int
        val count: Int
        if (f.wrapButtons && f.buttons == 3) {
            cols = min(fit, 3)
            rows = ceil(3f / cols).toInt()
            count = 3
        } else {
            if (fit < f.buttons) return null
            cols = f.buttons
            rows = 1
            count = f.buttons
        }
        val rawW = if (fill) (rowW - (cols - 1) * btnGap) / cols else min(HUD_MIN_TAP_DP * 1.9f, (rowW - (cols - 1) * btnGap) / cols)
        if (rawW < HUD_MIN_TAP_DP - TAP_EPS) return null
        val btnW = max(rawW, HUD_MIN_TAP_DP)
        val stackedNeed = icon + m.lineDp(btnLabelSp) + 10f
        val style = when {
            buttonH >= stackedNeed && btnW >= maxBtnLabel + 12f -> HudButtonStyle.STACKED
            btnW >= icon + 6f + maxBtnLabel + 20f -> HudButtonStyle.ROW
            else -> HudButtonStyle.ICON
        }
        val blockW = cols * btnW + (cols - 1) * btnGap
        return Buttons(count, cols, rows, btnW, style, blockW, rows * buttonH + (rows - 1) * btnGap)
    }

    val boxes = mutableListOf<HudBox>()
    fun gaugeBoxes(x: Float, y: Float) {
        boxes += HudBox("gauge", x, y, gaugeW, gaugeH)
        boxes += HudBox("gauge-text", x + (gaugeW - chord) / 2f, y + stroke, chord, gaugeH - stroke, grossText, grossSp, true)
    }
    fun lineBoxes(x: Float, y: Float, colW: Float) {
        lines.forEachIndexed { i, (full, sh) ->
            boxes += HudBox("goal-line-$i", x, y + i * m.lineDp(goalSp), colW, m.lineDp(goalSp), if (shortGoal) sh else full, goalSp)
        }
    }
    fun dayBoxes(x: Float, y: Float, cellW: Float) {
        for (i in 0 until 7) {
            boxes += HudBox("day-$i", x + i * cellW, y, cellW, daysH, t.dayLabels.getOrElse(i) { "" }, labelSp, true)
            if (f.dayAmounts) {
                boxes +=
                    HudBox("day-amount-$i", x + i * cellW, y, cellW, m.lineDp(amountSp), t.dayAmounts.getOrElse(i) { "" }, amountSp)
            }
        }
    }
    fun buttonBoxes(x: Float, y: Float, b: Buttons) {
        for (i in 0 until b.count) {
            val col = i % b.cols
            val row = i / b.cols
            val inRow = min(b.cols, b.count - row * b.cols)
            val rowShift = (b.blockW - (inRow * b.btnW + (inRow - 1) * btnGap)) / 2f
            val bx = x + rowShift + col * (b.btnW + btnGap)
            val by = y + row * (buttonH + btnGap)
            val labelBoxW = when (b.style) {
                HudButtonStyle.ROW -> b.btnW - icon - 6f - 16f
                HudButtonStyle.STACKED -> b.btnW - 8f
                HudButtonStyle.ICON -> b.btnW
            }
            boxes += HudBox("button-$i", bx, by, b.btnW, buttonH)
            if (b.style != HudButtonStyle.ICON) {
                boxes += HudBox("button-label-$i", bx, by, labelBoxW, buttonH, t.buttonLabels.getOrElse(i) { "" }, btnLabelSp)
            }
        }
    }

    var leftW = 0f
    var rightW = 0f
    var topH = 0f
    var contentH: Float
    var btn: Buttons
    var cellW = 0f

    when (f.form) {
        HudForm.STACK -> {
            if (!force && gaugeW > innerW) return null
            if (!fitLines(innerW)) return null
            val linesHeight = if (lines.isEmpty()) 0f else lines.size * m.lineDp(goalSp)
            if (f.week && m.widthDp(t.week, weekSp, false) > innerW) {
                weekSp = weekSp * innerW / m.widthDp(t.week, weekSp, false) * 0.98f
                if (weekSp < 8.5f) return null
            }
            if (f.days != HudDays.NONE) {
                cellW = innerW / 7f
                if (cellW < needCell) return null
            }
            btn = buttonsFor(innerW, fill = true) ?: return null
            val parts = buildList {
                if (f.week) add(m.lineDp(weekSp))
                add(gaugeH)
                if (lines.isNotEmpty()) add(linesHeight)
                if (f.days != HudDays.NONE) add(daysH)
                if (btn.count > 0) add(btn.blockH)
            }
            contentH = padV * 2f + parts.sum() + gap * (parts.size - 1)
            if (!force && contentH > h + 0.01f) return null
            var y = padV
            if (f.week) {
                boxes += HudBox("week", padH, y, innerW, m.lineDp(weekSp), t.week, weekSp)
                y += m.lineDp(weekSp) + gap
            }
            gaugeBoxes(padH + (innerW - gaugeW) / 2f, y)
            y += gaugeH + gap
            if (lines.isNotEmpty()) {
                lineBoxes(padH, y, innerW)
                y += linesHeight + gap
            }
            if (f.days != HudDays.NONE) {
                dayBoxes(padH, y, cellW)
                y += daysH + gap
            }
            if (btn.count > 0) buttonBoxes(padH + (innerW - btn.blockW) / 2f, y, btn)
        }

        HudForm.STRIP -> {
            if (gaugeH > innerH) return null
            if (!fitLines(max(innerW * 0.42f, 60f))) return null
            leftW = if (lines.isEmpty()) 0f else linesWidth(shortGoal, goalSp)
            val linesHeight = if (lines.isEmpty()) 0f else lines.size * m.lineDp(goalSp)
            if (linesHeight > innerH) return null
            val rowW = innerW - gaugeW - gap - (if (leftW > 0f) leftW + gap else 0f)
            if (buttonH > innerH) return null
            btn = buttonsFor(rowW, fill = false) ?: return null
            rightW = btn.blockW
            contentH = padV * 2f + max(gaugeH, max(linesHeight, btn.blockH))
            val usedW = gaugeW + (if (leftW > 0f) gap + leftW else 0f) + (if (btn.count > 0) gap + btn.blockW else 0f)
            if (usedW > innerW + 0.01f) return null
            var x = padH
            gaugeBoxes(x, padV + (innerH - gaugeH) / 2f)
            x += gaugeW + gap
            if (leftW > 0f) {
                lineBoxes(x, padV + (innerH - linesHeight) / 2f, leftW)
                x += leftW + gap
            }
            if (btn.count > 0) buttonBoxes(padH + innerW - btn.blockW, padV + (innerH - buttonH) / 2f, btn)
        }

        HudForm.WIDE -> {
            val colGap = gap * 2f
            // The goal column may grow past the gauge (e.g. «Цель выполнена! 🎉»), up to half the row.
            val maxLeft = max(gaugeW, innerW * 0.5f)
            if (!fitLines(maxLeft)) return null
            leftW = max(gaugeW, linesWidth(shortGoal, goalSp))
            val linesHeight = if (lines.isEmpty()) 0f else lines.size * m.lineDp(goalSp)
            rightW = innerW - leftW - colGap
            if (rightW < 60f) return null
            if (m.widthDp(t.week, weekSp, false) > rightW) {
                weekSp = weekSp * rightW / m.widthDp(t.week, weekSp, false) * 0.98f
                if (weekSp < 8.5f) return null
            }
            if (f.rpm && rpmW > rightW) return null
            if (f.days == HudDays.INLINE) {
                cellW = rightW / 7f
                if (cellW < needCell) return null
            }
            if (f.days == HudDays.ROW) {
                cellW = innerW / 7f
                if (cellW < needCell) return null
            }
            val leftH = gaugeH + (if (lines.isEmpty()) 0f else gap + linesHeight)
            val rightParts = buildList {
                add(m.lineDp(weekSp))
                if (f.rpm) add(rpmH)
                if (f.days == HudDays.INLINE) add(daysH)
            }
            val rightH = rightParts.sum() + gap * (rightParts.size - 1)
            topH = max(leftH, rightH)
            btn = buttonsFor(innerW, fill = true) ?: return null
            val sections = buildList {
                add(topH)
                if (f.days == HudDays.ROW) add(daysH)
                add(btn.blockH)
            }
            contentH = padV * 2f + sections.sum() + gap * (sections.size - 1)
            if (contentH > h + 0.01f) return null
            gaugeBoxes(padH + (leftW - gaugeW) / 2f, padV)
            lineBoxes(padH, padV + gaugeH + gap, leftW)
            val rx = padH + leftW + colGap
            var ry = padV
            boxes += HudBox("week", rx, ry, rightW, m.lineDp(weekSp), t.week, weekSp)
            ry += m.lineDp(weekSp) + gap
            if (f.rpm) {
                boxes += HudBox("rpm", rx, ry, rpmW, rpmH, t.rpm, rpmSp, true)
                ry += rpmH + gap
            }
            if (f.days == HudDays.INLINE) dayBoxes(rx, ry, cellW)
            var y = padV + topH + gap
            if (f.days == HudDays.ROW) {
                dayBoxes(padH, y, cellW)
                y += daysH + gap
            }
            buttonBoxes(padH, y, btn)
        }
    }

    return HudSpec(
        features = f, widthDp = w, heightDp = h, scale = s,
        padH = padH, padV = padV, gap = gap, corner = corner,
        gaugeW = gaugeW, gaugeH = gaugeH, stroke = stroke,
        percentSp = percentSp, grossSp = grossSp, shortGross = shortGross,
        goalLines = lines.size, goalSp = goalSp, shortGoal = shortGoal,
        weekSp = weekSp, rpmSp = rpmSp, rpmPadH = rpmPadH, rpmPadV = rpmPadV,
        dotDp = dot, todayDotDp = todayDot, dotAreaDp = dotArea, dayLabelSp = labelSp, dayAmountSp = amountSp,
        dayCellW = cellW,
        buttonCount = btn.count, buttonCols = btn.cols, buttonRows = btn.rows, buttonH = buttonH, buttonGap = btnGap,
        buttonIcon = icon, buttonLabelSp = btnLabelSp, buttonStyle = btn.style,
        leftW = leftW, rightW = rightW, topH = topH, contentH = contentH,
        boxes = boxes,
    )
}
