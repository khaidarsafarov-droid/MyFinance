@file:Suppress("MagicNumber", "MaxLineLength", "LongParameterList")

package com.truckerload.widget.glance

import com.truckerload.widget.WidgetSizeMode
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Dashboard HUD widget layout. Pure: no Android types, so the size decision can be unit-tested
 * across any width × height.
 *
 * The launcher hands us the exact cell size ([androidx.glance.appwidget.SizeMode.Exact] on API 31+).
 * Every candidate in [HudCandidates] (richest first) is sized by one scale `s`; for each we search the
 * largest `s` whose boxes fit BOTH the width and the height. A richer candidate wins while its gauge
 * stays within [HudFeatures.ratio] of the largest gauge any candidate reaches, or above its absolute
 * [HudFeatures.floor], so a small cell keeps a readable gauge instead of cramming every block in.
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
        c == '–' || c == '-' || c == '+' || c == '·' || c == '—' -> 0.6f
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

/**
 * Horseshoe gauge (~230°) shared by the layout and the bitmap so text never lands on the arc.
 * All values are dp for a gauge [w] wide; the arc runs clockwise from [START_DEG] (lower left).
 */
internal object HudGaugeGeometry {
    const val START_DEG = 155f
    const val SWEEP_DEG = 230f
    private const val STROKE = 0.075f
    private const val GLOW = 1.6f
    private const val TICK_IN = 0.02f
    private val endSin = sin(Math.toRadians(180.0 - START_DEG)).toFloat()

    fun stroke(w: Float) = w * STROKE
    fun pad(w: Float) = stroke(w) * GLOW / 2f
    fun radius(w: Float) = w / 2f - pad(w)
    fun centerY(w: Float) = w / 2f
    fun height(w: Float) = centerY(w) + radius(w) * endSin + pad(w) + 1f
    fun innerR(w: Float) = radius(w) - stroke(w) / 2f - w * TICK_IN

    /** Free width inside the ring at [dy] dp from the centre. */
    fun chordAt(w: Float, dy: Float): Float {
        val r = innerR(w)
        return 2f * sqrt(max(0f, r * r - dy * dy))
    }

    /** The gross figure sits this far below the centre. */
    fun grossDy(w: Float) = w * 0.03f
}

/** Strings the layout must fit. Built from stats + resources in [hudModel]. */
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
    /** The one line a small cell shows: remaining, goal met, or no goal. */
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
    /** Accept when scale >= ratio × the largest scale any candidate reaches… */
    val ratio: Float = 0f,
    /** …or when scale >= this absolute floor (a gauge of `120 × floor` dp is readable on its own). */
    val floor: Float = 0f,
)

internal object HudCandidates {
    private fun wide(name: String, lines: Int, week: Boolean, days: HudDays, amounts: Boolean, ratio: Float, floor: Float) = HudFeatures(
        name, HudForm.WIDE, lines, week = week, rpm = true, days = days, dayAmounts = amounts, buttons = 3,
        ratio = ratio, floor = floor,
    )

    private fun stack(name: String, lines: Int, week: Boolean, rpm: Boolean, buttons: Int, ratio: Float, floor: Float) = HudFeatures(
        name, HudForm.STACK, lines, week = week, rpm = rpm, buttons = buttons, wrapButtons = buttons == 3,
        ratio = ratio, floor = floor,
    )

    private fun strip(name: String, lines: Int, rpm: Boolean, buttons: Int, ratio: Float, floor: Float) =
        HudFeatures(name, HudForm.STRIP, lines, rpm = rpm, buttons = buttons, ratio = ratio, floor = floor)

    val all: List<HudFeatures> = listOf(
        wide("W1", 2, week = true, days = HudDays.ROW, amounts = true, ratio = 0.85f, floor = 1.0f),
        wide("W2", 2, week = true, days = HudDays.INLINE, amounts = true, ratio = 0.72f, floor = 0.9f),
        wide("W3", 2, week = true, days = HudDays.INLINE, amounts = false, ratio = 0.72f, floor = 0.9f),
        wide("W4", 2, week = true, days = HudDays.NONE, amounts = false, ratio = 0.7f, floor = 0.8f),
        wide("W5", 1, week = false, days = HudDays.NONE, amounts = false, ratio = 0.6f, floor = 0.75f),
        stack("K1", 2, week = true, rpm = true, buttons = 3, ratio = 0.8f, floor = 0.9f),
        stack("K2", 2, week = false, rpm = true, buttons = 3, ratio = 0.8f, floor = 0.9f),
        stack("K3", 1, week = false, rpm = true, buttons = 3, ratio = 0.75f, floor = 0.85f),
        strip("S1", 2, rpm = true, buttons = 3, ratio = 0.7f, floor = 0.85f),
        strip("S2", 1, rpm = true, buttons = 3, ratio = 0.7f, floor = 0.85f),
        strip("S3", 1, rpm = true, buttons = 2, ratio = 0.65f, floor = 0.8f),
        stack("K4", 2, week = false, rpm = false, buttons = 3, ratio = 0.75f, floor = 0.85f),
        strip("S4", 0, rpm = true, buttons = 2, ratio = 0.6f, floor = 0.8f),
        strip("S4n", 0, rpm = false, buttons = 2, ratio = 0.6f, floor = 0.85f),
        stack("K5", 0, week = false, rpm = false, buttons = 2, ratio = 0.6f, floor = 0.9f),
        strip("S5", 0, rpm = true, buttons = 1, ratio = 0.6f, floor = 0.8f),
        strip("S6", 0, rpm = false, buttons = 1, ratio = 0.5f, floor = 0.8f),
        stack("K6", 0, week = false, rpm = true, buttons = 0, ratio = 0.5f, floor = 0.6f),
        stack("K7", 1, week = false, rpm = false, buttons = 0, ratio = 0.5f, floor = 0.6f),
        HudFeatures("G", HudForm.STACK),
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
    /** Top of the percent line inside the gauge box. */
    val gaugeTextTop: Float,
    val goalLines: Int,
    val goalSp: Float,
    val shortGoal: Boolean,
    /** Goal and remaining side by side on one row. */
    val linesInline: Boolean,
    val weekSp: Float,
    /** Week dates and RPM pill share one row (dates left, pill right). */
    val headerInline: Boolean,
    val rpmSp: Float,
    val rpmPadH: Float,
    val rpmPadV: Float,
    val dotDp: Float,
    val todayDotDp: Float,
    val dotAreaDp: Float,
    val dayLabelSp: Float,
    val dayAmountSp: Float,
    /** Day amounts without the `$` (`10.2k`) so seven of them never collide. */
    val dayAmountsBare: Boolean,
    val dayCellW: Float,
    val buttonCount: Int,
    val buttonCols: Int,
    val buttonRows: Int,
    val buttonW: Float,
    val buttonH: Float,
    val buttonGap: Float,
    val buttonIcon: Float,
    val buttonLabelSp: Float,
    val buttonStyle: HudButtonStyle,
    /** WIDE/STRIP: width of the info column (week, RPM, goal lines). */
    val infoW: Float,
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

/** The 7-day timeline needs this much width; below it the cell shows RPM / goal instead. */
internal const val HUD_DAYS_MIN_W = 270f

/** WIDE (gauge left, info right) starts here. */
internal const val HUD_WIDE_MIN_W = 235f

private const val S_MIN = 0.6f
private const val S_MAX = 1.8f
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
    if (f.form == HudForm.WIDE && w < HUD_WIDE_MIN_W) return null
    if (f.days != HudDays.NONE && w < HUD_DAYS_MIN_W) return null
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
