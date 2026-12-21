package com.truckerload.presentation.motion

/**
 * Shared motion numbers for the polish pack. Pure functions so unit tests
 * can lock stagger, sheet depth, and swipe-dismiss without Compose.
 */
object MotionTokens {
    const val STAGGER_STEP_MS = 30
    const val STAGGER_CAP_MS = 180
    const val STAGGER_DURATION_MS = 180
    const val ENTRANCE_WINDOW_MS = 420
    const val SHEET_SCALE = 0.96f
    const val SHEET_SCRIM_ALPHA = 0.28f
    const val SHEET_DURATION_MS = 280
    const val PRESS_SCALE = 0.96f
    const val DISMISS_DISTANCE_FRACTION = 0.18f
    const val DISMISS_VELOCITY_PX = 1400f
    const val DISMISS_BACKDROP_TRAVEL = 0.45f
    const val SEARCH_REVEAL_MS = 180
    const val CELEBRATION_HOLD_MS = 900
    const val PILL_SQUASH = 0.06f
    const val DISMISS_BACKDROP_FADE = 0.72f
    const val PILL_VELOCITY_DIVISOR = 4200f
    const val SEARCH_DIM_ALPHA = 0.72f
    const val ENTRANCE_SCALE_START = 0.98f
    const val ENTRANCE_SCALE_RANGE = 0.02f

    fun staggerDelayMs(index: Int, reduceMotion: Boolean): Int {
        if (reduceMotion || index <= 0) return 0
        return (index * STAGGER_STEP_MS).coerceAtMost(STAGGER_CAP_MS)
    }

    fun sheetScale(progress: Float, reduceMotion: Boolean): Float {
        if (reduceMotion) return 1f
        val t = progress.coerceIn(0f, 1f)
        return 1f - (1f - SHEET_SCALE) * t
    }

    fun sheetScrimAlpha(progress: Float, reduceMotion: Boolean): Float {
        if (reduceMotion) return 0f
        return SHEET_SCRIM_ALPHA * progress.coerceIn(0f, 1f)
    }

    fun dismissBackdropAlpha(dragPx: Float, heightPx: Float): Float {
        if (heightPx <= 0f) return 1f
        val travel = (heightPx * DISMISS_BACKDROP_TRAVEL).coerceAtLeast(1f)
        val t = (dragPx / travel).coerceIn(0f, 1f)
        return 1f - t * DISMISS_BACKDROP_FADE
    }

    fun shouldDismiss(dragPx: Float, velocityPx: Float, heightPx: Float): Boolean {
        val threshold = (heightPx * DISMISS_DISTANCE_FRACTION).coerceAtLeast(1f)
        return dragPx >= threshold || velocityPx >= DISMISS_VELOCITY_PX
    }

    fun pillSquash(velocityPx: Float, reduceMotion: Boolean): Float {
        if (reduceMotion) return 1f
        val stretch = (velocityPx / PILL_VELOCITY_DIVISOR).coerceIn(-PILL_SQUASH, PILL_SQUASH)
        return 1f + stretch
    }
}
