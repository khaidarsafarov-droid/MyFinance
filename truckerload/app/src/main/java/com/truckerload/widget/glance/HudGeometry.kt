@file:Suppress("MagicNumber", "MaxLineLength", "LongParameterList", "LoopWithTooManyJumpStatements")

package com.truckerload.widget.glance

import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min

/**
 * Extra horizontal slack after `padH * 2`. dp→px rounding on padding, gaps, and
 * button widths can add a few pixels per edge; 5dp keeps RemoteViews inside the slot.
 */
internal const val HUD_WIDTH_SAFETY_DP = 5f

/** Smallest text the HUD will draw (readable at arm's length in a cab). */
private const val MIN_TEXT_SP = 10f
private const val MIN_SMALL_SP = 9f
private const val MIN_AMOUNT_SP = 8.5f

private class Item(val name: String, val w: Float, val h: Float, val text: String?, val sp: Float, val bold: Boolean)

private class Info(
    val rows: List<List<Item>>,
    val h: Float,
    val w: Float,
    val headerInline: Boolean,
    val linesInline: Boolean,
    val goalSp: Float,
    val shortGoal: Boolean,
    val weekSp: Float,
    val rpmSp: Float,
)

private class Buttons(
    val count: Int,
    val cols: Int,
    val rows: Int,
    val btnW: Float,
    val style: HudButtonStyle,
    val blockW: Float,
    val blockH: Float,
)

/**
 * Lays out [f] at scale [s] in a [w] × [h] cell. Returns null when anything does not fit, so the
 * scale search in [hudLayoutFor] can back off. [force] draws the gauge alone below the provider minimum.
 */
@Suppress("LongMethod", "CyclomaticComplexMethod", "ReturnCount", "LongParameterList", "NestedBlockDepth", "ComplexCondition")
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
    val innerW = (w - padH * 2f - HUD_WIDTH_SAFETY_DP).coerceAtLeast(0f)
    val innerH = h - padV * 2f
    val corner = if (min(w, h) < 140f) 20f else 26f
    val g = HudGaugeGeometry

    // Gauge: horseshoe; percent + gross sit inside the ring, below the centre.
    var gaugeW = 120f * s
    if (force) gaugeW = min(gaugeW, min(innerW, innerH / 0.78f)).coerceAtLeast(40f)
    val gaugeH = g.height(gaugeW)
    val stroke = g.stroke(gaugeW)
    val percentSp = if (force) gaugeW * 0.105f else max(gaugeW * 0.105f, MIN_TEXT_SP)
    fun grossChord(sp: Float) = g.chordAt(gaugeW, g.grossDy(gaugeW) + sp * 0.42f) * 0.96f
    fun fitGross(text: String, start: Float): Float {
        // A smaller figure sits closer to the centre where the ring is wider, so iterate to the fixed point.
        var sp = start
        repeat(4) {
            val wd = m.widthDp(text, sp, true)
            val ch = grossChord(sp)
            if (wd <= ch) return sp
            sp = (sp * (ch - 2f) / (wd - 2f)).coerceAtMost(start) * 0.995f
        }
        return sp
    }
    var shortGross = false
    var grossSp = fitGross(t.grossFull, gaugeW * 0.205f)
    if (grossSp < gaugeW * 0.15f) {
        shortGross = true
        grossSp = fitGross(t.grossShort, gaugeW * 0.205f)
    }
    val grossText = if (shortGross) t.grossShort else t.grossFull
    val grossLine = m.lineDp(grossSp)
    val percentLine = m.lineDp(percentSp)
    val cy = g.centerY(gaugeW)
    val grossTop = cy + g.grossDy(gaugeW) - grossLine / 2f
    val percentTop = grossTop - percentLine * 0.9f
    if (!force) {
        if (m.widthDp(grossText, grossSp, true) > grossChord(grossSp) + 0.01f) return null
        val pDy = abs(percentTop + percentLine / 2f - cy) + percentSp * 0.42f
        if (m.widthDp(t.percent, percentSp, true) > g.chordAt(gaugeW, pDy) * 0.96f) return null
        if (percentTop < cy - g.innerR(gaugeW)) return null
        if (grossTop + grossLine > gaugeH + 0.01f) return null
    }

    // Goal lines: «Цель $X» (muted) + «Осталось $Y» (bold) — or one line in small cells.
    val lines: List<Pair<String, String>> = when (f.goalLines) {
        0 -> emptyList()
        1 -> listOf(t.singleFull to t.singleShort)
        else -> listOfNotNull(t.goalFull to t.goalShort, t.secondFull?.let { it to (t.secondShort ?: it) })
    }
    fun lineBold(i: Int) = lines.size == 1 || i == 1
    val baseGoalSp = if (f.form == HudForm.STACK) (11.5f * s).coerceIn(MIN_TEXT_SP, 15f) else (12.5f * s).coerceIn(MIN_TEXT_SP, 16f)
    fun linesWidth(short: Boolean, sp: Float, inline: Boolean): Float {
        val ws = lines.mapIndexed { i, (full, sh) -> m.widthDp(if (short) sh else full, sp, lineBold(i)) }
        return if (inline) ws.sum() + gap * 2f * (ws.size - 1) else ws.maxOrNull() ?: 0f
    }
    fun fitLines(colW: Float, inline: Boolean): Pair<Float, Boolean>? {
        if (lines.isEmpty()) return baseGoalSp to false
        if (linesWidth(false, baseGoalSp, inline) <= colW) return baseGoalSp to false
        if (linesWidth(true, baseGoalSp, inline) <= colW) return baseGoalSp to true
        val shrunk = baseGoalSp * colW / linesWidth(true, baseGoalSp, inline) * 0.97f
        return if (shrunk >= MIN_TEXT_SP && linesWidth(true, shrunk, inline) <= colW) shrunk to true else null
    }

    // Week dates + RPM pill.
    val baseWeekSp = (11f * s).coerceIn(MIN_TEXT_SP, 14f)
    val baseRpmSp = (12.5f * s).coerceIn(MIN_TEXT_SP, 17f)
    fun rpmPadH(sp: Float) = sp * 0.85f
    fun rpmPadV(sp: Float) = sp * 0.32f
    fun rpmW(sp: Float) = m.widthDp(t.rpm, sp, true) + rpmPadH(sp) * 2f
    fun rpmH(sp: Float) = m.lineDp(sp) + rpmPadV(sp) * 2f

    /** Info column: [week][RPM] header, then the goal lines; each part stacked or side by side. */
    fun info(colW: Float, week: Boolean, rpm: Boolean, headerInline: Boolean, linesInline: Boolean): Info? {
        if (colW <= 0f) return null
        if (linesInline && lines.size < 2) return null
        if (headerInline && !(week && rpm)) return null
        val rows = mutableListOf<List<Item>>()
        var weekSp = baseWeekSp
        var rpmSp = baseRpmSp
        val weekNeed = m.widthDp(t.week, weekSp, false)
        if (headerInline) {
            if (weekNeed + gap * 2f + rpmW(rpmSp) > colW) return null
            rows += listOf(
                Item("week", weekNeed, m.lineDp(weekSp), t.week, weekSp, false),
                Item("rpm", rpmW(rpmSp), rpmH(rpmSp), t.rpm, rpmSp, true),
            )
        } else {
            if (week) {
                if (weekNeed > colW) {
                    weekSp *= colW / weekNeed * 0.97f
                    if (weekSp < MIN_TEXT_SP) return null
                }
                rows += listOf(Item("week", min(colW, m.widthDp(t.week, weekSp, false)), m.lineDp(weekSp), t.week, weekSp, false))
            }
            if (rpm) {
                if (rpmW(rpmSp) > colW) {
                    rpmSp *= colW / rpmW(rpmSp) * 0.97f
                    if (rpmSp < MIN_TEXT_SP || rpmW(rpmSp) > colW) return null
                }
                rows += listOf(Item("rpm", rpmW(rpmSp), rpmH(rpmSp), t.rpm, rpmSp, true))
            }
        }
        val (goalSp, shortGoal) = fitLines(colW, linesInline) ?: return null
        val lineItems = lines.mapIndexed { i, (full, sh) ->
            val text = if (shortGoal) sh else full
            Item("goal-line-$i", m.widthDp(text, goalSp, lineBold(i)), m.lineDp(goalSp), text, goalSp, lineBold(i))
        }
        if (linesInline) rows += lineItems else lineItems.forEach { rows += listOf(it) }
        val rowH = rows.map { r -> r.maxOf { it.h } }
        val rowW = rows.map { r -> r.sumOf { it.w.toDouble() }.toFloat() + gap * 2f * (r.size - 1) }
        val hh = rowH.sum() + gap * (rows.size - 1).coerceAtLeast(0)
        return Info(rows, hh, rowW.maxOrNull() ?: 0f, headerInline, linesInline, goalSp, shortGoal, weekSp, rpmSp)
    }

    // Day markers.
    val labelSp = (10f * s).coerceIn(MIN_SMALL_SP, 13f)
    var amountSp = (9.5f * s).coerceIn(MIN_AMOUNT_SP, 12f)
    var bare = false
    val dot = (8f * s).coerceIn(6f, 12f)
    val todayDot = dot * 1.6f
    val dotArea = todayDot + 4f
    fun amountText(i: Int, isBare: Boolean): String {
        val a = t.dayAmounts.getOrElse(i) { "" }
        return if (isBare) a.removePrefix("$") else a
    }
    fun maxAmountW(isBare: Boolean, sp: Float) = (0 until 7).maxOf { m.widthDp(amountText(it, isBare), sp, false) }
    fun daysFit(cellW: Float): Boolean {
        if (t.dayLabels.maxOfOrNull { m.widthDp(it, labelSp, true) } ?: 0f > cellW - 1f) return false
        if (cellW < todayDot + 2f) return false
        if (!f.dayAmounts) return true
        val room = cellW - 3f
        if (maxAmountW(false, amountSp) <= room) return true
        bare = true
        if (maxAmountW(true, amountSp) <= room) return true
        val shrunk = amountSp * room / maxAmountW(true, amountSp) * 0.97f
        if (shrunk < MIN_AMOUNT_SP || maxAmountW(true, shrunk) > room) return false
        amountSp = shrunk
        return true
    }
    fun daysH() = (if (f.dayAmounts) m.lineDp(amountSp) else 0f) + dotArea + m.lineDp(labelSp)

    // Buttons.
    val buttonH = buttonOverride ?: (52f * s).coerceIn(HUD_MIN_TAP_DP, 68f)
    val icon = (buttonH * 0.4f).coerceIn(20f, 28f)
    val btnLabelSp = (11.5f * s).coerceIn(10.5f, 13.5f)
    val btnGap = (8f * s).coerceIn(6f, 10f)
    val maxBtnLabel = t.buttonLabels.maxOfOrNull { m.widthDp(it, btnLabelSp, false) } ?: 0f
    fun styleFor(btnW: Float): HudButtonStyle {
        val stackedOk = buttonH >= icon + m.lineDp(btnLabelSp) + 12f && btnW >= maxBtnLabel + 24f
        val rowOk = btnW >= icon + 6f + maxBtnLabel + 24f
        return when {
            stackedOk && buttonH >= 60f -> HudButtonStyle.STACKED
            rowOk -> HudButtonStyle.ROW
            stackedOk -> HudButtonStyle.STACKED
            else -> HudButtonStyle.ICON
        }
    }
    fun buttonsFor(rowW: Float): Buttons? {
        if (f.buttons == 0) return Buttons(0, 0, 0, 0f, HudButtonStyle.ICON, 0f, 0f)
        val fit = floor((rowW + btnGap) / (HUD_MIN_TAP_DP + btnGap)).toInt().coerceAtMost(3)
        if (fit < 1) return null
        val cols = if (f.wrapButtons && f.buttons == 3) min(fit, 3) else f.buttons
        if (cols > fit) return null
        val rows = ceil(f.buttons.toFloat() / cols).toInt()
        val btnW = (rowW - (cols - 1) * btnGap) / cols
        if (btnW < HUD_MIN_TAP_DP - 0.01f) return null
        return Buttons(f.buttons, cols, rows, max(btnW, HUD_MIN_TAP_DP), styleFor(btnW), rowW, rows * buttonH + (rows - 1) * btnGap)
    }

    val boxes = mutableListOf<HudBox>()
    fun gaugeBoxes(x: Float, y: Float) {
        boxes += HudBox("gauge", x, y, gaugeW, gaugeH)
        val ch = grossChord(grossSp)
        boxes += HudBox("gauge-text", x + (gaugeW - ch) / 2f, y + grossTop, ch, grossLine, grossText, grossSp, true)
    }
    fun infoBoxes(inf: Info, x: Float, y: Float, colW: Float, center: Boolean) {
        var yy = y
        inf.rows.forEach { row ->
            val rh = row.maxOf { it.h }
            val rw = row.sumOf { it.w.toDouble() }.toFloat() + gap * 2f * (row.size - 1)
            var xx = if (center) x + (colW - rw) / 2f else x
            if (row.size == 2 && row[0].name == "week") {
                boxes += HudBox("week", x, yy + (rh - row[0].h) / 2f, row[0].w, row[0].h, row[0].text, row[0].sp, row[0].bold)
                boxes += HudBox("rpm", x + colW - row[1].w, yy, row[1].w, row[1].h, row[1].text, row[1].sp, row[1].bold)
            } else {
                row.forEach { it2 ->
                    val textW = if (it2.name == "rpm") it2.w - rpmPadH(it2.sp) * 2f else it2.w
                    if (it2.name == "rpm") {
                        boxes += HudBox("rpm", xx, yy, it2.w, it2.h)
                        boxes +=
                            HudBox("rpm-text", xx + rpmPadH(it2.sp), yy + rpmPadV(it2.sp), textW, m.lineDp(it2.sp), it2.text, it2.sp, true)
                    } else {
                        boxes += HudBox(it2.name, xx, yy, it2.w, it2.h, it2.text, it2.sp, it2.bold)
                    }
                    xx += it2.w + gap * 2f
                }
            }
            yy += rh + gap
        }
    }
    fun dayBoxes(x: Float, y: Float, cellW: Float) {
        for (i in 0 until 7) {
            boxes += HudBox("day-$i", x + i * cellW, y, cellW, daysH(), t.dayLabels.getOrElse(i) { "" }, labelSp, true)
            if (f.dayAmounts) {
                boxes +=
                    HudBox("day-amount-$i", x + i * cellW + 1.5f, y, cellW - 3f, m.lineDp(amountSp), amountText(i, bare), amountSp)
            }
        }
    }
    fun buttonBoxes(x: Float, y: Float, b: Buttons) {
        var i = 0
        for (row in 0 until b.rows) {
            val inRow = min(b.cols, b.count - row * b.cols)
            val bw = if (inRow == b.cols) b.btnW else (b.blockW - (inRow - 1) * btnGap) / inRow
            for (col in 0 until inRow) {
                val bx = x + col * (bw + btnGap)
                val by = y + row * (buttonH + btnGap)
                boxes += HudBox("button-$i", bx, by, bw, buttonH)
                val labelW = when (b.style) {
                    HudButtonStyle.ROW -> bw - icon - 6f - 16f
                    HudButtonStyle.STACKED -> bw - 16f
                    HudButtonStyle.ICON -> 0f
                }
                if (b.style != HudButtonStyle.ICON) {
                    boxes += HudBox("button-label-$i", bx + 8f, by, labelW, buttonH, t.buttonLabels.getOrElse(i) { "" }, btnLabelSp)
                }
                i++
            }
        }
    }

    var chosen: Info? = null
    var infoW = 0f
    var topH = 0f
    var contentH: Float
    var btn: Buttons
    var cellW = 0f

    when (f.form) {
        HudForm.STACK -> {
            if (!force && gaugeW > innerW) return null
            var weekSp = baseWeekSp
            if (f.week && m.widthDp(t.week, weekSp, false) > innerW) {
                weekSp *= innerW / m.widthDp(t.week, weekSp, false) * 0.97f
                if (weekSp < MIN_TEXT_SP) return null
            }
            val below = if (f.rpm || lines.isNotEmpty()) info(innerW, false, f.rpm, false, false) ?: return null else null
            btn = buttonsFor(innerW) ?: return null
            val parts = buildList {
                if (f.week) add(m.lineDp(weekSp))
                add(gaugeH)
                if (below != null) add(below.h)
                if (btn.count > 0) add(btn.blockH)
            }
            contentH = padV * 2f + parts.sum() + gap * (parts.size - 1)
            if (!force && contentH > h + 0.01f) return null
            var y = padV
            if (f.week) {
                val ww = min(innerW, m.widthDp(t.week, weekSp, false))
                boxes += HudBox("week", padH + (innerW - ww) / 2f, y, ww, m.lineDp(weekSp), t.week, weekSp)
                y += m.lineDp(weekSp) + gap
            }
            gaugeBoxes(padH + (innerW - gaugeW) / 2f, y)
            y += gaugeH + gap
            if (below != null) {
                infoBoxes(below, padH, y, innerW, center = true)
                y += below.h + gap
            }
            if (btn.count > 0) buttonBoxes(padH, y, btn)
            chosen = below?.let { Info(it.rows, it.h, it.w, false, false, it.goalSp, it.shortGoal, weekSp, it.rpmSp) }
                ?: Info(emptyList(), 0f, 0f, false, false, baseGoalSp, false, weekSp, baseRpmSp)
            infoW = innerW
        }

        HudForm.STRIP -> {
            if (gaugeH > innerH) return null
            if (buttonH > innerH) return null
            var found: Triple<Info?, Buttons, Float>? = null
            for (bw in listOf(58f, HUD_MIN_TAP_DP)) {
                val b = if (f.buttons == 0) {
                    Buttons(0, 0, 0, 0f, HudButtonStyle.ICON, 0f, 0f)
                } else {
                    val blockW = f.buttons * bw + (f.buttons - 1) * btnGap
                    Buttons(f.buttons, f.buttons, 1, bw, styleFor(bw), blockW, buttonH)
                }
                val colW = innerW - gaugeW - gap - (if (b.count > 0) gap + b.blockW else 0f)
                if (!f.rpm && lines.isEmpty()) {
                    if (colW >= 0f) {
                        found = Triple(null, b, colW)
                        break
                    } else {
                        continue
                    }
                }
                val inf = info(colW, false, f.rpm, false, false)?.takeIf { it.h <= innerH }
                    ?: info(colW, false, f.rpm, false, true)?.takeIf { it.h <= innerH }
                if (inf != null) {
                    found = Triple(inf, b, colW)
                    break
                }
            }
            val (inf, b, colW) = found ?: return null
            btn = b
            infoW = colW
            contentH = padV * 2f + max(gaugeH, max(inf?.h ?: 0f, if (b.count > 0) buttonH else 0f))
            gaugeBoxes(padH, padV + (innerH - gaugeH) / 2f)
            if (inf != null) infoBoxes(inf, padH + gaugeW + gap, padV + (innerH - inf.h) / 2f, colW, center = false)
            if (b.count > 0) buttonBoxes(padH + innerW - b.blockW, padV + (innerH - buttonH) / 2f, b)
            chosen = inf ?: Info(emptyList(), 0f, 0f, false, false, baseGoalSp, false, baseWeekSp, baseRpmSp)
        }

        HudForm.WIDE -> {
            val colGap = gap * 2f
            infoW = innerW - gaugeW - colGap
            if (infoW < max(90f, innerW * 0.32f)) return null
            if (f.days == HudDays.INLINE) {
                cellW = infoW / 7f
                if (!daysFit(cellW)) return null
            }
            if (f.days == HudDays.ROW) {
                cellW = innerW / 7f
                if (!daysFit(cellW)) return null
            }
            btn = buttonsFor(innerW) ?: return null
            var fit: Pair<Info, Float>? = null
            for ((hi, li) in listOf(false to false, true to false, true to true, false to true)) {
                val inf = info(infoW, f.week, true, hi, li) ?: continue
                val infoH = inf.h + (if (f.days == HudDays.INLINE) gap + daysH() else 0f)
                val top = max(gaugeH, infoH)
                val sections = buildList {
                    add(top)
                    if (f.days == HudDays.ROW) add(daysH())
                    add(btn.blockH)
                }
                val total = padV * 2f + sections.sum() + gap * (sections.size - 1)
                if (total <= h + 0.01f) {
                    fit = inf to infoH
                    topH = top
                    break
                }
            }
            val (inf, infoH) = fit ?: return null
            chosen = inf
            val sections = buildList {
                add(topH)
                if (f.days == HudDays.ROW) add(daysH())
                add(btn.blockH)
            }
            contentH = padV * 2f + sections.sum() + gap * (sections.size - 1)
            gaugeBoxes(padH, padV + (topH - gaugeH) / 2f)
            val ix = padH + gaugeW + colGap
            val iy = padV + (topH - infoH) / 2f
            infoBoxes(inf, ix, iy, infoW, center = false)
            if (f.days == HudDays.INLINE) dayBoxes(ix, iy + inf.h + gap, cellW)
            var y = padV + topH + gap
            if (f.days == HudDays.ROW) {
                dayBoxes(padH, y, cellW)
                y += daysH() + gap
            }
            buttonBoxes(padH, y, btn)
        }
    }
    val inf = chosen!!
    return HudSpec(
        features = f, widthDp = w, heightDp = h, scale = s,
        padH = padH, padV = padV, gap = gap, corner = corner,
        gaugeW = gaugeW, gaugeH = gaugeH, stroke = stroke,
        percentSp = percentSp, grossSp = grossSp, shortGross = shortGross, gaugeTextTop = percentTop,
        goalLines = lines.size.coerceAtMost(f.goalLines), goalSp = inf.goalSp, shortGoal = inf.shortGoal, linesInline = inf.linesInline,
        weekSp = inf.weekSp, headerInline = inf.headerInline,
        rpmSp = inf.rpmSp, rpmPadH = rpmPadH(inf.rpmSp), rpmPadV = rpmPadV(inf.rpmSp),
        dotDp = dot, todayDotDp = todayDot, dotAreaDp = dotArea, dayLabelSp = labelSp, dayAmountSp = amountSp, dayAmountsBare = bare,
        dayCellW = cellW,
        buttonCount = btn.count, buttonCols = btn.cols, buttonRows = btn.rows, buttonW = btn.btnW, buttonH = buttonH, buttonGap = btnGap,
        buttonIcon = icon, buttonLabelSp = btnLabelSp, buttonStyle = btn.style,
        infoW = infoW, topH = topH, contentH = contentH,
        boxes = boxes,
    )
}
