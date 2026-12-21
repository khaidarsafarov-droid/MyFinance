package com.truckerload.presentation.motion

/**
 * Shared motion numbers for the polish pack.
 * Pure values so unit tests can lock stagger, reduce-motion, and swipe math
 * without composing a screen.
 */
object MotionTokens {
    const val STAGGER_STEP_MS = 30
    const val STAGGER_CAP_INDEX = 8
    const val STAGGER_ENTER_MS = 180
    const val STAGGER_INITIAL_SCALE = 0.98f
    const val STAGGER_SLIDE_DP = 10f

    const val SHEET_BACKGROUND_SCALE = 0.96f
    const val SHEET_SCRIM_ALPHA = 0.28f
    const val SHEET_DEPTH_MS = 280

    const val PRESS_SCALE = 0.96f

    const val PILL_SQUASH_X = 1.06f
    const val PILL_SQUASH_Y = 0.94f

    const val SWIPE_DISMISS_FRACTION = 0.18f
    const val SWIPE_DISMISS_VELOCITY = 1_400f
    const val SWIPE_MIN_BACKDROP = 0.28f

    const val CELEBRATION_HOLD_MS = 900L
    const val CELEBRATION_PARTICLE_COUNT = 14

    const val TOUCH_TARGET_DP = 48

    fun staggerDelayMs(index: Int, reduceMotion: Boolean): Int {
        if (reduceMotion) return 0
        val capped = index.coerceIn(0, STAGGER_CAP_INDEX)
        return capped * STAGGER_STEP_MS
    }

    fun staggerDurationMs(reduceMotion: Boolean): Int = if (reduceMotion) 0 else STAGGER_ENTER_MS

    fun sheetBackgroundScale(overlayOpen: Boolean, reduceMotion: Boolean): Float =
        if (!overlayOpen || reduceMotion) 1f else SHEET_BACKGROUND_SCALE

    fun swipeBackdropAlpha(dragPx: Float, heightPx: Float): Float {
        if (heightPx <= 0f) return 1f
        val progress = (dragPx / heightPx).coerceIn(0f, 1f)
        return (1f - progress).coerceAtLeast(SWIPE_MIN_BACKDROP)
    }

    fun shouldDismissSwipe(dragPx: Float, velocityPx: Float, heightPx: Float): Boolean {
        val threshold = (heightPx * SWIPE_DISMISS_FRACTION).coerceAtLeast(1f)
        val flung = dragPx > 0f && velocityPx >= SWIPE_DISMISS_VELOCITY
        return flung || dragPx >= threshold
    }

    fun pillStretch(progressDelta: Float): Pair<Float, Float> {
        val travel = progressDelta.coerceIn(0f, 1f)
        val scaleX = 1f + (PILL_SQUASH_X - 1f) * travel
        val scaleY = 1f - (1f - PILL_SQUASH_Y) * travel
        return scaleX to scaleY
    }
}
