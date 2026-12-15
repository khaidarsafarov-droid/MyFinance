package com.truckerload.sync.telegram

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TelegramRetryPolicyTest {
    private val err429 = "Telegram API error: 429 {\"ok\":false,\"error_code\":429,\"parameters\":{\"retry_after\":7}}"

    @Test
    fun parsesHttpCodeAndRetryAfter() {
        assertEquals(429, TelegramRetryPolicy.httpCode(err429))
        assertEquals(7L, TelegramRetryPolicy.retryAfterSeconds(err429))
        assertEquals(401, TelegramRetryPolicy.httpCode("getUpdates failed: 401 Unauthorized"))
        assertEquals(null, TelegramRetryPolicy.httpCode("Unable to resolve host api.telegram.org"))
    }

    @Test
    fun honors429RetryAfterAndBacksOffOtherwise() {
        assertEquals(7_000L, TelegramRetryPolicy.delayMs(1, err429))
        assertEquals(1_000L, TelegramRetryPolicy.delayMs(1, "Telegram API error: 429 {}"))
        assertEquals(1_000L, TelegramRetryPolicy.delayMs(1, "Telegram API error: 502 bad gateway"))
        assertEquals(2_000L, TelegramRetryPolicy.delayMs(2, null))
        assertEquals(4_000L, TelegramRetryPolicy.delayMs(3, null))
        assertEquals(60_000L, TelegramRetryPolicy.delayMs(1, "Telegram API error: 429 {\"retry_after\":3600}"))
    }

    @Test
    fun doesNotRetryClientErrors() {
        assertFalse(TelegramRetryPolicy.isRetryable("Telegram API error: 400 Bad Request"))
        assertFalse(TelegramRetryPolicy.isRetryable("Telegram API error: 403 Forbidden"))
        assertFalse(TelegramRetryPolicy.isRetryable(err429.replace("429", "401")))
        assertTrue(TelegramRetryPolicy.isRetryable(err429))
        assertTrue(TelegramRetryPolicy.isRetryable("timeout"))
    }

    @Test
    fun pollDelayHonorsRetryAfter() {
        assertEquals(7L, TelegramRetryPolicy.pollFailureDelaySeconds(err429, 30L))
        assertEquals(30L, TelegramRetryPolicy.pollFailureDelaySeconds("getUpdates failed: 500", 30L))
        assertEquals(45L, TelegramRetryPolicy.pollFailureDelaySeconds("getUpdates failed: 409 Conflict", 45L))
    }

    @Test
    fun detectsUnauthorized() {
        assertTrue(TelegramRetryPolicy.isUnauthorized("Telegram API error: 401 Unauthorized"))
        assertFalse(TelegramRetryPolicy.isUnauthorized("Telegram API error: 400 chat 401 not found"))
    }

    @Test
    fun poisonBackoffIsFiveThenFifteenSeconds() {
        assertEquals(5_000L, TelegramRetryPolicy.poisonBackoffMs(1))
        assertEquals(15_000L, TelegramRetryPolicy.poisonBackoffMs(2))
    }

    @Test
    fun sendRetrySucceedsAfterTransientFailures() = runBlocking {
        var calls = 0
        val waits = mutableListOf<Long>()
        val result = TelegramSendRetry.run("t", sleep = { waits += it }) {
            calls++
            if (calls < 3) Result.failure(RuntimeException(err429)) else Result.success(42L)
        }
        assertEquals(42L, result.getOrNull())
        assertEquals(3, calls)
        assertEquals(listOf(7_000L, 7_000L), waits)
    }

    @Test
    fun sendRetryGivesUpAfterMaxAttempts() = runBlocking {
        var calls = 0
        val result = TelegramSendRetry.run("t", sleep = { }) {
            calls++
            Result.failure<Long>(RuntimeException("Telegram API error: 503"))
        }
        assertTrue(result.isFailure)
        assertEquals(TelegramRetryPolicy.MAX_SEND_ATTEMPTS, calls)
    }

    @Test
    fun sendRetryStopsOnBadRequest() = runBlocking {
        var calls = 0
        val result = TelegramSendRetry.run("t", sleep = { }) {
            calls++
            Result.failure<Long>(RuntimeException("Telegram API error: 400 Bad Request"))
        }
        assertTrue(result.isFailure)
        assertEquals(1, calls)
    }

    @Test
    fun sendRetryDoesNotRetryUnauthorized() = runBlocking {
        var calls = 0
        val result = TelegramSendRetry.run("", sleep = { }) {
            calls++
            Result.failure<Long>(RuntimeException("Telegram API error: 401 Unauthorized"))
        }
        assertTrue(result.isFailure)
        assertEquals(1, calls)
    }
}
