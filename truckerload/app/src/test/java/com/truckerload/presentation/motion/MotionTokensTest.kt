package com.truckerload.presentation.motion

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MotionTokensTest {

    @Test
    fun staggerDelay_capsLongListsAndHonorsReduceMotion() {
        assertEquals(0, MotionTokens.staggerDelayMs(0, reduceMotion = false))
        assertEquals(30, MotionTokens.staggerDelayMs(1, reduceMotion = false))
        assertEquals(90, MotionTokens.staggerDelayMs(3, reduceMotion = false))
        assertEquals(MotionTokens.STAGGER_CAP_MS, MotionTokens.staggerDelayMs(40, reduceMotion = false))
        assertEquals(0, MotionTokens.staggerDelayMs(8, reduceMotion = true))
    }

    @Test
    fun sheetDepth_scalesAndDimsOnlyWhenMotionIsOn() {
        assertEquals(1f, MotionTokens.sheetScale(1f, reduceMotion = true), 0.001f)
        assertEquals(MotionTokens.SHEET_SCALE, MotionTokens.sheetScale(1f, reduceMotion = false), 0.001f)
        assertEquals(0f, MotionTokens.sheetScrimAlpha(1f, reduceMotion = true), 0.001f)
        assertEquals(MotionTokens.SHEET_SCRIM_ALPHA, MotionTokens.sheetScrimAlpha(1f, reduceMotion = false), 0.001f)
        assertEquals(1f, MotionTokens.sheetScale(0f, reduceMotion = false), 0.001f)
    }

    @Test
    fun swipeDismiss_tracksDistanceAndVelocity() {
        assertEquals(1f, MotionTokens.dismissBackdropAlpha(0f, 1000f), 0.001f)
        assertTrue(MotionTokens.dismissBackdropAlpha(450f, 1000f) < 0.4f)
        assertTrue(MotionTokens.shouldDismiss(200f, 0f, 1000f))
        assertFalse(MotionTokens.shouldDismiss(40f, 200f, 1000f))
        assertTrue(MotionTokens.shouldDismiss(10f, 1600f, 1000f))
    }

    @Test
    fun pillSquash_isNeutralWhenMotionIsReduced() {
        assertEquals(1f, MotionTokens.pillSquash(800f, reduceMotion = true), 0.001f)
        assertTrue(MotionTokens.pillSquash(800f, reduceMotion = false) > 1f)
        assertTrue(MotionTokens.pillSquash(-800f, reduceMotion = false) < 1f)
    }
}
