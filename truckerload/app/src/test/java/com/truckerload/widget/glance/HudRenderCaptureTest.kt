package com.truckerload.widget.glance

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Rect
import android.os.Looper
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.RemoteViews
import android.widget.TextView
import androidx.activity.ComponentActivity
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.glance.appwidget.ExperimentalGlanceRemoteViewsApi
import androidx.glance.appwidget.GlanceRemoteViews
import com.truckerload.widget.WidgetCabinColors
import com.truckerload.widget.WidgetHudBitmaps
import com.truckerload.widget.WidgetSizeMode
import com.truckerload.widget.WidgetStats
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.io.FileOutputStream
import java.time.LocalDate

/**
 * Real Glance renders of the Dashboard HUD at launcher cell sizes, dark + light, plus a view-tree
 * check of every render: nothing outside the cell, no text wider than its view, buttons ≥ 48dp and
 * not overlapping. Output: env HUD_CAPTURE_DIR, or /tmp/hud-captures (PNGs + hud-results.txt).
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [33], qualifiers = "ru-rRU-w411dp-h891dp-xxhdpi")
class HudRenderCaptureTest {

    private val sizes = listOf(
        "2x2" to DpSize(170.dp, 170.dp),
        "3x2" to DpSize(270.dp, 190.dp),
        "4x2" to DpSize(360.dp, 190.dp),
        "4x3" to DpSize(360.dp, 300.dp),
        "4x4" to DpSize(360.dp, 360.dp),
        "5x2" to DpSize(450.dp, 190.dp),
        "2x3" to DpSize(170.dp, 300.dp),
        "3x3" to DpSize(270.dp, 300.dp),
        "110x360" to DpSize(110.dp, 360.dp),
        "250x120" to DpSize(250.dp, 120.dp),
        "110x110" to DpSize(110.dp, 110.dp),
        "2x1" to DpSize(170.dp, 110.dp),
        "4x1" to DpSize(360.dp, 110.dp),
        "140x230" to DpSize(140.dp, 230.dp),
        "245x200" to DpSize(245.dp, 200.dp),
        "300x150" to DpSize(300.dp, 150.dp),
    )

    private val today = LocalDate.of(2026, 11, 24)
    private val weekRange = "22 – 28 нояб"

    @Test
    fun captureAllSizesDarkAndLight_andCheckViews() {
        val controller = Robolectric.buildActivity(ComponentActivity::class.java).setup()
        try {
            captureAll(controller.get())
        } finally {
            controller.pause().stop().destroy()
        }
    }

    private fun captureAll(activity: ComponentActivity) {
        val dir = File(System.getenv("HUD_CAPTURE_DIR") ?: "/tmp/hud-captures").apply { mkdirs() }
        val report = StringBuilder()
        val problems = mutableListOf<String>()
        val themes = listOf("dark" to WidgetCabinColors.ForestDark, "light" to WidgetCabinColors.ForestLight)
        for ((theme, colors) in themes) {
            for ((label, size) in sizes) {
                val r = render(activity, size, colors, stats())
                save(r.framed, dir, "hud-$label-$theme.png")
                r.framed.recycle()
                if (theme == "dark") report.appendLine(describe(label, size, r))
                problems += r.issues.map { "$label/$theme: $it" }
            }
        }
        val extras = listOf(
            Extra("4x3-goal-met-dark", DpSize(360.dp, 300.dp), WidgetCabinColors.ForestDark, stats(goalMet = true)),
            Extra("4x3-goal-met-light", DpSize(360.dp, 300.dp), WidgetCabinColors.ForestLight, stats(goalMet = true)),
            Extra("3x3-goal-met-dark", DpSize(270.dp, 300.dp), WidgetCabinColors.ForestDark, stats(goalMet = true)),
            Extra("3x2-goal-met-dark", DpSize(270.dp, 190.dp), WidgetCabinColors.ForestDark, stats(goalMet = true)),
            Extra("2x3-goal-met-dark", DpSize(170.dp, 300.dp), WidgetCabinColors.ForestDark, stats(goalMet = true)),
            Extra("3x3-stress-dark", DpSize(270.dp, 300.dp), WidgetCabinColors.ForestDark, stressStats(), stressDay),
            Extra("3x3-stress-light", DpSize(270.dp, 300.dp), WidgetCabinColors.ForestLight, stressStats(), stressDay),
            Extra("4x3-stress-dark", DpSize(360.dp, 300.dp), WidgetCabinColors.ForestDark, stressStats(), stressDay),
            Extra("5x2-stress-dark", DpSize(450.dp, 190.dp), WidgetCabinColors.ForestDark, stressStats(), stressDay),
        )
        for (e in extras) {
            val r = render(activity, e.size, e.colors, e.stats, e.day)
            save(r.framed, dir, "hud-${e.name}.png")
            r.framed.recycle()
            problems += r.issues.map { "${e.name}: $it" }
            report.appendLine(describe(e.name, e.size, r))
        }
        report.appendLine("issues: ${if (problems.isEmpty()) "none" else problems.joinToString("; ")}")
        File(dir, "hud-results.txt").writeText(report.toString())
        println(report)
        assertTrue(problems.joinToString("\n"), problems.isEmpty())
    }

    private fun describe(label: String, size: DpSize, r: Rendered): String {
        val s = r.spec
        val parts = buildList {
            add("gauge ${s.gaugeW.toInt()}dp")
            if (s.goalLines > 0) add("${s.goalLines} goal line(s)${if (s.shortGoal) " short" else ""}")
            if (s.showWeek) add("week")
            if (s.showRpm) add("RPM pill")
            if (s.days != HudDays.NONE) add("days ${s.days.name.lowercase()}${if (s.showDayAmounts) "+amounts" else ""}")
            if (s.buttonCount >
                0
            ) {
                add(
                    "${s.buttonCount} button(s) ${s.buttonCols}x${s.buttonRows} ${s.buttonStyle.name.lowercase()} ${s.buttonH.toInt()}dp",
                )
            }
        }
        return "$label (${size.width.value.toInt()}x${size.height.value.toInt()}): ${s.features.name} ${s.form} · " +
            parts.joinToString(", ") + " · gauge bitmap ${r.gaugeBytes} B · RemoteViews bitmaps ${r.remoteBitmapBytes ?: "n/a"} B"
    }

    private class Extra(
        val name: String,
        val size: DpSize,
        val colors: WidgetCabinColors,
        val stats: WidgetStats,
        val day: LocalDate = LocalDate.of(2026, 11, 24),
    )

    /** Saturday: every day of the week already driven. */
    private val stressDay = LocalDate.of(2026, 11, 28)

    /** Seven $10k+ days: the day amounts must still never collide. */
    private fun stressStats(): WidgetStats {
        val days = listOf(12_400.0, 10_800.0, 11_600.0, 13_200.0, 10_100.0, 14_900.0, 12_000.0)
        return WidgetStats(
            loadsCount = 9,
            totalMiles = 9_870.0,
            totalLoadRate = days.sum(),
            weeklyProfitGoal = 90_000.0,
            goalProgressPercent = (days.sum() / 90_000.0 * 100.0).toFloat(),
            goalRemainingAmount = 90_000.0 - days.sum(),
            weekLoadMask = 0b1111111,
            dayLoads = listOf(1, 1, 2, 1, 1, 2, 1),
            dayGross = days,
            updatedAtMillis = 1L,
        )
    }

    private fun stats(goalMet: Boolean = false): WidgetStats {
        val gross = if (goalMet) 14_606.0 else 11_606.0
        return WidgetStats(
            loadsCount = 4,
            totalMiles = 4_115.0,
            totalLoadRate = gross,
            weeklyProfitGoal = 13_000.0,
            goalProgressPercent = (gross / 13_000.0 * 100.0).toFloat(),
            goalRemainingAmount = (13_000.0 - gross).coerceAtLeast(0.0),
            weekLoadMask = 0b0000111,
            dayLoads = listOf(1, 2, 1, 0, 0, 0, 0),
            dayGross = listOf(3_800.0, 5_300.0, gross - 9_100.0, 0.0, 0.0, 0.0, 0.0),
            updatedAtMillis = 1L,
        )
    }

    private class Rendered(
        val framed: Bitmap,
        val spec: HudSpec,
        val issues: List<String>,
        val gaugeBytes: Int,
        val remoteBitmapBytes: Long?,
    )

    @OptIn(ExperimentalGlanceRemoteViewsApi::class, ExperimentalCoroutinesApi::class)
    private fun render(
        activity: ComponentActivity,
        size: DpSize,
        colors: WidgetCabinColors,
        shown: WidgetStats,
        day: LocalDate = today,
    ): Rendered {
        val done = CompletableDeferred<RemoteViews>()
        CoroutineScope(Dispatchers.Main).launch {
            val result = GlanceRemoteViews().compose(context = activity, size = size) {
                CompositionLocalProvider(
                    LocalCabinColors provides colors,
                    LocalWidgetSizeMode provides WidgetSizeMode.AUTO,
                ) {
                    HudBody(activity, shown, shown, selectedOffset = 2, today = day, weekRange = weekRange)
                }
            }
            done.complete(result.remoteViews)
        }
        val looper = shadowOf(Looper.getMainLooper())
        repeat(40) {
            looper.idle()
            if (done.isCompleted) return@repeat
        }
        val remote = done.getCompleted()
        val host = FrameLayout(activity)
        host.addView(remote.apply(activity, host))
        val density = activity.resources.displayMetrics.density
        val width = (size.width.value * density).toInt()
        val height = (size.height.value * density).toInt()
        host.measure(
            View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(height, View.MeasureSpec.EXACTLY),
        )
        host.layout(0, 0, width, height)
        looper.idle()
        val widget = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        host.draw(Canvas(widget))

        val model = hudModel(activity, shown, shown, day, HudDisplayPrefs(weekRange = weekRange))
        val spec = hudLayoutFor(size.width.value, size.height.value, model.texts, PaintHudMeasure(1f))
        val (gw, gh) = WidgetHudBitmaps.gaugePx(spec.gaugeW, spec.gaugeH, density)
        val gauge = WidgetHudBitmaps.gauge(gw, gh, model.fraction, colors.accent, colors.track, colors.secondary, colors.bg)
        val gaugeBytes = gauge.byteCount
        gauge.recycle()
        val issues = checkViews(host, density, model.texts.buttonLabels).toMutableList()
        if (gaugeBytes >= BITMAP_BUDGET_BYTES) issues += "gauge bitmap $gaugeBytes B over budget"
        val remoteBytes = remoteBitmapBytes(remote)
        if (remoteBytes != null && remoteBytes >= BITMAP_BUDGET_BYTES) issues += "RemoteViews bitmaps $remoteBytes B over budget"
        host.removeAllViews()
        val out = framed(widget, density)
        widget.recycle()
        return Rendered(out, spec, issues, gaugeBytes, remoteBytes)
    }

    /** The resize checker on the real applied view tree. */
    private fun checkViews(host: ViewGroup, density: Float, buttonLabels: List<String>): List<String> {
        val issues = mutableListOf<String>()
        val hostRect = Rect(0, 0, host.width, host.height)
        var contentRight = 0
        val texts = mutableListOf<Pair<TextView, Rect>>()
        val buttons = mutableListOf<Pair<String, Rect>>()
        fun rectOf(v: View): Rect {
            val loc = IntArray(2)
            var x = 0
            var y = 0
            var cur: View? = v
            while (cur != null && cur !== host) {
                x += cur.left - cur.scrollX
                y += cur.top - cur.scrollY
                cur = cur.parent as? View
            }
            loc[0] = x
            loc[1] = y
            return Rect(x, y, x + v.width, y + v.height)
        }
        fun walk(v: View) {
            if (v.visibility != View.VISIBLE) return
            val r = rectOf(v)
            if (r.right > contentRight) contentRight = r.right
            if (v.width > 0 && v.height > 0 && !Rect(hostRect).apply { inset(-1, -1) }.contains(r)) {
                issues += "outside cell: ${v.javaClass.simpleName} $r"
            }
            if (v is TextView && !v.text.isNullOrEmpty()) {
                val need = v.paint.measureText(v.text.toString())
                val have = v.width - v.totalPaddingLeft - v.totalPaddingRight
                if (need > have + 1.5f) issues += "text clipped: '${v.text}' ${need.toInt()}px > ${have}px"
                if (v.height < v.lineHeight - 2) issues += "text cut vertically: '${v.text}'"
                texts += v to r
            }
            if (v is ImageView && v.contentDescription?.toString() in buttonLabels) {
                var tap: View? = v
                while (tap != null && tap !== host && !tap.isClickable) tap = tap.parent as? View
                if (tap == null || tap === host) {
                    issues += "button '${v.contentDescription}' not clickable"
                } else {
                    val tr = rectOf(tap)
                    val minPx = 48f * density - 1.5f
                    if (tr.width() < minPx ||
                        tr.height() < minPx
                    ) {
                        issues +=
                            "button '${v.contentDescription}' tap ${tr.width() / density}x${tr.height() / density}dp"
                    }
                    buttons += v.contentDescription.toString() to tr
                }
            }
            if (v is ViewGroup) for (i in 0 until v.childCount) walk(v.getChildAt(i))
        }
        walk(host)
        if (contentRight > host.width) {
            issues += "RemoteViews width ${contentRight}px > slot ${host.width}px"
        }
        for (i in buttons.indices) {
            for (j in i + 1 until buttons.size) {
                if (Rect.intersects(buttons[i].second, buttons[j].second)) {
                    issues +=
                        "buttons overlap: ${buttons[i].first}/${buttons[j].first}"
                }
            }
        }
        for (i in texts.indices) {
            for (j in i + 1 until texts.size) {
                val a = texts[i].second
                val b = texts[j].second
                val ia = Rect(a).apply { inset(1, 1) }
                if (Rect.intersects(ia, Rect(b).apply { inset(1, 1) })) {
                    issues +=
                        "text overlap: '${texts[i].first.text}'/'${texts[j].first.text}'"
                }
            }
        }
        return issues
    }

    /** RemoteViews.estimateMemoryUsage() is @hide; read it reflectively when available. */
    private fun remoteBitmapBytes(remote: RemoteViews): Long? = runCatching {
        val m = RemoteViews::class.java.getDeclaredMethod("estimateMemoryUsage").apply { isAccessible = true }
        (m.invoke(remote) as Number).toLong()
    }.getOrNull()

    private fun framed(widget: Bitmap, density: Float): Bitmap {
        val margin = (12f * density).toInt()
        val out = Bitmap.createBitmap(widget.width + margin * 2, widget.height + margin * 2, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        canvas.drawColor(Color.parseColor("#3A4152"))
        canvas.drawBitmap(widget, margin.toFloat(), margin.toFloat(), null)
        return out
    }

    private fun save(bitmap: Bitmap, dir: File, name: String) {
        FileOutputStream(File(dir, name)).use { out -> assertTrue(bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)) }
    }

    private companion object {
        const val BITMAP_BUDGET_BYTES = 1_000_000
    }
}
