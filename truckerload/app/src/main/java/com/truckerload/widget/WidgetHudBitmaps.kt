@file:Suppress("MagicNumber", "MaxLineLength")

package com.truckerload.widget

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import androidx.core.graphics.createBitmap
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * The HUD gauge: Glance has no Canvas, so the semicircle is one small bitmap.
 * Width is capped at [MAX_GAUGE_PX] so the RemoteViews payload stays far below the 1 MB limit
 * (420 × 222 ARGB_8888 ≈ 373 KB worst case); the launcher scales it to the gauge box.
 */
internal object WidgetHudBitmaps {
    const val MAX_GAUGE_PX = 420
    private const val MIN_GAUGE_PX = 48
    private const val TICKS = 10
    private const val GLOW_ALPHA = 0x26

    /** Pixel size for a gauge drawn at [widthDp] × [heightDp] on a [density] screen. */
    fun gaugePx(widthDp: Float, heightDp: Float, density: Float): Pair<Int, Int> {
        val wantW = (widthDp * density).roundToInt().coerceAtLeast(MIN_GAUGE_PX)
        val w = wantW.coerceAtMost(MAX_GAUGE_PX)
        val h = (w * heightDp / widthDp.coerceAtLeast(1f)).roundToInt().coerceAtLeast(MIN_GAUGE_PX / 2)
        return w to h
    }

    /**
     * Semicircle from 9 o'clock to 3 o'clock. [fraction] 0..1 (clamped) fills it with [fill];
     * the rest is [track]. A wide low-alpha stroke under the fill stands in for the mockup's glow.
     */
    @Suppress("LongParameterList")
    fun gauge(widthPx: Int, heightPx: Int, strokeRatio: Float, fraction: Float, fill: Int, track: Int, tick: Int): Bitmap {
        val w = widthPx.coerceAtLeast(MIN_GAUGE_PX)
        val h = heightPx.coerceAtLeast(MIN_GAUGE_PX / 2)
        val bitmap = createBitmap(w, h)
        val canvas = Canvas(bitmap)
        val stroke = w * strokeRatio
        val glowStroke = stroke * 1.6f
        val r = w / 2f - glowStroke / 2f
        val cx = w / 2f
        val cy = w / 2f
        val oval = RectF(cx - r, cy - r, cx + r, cy + r)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeCap = Paint.Cap.ROUND
        }
        paint.strokeWidth = stroke
        paint.color = track
        canvas.drawArc(oval, 180f, 180f, false, paint)
        val f = fraction.coerceIn(0f, 1f)
        if (f > 0f) {
            paint.strokeWidth = glowStroke
            paint.color = (fill and 0x00FFFFFF) or (GLOW_ALPHA shl 24)
            canvas.drawArc(oval, 180f, 180f * f, false, paint)
            paint.strokeWidth = stroke
            paint.color = fill
            canvas.drawArc(oval, 180f, 180f * f, false, paint)
        }
        // Inner tick marks, like a dashboard dial.
        paint.strokeCap = Paint.Cap.BUTT
        paint.strokeWidth = (stroke * 0.16f).coerceAtLeast(1f)
        paint.color = tick
        val inner = r - stroke * 0.95f
        val outer = r - stroke * 0.62f
        for (i in 1 until TICKS) {
            val a = Math.toRadians(180.0 + 180.0 * i / TICKS)
            val len = if (i % 5 == 0) inner - stroke * 0.35f else inner
            canvas.drawLine(
                cx + (len * cos(a)).toFloat(),
                cy + (len * sin(a)).toFloat(),
                cx + (outer * cos(a)).toFloat(),
                cy + (outer * sin(a)).toFloat(),
                paint,
            )
        }
        return bitmap
    }
}
