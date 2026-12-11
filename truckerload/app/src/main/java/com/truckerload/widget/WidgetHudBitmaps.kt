@file:Suppress("MagicNumber", "MaxLineLength")

package com.truckerload.widget

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import androidx.core.graphics.createBitmap
import com.truckerload.widget.glance.HudGaugeGeometry
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * The HUD gauge: Glance has no Canvas, so the 230° dial is one small bitmap.
 * Width is capped at [MAX_GAUGE_PX] (240) so one bitmap stays near 100 KB.
 * [RESPONSIVE_GAUGE_PX] is tighter: API 30 and below ship every responsive size in one Binder
 * transaction, and 6×400px bitmaps used to blow the 1 MB limit.
 */
internal object WidgetHudBitmaps {
    const val MAX_GAUGE_PX = 240

    /** Cap used when Glance is in [androidx.glance.appwidget.SizeMode.Responsive] (about 160–180px). */
    const val RESPONSIVE_GAUGE_PX = 168
    private const val MIN_GAUGE_PX = 48
    private const val TICKS = 30
    private const val MAJOR_EVERY = 5
    private const val GLOW_OUTER_ALPHA = 0x1A
    private const val GLOW_INNER_ALPHA = 0x33

    /** Pixel size for a gauge drawn at [widthDp] × [heightDp] on a [density] screen. */
    fun gaugePx(widthDp: Float, heightDp: Float, density: Float, maxPx: Int = MAX_GAUGE_PX): Pair<Int, Int> {
        val cap = maxPx.coerceAtLeast(MIN_GAUGE_PX)
        val wantW = (widthDp * density).roundToInt().coerceAtLeast(MIN_GAUGE_PX)
        val w = wantW.coerceAtMost(cap)
        val h = (w * heightDp / widthDp.coerceAtLeast(1f)).roundToInt().coerceAtLeast(MIN_GAUGE_PX / 2)
        return w to h
    }

    /**
     * Horseshoe dial ([HudGaugeGeometry.START_DEG] + [HudGaugeGeometry.SWEEP_DEG]). [fraction] 0..1 (clamped)
     * fills it with [fill] over a two-layer soft glow; the rest is [track]. Minor ticks are notches cut across
     * the band in [notch] (the plate colour); every fifth also gets a short inner mark in [tick].
     */
    @Suppress("LongParameterList")
    fun gauge(widthPx: Int, heightPx: Int, fraction: Float, fill: Int, track: Int, tick: Int, notch: Int): Bitmap {
        val w = widthPx.coerceAtLeast(MIN_GAUGE_PX)
        val h = heightPx.coerceAtLeast(MIN_GAUGE_PX / 2)
        val bitmap = createBitmap(w, h)
        val canvas = Canvas(bitmap)
        val g = HudGaugeGeometry
        val wf = w.toFloat()
        val stroke = g.stroke(wf)
        val r = g.radius(wf)
        val cx = wf / 2f
        val cy = g.centerY(wf)
        val oval = RectF(cx - r, cy - r, cx + r, cy + r)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeCap = Paint.Cap.ROUND
        }
        paint.strokeWidth = stroke
        paint.color = track
        canvas.drawArc(oval, g.START_DEG, g.SWEEP_DEG, false, paint)
        val f = fraction.coerceIn(0f, 1f)
        if (f > 0f) {
            val sweep = g.SWEEP_DEG * f
            paint.strokeWidth = stroke * 1.6f
            paint.color = (fill and 0x00FFFFFF) or (GLOW_OUTER_ALPHA shl 24)
            canvas.drawArc(oval, g.START_DEG, sweep, false, paint)
            paint.strokeWidth = stroke * 1.25f
            paint.color = (fill and 0x00FFFFFF) or (GLOW_INNER_ALPHA shl 24)
            canvas.drawArc(oval, g.START_DEG, sweep, false, paint)
            paint.strokeWidth = stroke
            paint.color = fill
            canvas.drawArc(oval, g.START_DEG, sweep, false, paint)
        }
        paint.strokeCap = Paint.Cap.BUTT
        val bandIn = r - stroke / 2f
        val bandOut = r + stroke / 2f
        val markIn = bandIn - wf * 0.018f
        for (i in 1 until TICKS) {
            val a = Math.toRadians((g.START_DEG + g.SWEEP_DEG * i / TICKS).toDouble())
            val ca = cos(a).toFloat()
            val sa = sin(a).toFloat()
            val major = i % MAJOR_EVERY == 0
            paint.strokeWidth = (stroke * if (major) 0.14f else 0.09f).coerceAtLeast(1f)
            paint.color = notch
            canvas.drawLine(cx + bandIn * ca, cy + bandIn * sa, cx + bandOut * ca, cy + bandOut * sa, paint)
            if (major) {
                paint.color = tick
                canvas.drawLine(cx + markIn * ca, cy + markIn * sa, cx + (bandIn - 1f) * ca, cy + (bandIn - 1f) * sa, paint)
            }
        }
        return bitmap
    }
}
