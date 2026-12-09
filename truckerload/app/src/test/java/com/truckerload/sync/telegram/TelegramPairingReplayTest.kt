package com.truckerload.sync.telegram

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TelegramPairingReplayTest {

    @Test
    fun aFailedRowStaysInTheStashWithEverythingAfterIt() {
        val pending = mutableSetOf("1", "2", "3")
        val published = mutableListOf<Set<String>>()
        try {
            runBlocking {
                TelegramPairingReplay.drainReplay(
                    pending = pending,
                    updateIds = listOf(1L, 2L, 3L),
                    publish = { published += it },
                ) { index ->
                    if (index == 1) error("offline")
                }
            }
            throw AssertionError("expected the second row to fail")
        } catch (e: IllegalStateException) {
            assertEquals("offline", e.message)
        }
        assertEquals(setOf("2", "3"), pending)
        assertEquals(listOf(setOf("2", "3")), published)
        assertTrue(published.none { it.isEmpty() })
    }
}
