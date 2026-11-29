package com.truckerload.widget.glance

import com.truckerload.widget.WidgetSizeMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** The HUD size decision across many widths × heights, three languages and all goal states. */
class HudLayoutTest {

    private fun ru(goalMet: Boolean = false, noGoal: Boolean = false) = HudTexts(
        percent = if (noGoal) {
            "—"
        } else if (goalMet) {
            "112%"
        } else {
            "89%"
        },
        grossFull = if (goalMet) "$14,606" else "$11,606",
        grossShort = if (goalMet) "$14.6k" else "$11.6k",
        goalFull = when {
            noGoal -> "Цель не задана"
            goalMet -> "Цель выполнена! 🎉"
            else -> "Цель $13,000"
        },
        goalShort = when {
            noGoal -> "Цель не задана"
            goalMet -> "Цель выполнена! 🎉"
            else -> "Цель $13k"
        },
        secondFull = when {
            noGoal -> null
            goalMet -> "+$1,606 сверх цели"
            else -> "Осталось $1,394"
        },
        secondShort = when {
            noGoal -> null
            goalMet -> "+$1.6k сверх цели"
            else -> "Осталось $1.4k"
        },
        singleFull = when {
            noGoal -> "Цель не задана"
            goalMet -> "Цель выполнена! 🎉"
            else -> "Осталось $1,394"
        },
        singleShort = when {
            noGoal -> "Цель не задана"
            goalMet -> "Цель выполнена! 🎉"
            else -> "Осталось $1.4k"
        },
        week = "22 – 28 нояб",
        rpm = "RPM $2.82",
        dayLabels = listOf("Вс", "Пн", "Вт", "Ср", "Чт", "Пт", "Сб"),
        dayAmounts = listOf("$3.8k", "$5.3k", "$2.5k", "—", "—", "—", "—"),
        buttonLabels = listOf("Камера", "Сканер", "Дизель"),
    )

    private fun en() = ru().copy(
        goalFull = "Goal $13,000", goalShort = "Goal $13k", secondFull = "$1,394 left", secondShort = "$1.4k left",
        singleFull = "$1,394 left", singleShort = "$1.4k left", week = "Nov 22 – 28",
        dayLabels = listOf("Su", "Mo", "Tu", "We", "Th", "Fr", "Sa"), buttonLabels = listOf("Camera", "Scanner", "Diesel"),
    )

    private fun fr() = ru(goalMet = true).copy(
        goalFull = "Objectif atteint ! 🎉", goalShort = "Objectif atteint ! 🎉",
        secondFull = "+$1,606 au-delà de l'objectif", secondShort = "+$1.6k au-delà de l'objectif",
        singleFull = "Objectif atteint ! 🎉", singleShort = "Objectif atteint ! 🎉", week = "22 – 28 nov.",
        dayLabels = listOf("Di", "Lu", "Ma", "Me", "Je", "Ve", "Sa"), buttonLabels = listOf("Caméra", "Scanner", "Diesel"),
    )

    private fun problems(s: HudSpec): List<String> {
        val m = ApproxHudMeasure
        val out = mutableListOf<String>()
        for (b in s.boxes) {
            if (b.x < -EPS || b.y < -EPS || b.x + b.w > s.widthDp + EPS || b.y + b.h > s.heightDp + EPS) out += "outside ${b.name}"
            if (b.text != null && m.widthDp(b.text, b.sp, b.bold) > b.w + EPS) out += "text ${b.name} '${b.text}'"
            if (b.name.matches(Regex("button-\\d")) && (b.w < HUD_MIN_TAP_DP - EPS || b.h < HUD_MIN_TAP_DP - EPS)) out += "tap ${b.name}"
        }
        val solid = s.boxes.filter {
            it.name == "gauge" || it.name == "week" || it.name == "rpm" || it.name.startsWith("goal-line") ||
                it.name.matches(Regex("day-\\d")) || it.name.matches(Regex("button-\\d"))
        }
        for (i in solid.indices) {
            for (j in i + 1 until solid.size) {
                val a = solid[i]
                val b = solid[j]
                if (a.x < b.x + b.w - EPS && b.x < a.x + a.w - EPS && a.y < b.y + b.h - EPS &&
                    b.y < a.y + a.h - EPS
                ) {
                    out += "overlap ${a.name}/${b.name}"
                }
            }
        }
        if (s.contentH > s.heightDp + EPS) out += "content ${s.contentH} > ${s.heightDp}"
        return out
    }

    @Test
    fun everySize110to560_fitsWithoutClipOverlapOrSmallTargets() {
        val texts = listOf(ru(), ru(goalMet = true), ru(noGoal = true), en(), fr())
        var count = 0
        val bad = mutableListOf<String>()
        for (t in texts) {
            for (w in 110..560 step 10) {
                for (h in 110..560 step 10) {
                    count++
                    val s = hudLayoutFor(w.toFloat(), h.toFloat(), t)
                    val p = problems(s)
                    if (p.isNotEmpty()) bad += "${w}x$h ${s.features.name}: $p"
                }
            }
        }
        assertTrue(bad.take(10).joinToString("\n"), bad.isEmpty())
        assertEquals(5 * 46 * 46, count)
    }

    @Test
    fun oddSizes_fitToo() {
        for (w in listOf(113, 127, 149, 199, 233, 251, 287, 311, 349, 401, 433)) {
            for (h in listOf(111, 133, 157, 181, 207, 243, 277, 333, 389)) {
                val s = hudLayoutFor(w.toFloat(), h.toFloat(), ru())
                assertTrue("${w}x$h ${problems(s)}", problems(s).isEmpty())
            }
        }
    }

    @Test
    fun launcherCells_showWhatFits() {
        fun at(w: Int, h: Int) = hudLayoutFor(w.toFloat(), h.toFloat(), ru())
        // Tiny: the gauge plus one line (remaining / goal met).
        at(110, 110).let {
            assertEquals(0, it.buttonCount)
            assertTrue(it.goalLines <= 1)
        }
        // 2×2: gauge + two buttons.
        at(170, 170).let {
            assertEquals(2, it.buttonCount)
            assertEquals(HudForm.STACK, it.form)
        }
        // 4×2 and wider: full HUD — goal lines, week, RPM pill, day markers, three buttons.
        for ((w, h) in listOf(270 to 190, 360 to 190, 450 to 190, 360 to 236)) {
            val s = at(w, h)
            assertEquals("${w}x$h", HudForm.WIDE, s.form)
            assertTrue(s.showRpm)
            assertTrue(s.days != HudDays.NONE)
            assertEquals(3, s.buttonCount)
            assertEquals(2, s.goalLines)
        }
        // 4×3 / 4×4: day row with amounts.
        for ((w, h) in listOf(360 to 300, 360 to 360, 270 to 300)) {
            val s = at(w, h)
            assertEquals(HudDays.ROW, s.days)
            assertTrue(s.showDayAmounts)
        }
        // 2×3: tall stack with week, lines, day row and wrapped buttons.
        at(170, 300).let {
            assertEquals(HudForm.STACK, it.form)
            assertEquals(3, it.buttonCount)
            assertTrue(it.days != HudDays.NONE)
        }
    }

    @Test
    fun formerResizeFailures_areFixed() {
        // 110×360 used to render the 2-row layout and leave 60% empty: now buttons stack and use the height.
        hudLayoutFor(110f, 360f, ru()).let {
            assertEquals(3, it.buttonCount)
            assertEquals(1, it.buttonCols)
            assertTrue("leftover ${it.leftoverH}", it.leftoverH < 360f * 0.25f)
        }
        // 270×300 used to clip: now fits with a day row.
        hudLayoutFor(270f, 300f, ru()).let {
            assertTrue(problems(it).isEmpty())
            assertEquals(HudDays.ROW, it.days)
        }
        // 250×120 used to overflow: now a strip with gauge and two 48dp+ buttons.
        hudLayoutFor(250f, 120f, ru()).let {
            assertTrue(problems(it).isEmpty())
            assertEquals(HudForm.STRIP, it.form)
            assertEquals(2, it.buttonCount)
        }
    }

    @Test
    fun scale_followsWidthAndHeight() {
        val narrow = hudLayoutFor(360f, 190f, ru())
        val tall = hudLayoutFor(360f, 360f, ru())
        assertTrue(tall.gaugeW > narrow.gaugeW)
        // Width-limited cell does not blow up the gauge just because it is tall.
        val skinny = hudLayoutFor(120f, 520f, ru())
        assertTrue(skinny.gaugeW <= 120f)
    }

    @Test
    fun goalMet_neverShowsZeroRemaining() {
        val s = hudLayoutFor(360f, 300f, ru(goalMet = true))
        val lines = s.boxes.filter { it.name.startsWith("goal-line") }.mapNotNull { it.text }
        assertTrue(lines.toString(), lines.any { it.contains("Цель выполнена") })
        assertTrue(lines.toString(), lines.any { it.contains("сверх цели") })
        assertFalse(lines.any { it.contains("Осталось") })
    }

    @Test
    fun noDuplicatedProgressText() {
        val s = hudLayoutFor(360f, 300f, ru())
        val all = s.boxes.filterNot { it.name.startsWith("day-") }.mapNotNull { it.text }
        assertEquals(all.toString(), all.size, all.toSet().size)
    }

    @Test
    fun sizeModeCapsRichness() {
        val small = hudLayoutFor(360f, 300f, ru(), sizeMode = WidgetSizeMode.SMALL)
        assertEquals(HudDays.NONE, small.days)
        assertFalse(small.showRpm)
        assertTrue(small.goalLines <= 1)
        val medium = hudLayoutFor(360f, 300f, ru(), sizeMode = WidgetSizeMode.MEDIUM)
        assertEquals(HudDays.NONE, medium.days)
    }

    @Test
    fun belowProviderMinimum_stillInsideCell() {
        val s = hudLayoutFor(80f, 60f, ru())
        assertTrue(s.gaugeW <= 80f)
    }

    private companion object {
        const val EPS = 0.05f
    }
}
