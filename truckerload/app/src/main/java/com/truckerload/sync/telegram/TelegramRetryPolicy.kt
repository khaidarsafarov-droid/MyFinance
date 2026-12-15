package com.truckerload.sync.telegram

/**
 * Retry rules for Telegram Bot API calls.
 * - 429: wait the server's retry_after (seconds), capped so a poll never sleeps for hours.
 * - 5xx / network errors: exponential backoff (1 s, 2 s, 4 s...).
 * - Other 4xx (400, 401, 403): do not retry.
 */
object TelegramRetryPolicy {
    const val MAX_SEND_ATTEMPTS = 4
    private const val MAX_RETRY_AFTER_SECONDS = 60L
    private const val MAX_POLL_RETRY_AFTER_SECONDS = 15L * 60L
    private const val BASE_BACKOFF_MS = 1_000L
    private const val MS_PER_SECOND = 1_000L
    private const val MAX_BACKOFF_SHIFT = 5
    private const val HTTP_TOO_MANY_REQUESTS = 429
    private const val HTTP_UNAUTHORIZED = 401
    private const val HTTP_SERVER_ERROR_MIN = 500
    private const val HTTP_SERVER_ERROR_MAX = 599
    private const val POISON_BACKOFF_FIRST_MS = 5_000L
    private const val POISON_BACKOFF_SECOND_MS = 15_000L

    private val HTTP_CODE = Regex("""(?:failed:|error:)\s*(\d{3})""")
    private val RETRY_AFTER = Regex(""""retry_after"\s*:\s*(\d+)""")

    /** HTTP status from a TelegramApi failure message, or null for network errors. */
    fun httpCode(message: String?): Int? = message?.let { HTTP_CODE.find(it)?.groupValues?.get(1)?.toIntOrNull() }

    fun retryAfterSeconds(message: String?): Long? = message?.let {
        RETRY_AFTER.find(it)?.groupValues?.get(1)?.toLongOrNull()
    }

    fun isUnauthorized(message: String?): Boolean = httpCode(message) == HTTP_UNAUTHORIZED

    fun isRetryable(message: String?): Boolean {
        val code = httpCode(message) ?: return true
        return code == HTTP_TOO_MANY_REQUESTS || code in HTTP_SERVER_ERROR_MIN..HTTP_SERVER_ERROR_MAX
    }

    /** Delay before the next attempt after a failed one (attempt is 1-based). */
    fun delayMs(attempt: Int, message: String?): Long {
        if (httpCode(message) == HTTP_TOO_MANY_REQUESTS) {
            val after = retryAfterSeconds(message) ?: 1L
            return after.coerceIn(1L, MAX_RETRY_AFTER_SECONDS) * MS_PER_SECOND
        }
        val shift = (attempt - 1).coerceIn(0, MAX_BACKOFF_SHIFT)
        return BASE_BACKOFF_MS shl shift
    }

    /** Delay before the next poll after getUpdates failed; honors retry_after on 429. */
    fun pollFailureDelaySeconds(message: String?, defaultSeconds: Long): Long {
        if (httpCode(message) == HTTP_TOO_MANY_REQUESTS) {
            return (retryAfterSeconds(message) ?: defaultSeconds).coerceIn(1L, MAX_POLL_RETRY_AFTER_SECONDS)
        }
        return defaultSeconds
    }

    fun isRateLimited(message: String?): Boolean = httpCode(message) == HTTP_TOO_MANY_REQUESTS

    /** Poison-message backoff before the next handling attempt: 5 s before try 2, 15 s before try 3. */
    fun poisonBackoffMs(failedAttempt: Int): Long = when (failedAttempt) {
        1 -> POISON_BACKOFF_FIRST_MS
        2 -> POISON_BACKOFF_SECOND_MS
        else -> 0L
    }
}
