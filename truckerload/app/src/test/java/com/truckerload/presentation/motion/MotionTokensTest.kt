package com.truckerload.presentation.motion

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MotionTokensTest {

    @Test
    fun staggerDelay_isThirtyMsAndCapsAtEight() {
        assertEquals(0, MotionTokens.staggerDelayMs(0, reduceMotion = false))
        assertEquals(30, MotionTokens.staggerDelayMs(1, reduceMotion = false))
        assertEquals(90, MotionTokens.staggerDelayMs(3, reduceMotion = false))
        assertEquals(240, MotionTokens.staggerDelayMs(8, reduceMotion = false))
        assertEquals(240, MotionTokens.staggerDelayMs(40, reduceMotion = false))
        assertTrue(MotionTokens.STAGGER_STEP_MS in 25..35)
    }

    @Test
    fun reduceMotion_zerosStaggerAndSheetScale() {
        assertEquals(0, MotionTokens.staggerDelayMs(4, reduceMotion = true))
        assertEquals(0, MotionTokens.staggerDurationMs(reduceMotion = true))
        assertEquals(180, MotionTokens.staggerDurationMs(reduceMotion = false))
        assertEquals(1f, MotionTokens.sheetBackgroundScale(overlayOpen = true, reduceMotion = true))
        assertEquals(1f, MotionTokens.sheetBackgroundScale(overlayOpen = false, reduceMotion = false))
        assertEquals(0.96f, MotionTokens.sheetBackgroundScale(overlayOpen = true, reduceMotion = false))
    }

    @Test
    fun swipeDismiss_tracksDistanceAndVelocity() {
        assertEquals(1f, MotionTokens.swipeBackdropAlpha(0f, 1000f))
        assertTrue(MotionTokens.swipeBackdropAlpha(400f, 1000f) < 1f)
        assertEquals(MotionTokens.SWIPE_MIN_BACKDROP, MotionTokens.swipeBackdropAlpha(2000f, 1000f))
        assertFalse(MotionTokens.shouldDismissSwipe(20f, 0f, 1000f))
        assertTrue(MotionTokens.shouldDismissSwipe(200f, 0f, 1000f))
        assertTrue(MotionTokens.shouldDismissSwipe(10f, 2_000f, 1000f))
        assertFalse(MotionTokens.shouldDismissSwipe(0f, 3_000f, 1000f))
    }

    @Test
    fun pillStretch_isIdentityAtRestAndSquashesInFlight() {
        val (restX, restY) = MotionTokens.pillStretch(0f)
        assertEquals(1f, restX)
        assertEquals(1f, restY)
        val (moveX, moveY) = MotionTokens.pillStretch(1f)
        assertTrue(moveX > 1f)
        assertTrue(moveY < 1f)
    }
}
