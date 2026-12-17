package com.truckerload.presentation.auth

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BiometricSessionRelockTest {

    @After
    fun reset() {
        BiometricSession.unlockedThisProcess = false
    }

    @Test
    fun shortTripToPicker_staysUnlocked() {
        BiometricSession.unlockedThisProcess = true
        BiometricSession.onBackground(1_000L)
        BiometricSession.onForeground(1_000L + 60_000L)
        assertTrue(BiometricSession.unlockedThisProcess)
    }

    @Test
    fun twoMinutesInBackground_relocks() {
        BiometricSession.unlockedThisProcess = true
        val before = BiometricSession.relocks.value
        BiometricSession.onBackground(1_000L)
        BiometricSession.onForeground(1_000L + BiometricSession.RELOCK_GRACE_MILLIS)
        assertFalse(BiometricSession.unlockedThisProcess)
        assertEquals(before + 1, BiometricSession.relocks.value)
    }

    @Test
    fun firstStartWithoutBackground_doesNotRelock() {
        assertFalse(BiometricSession.shouldRelock(0L, 10_000_000L))
    }
}
