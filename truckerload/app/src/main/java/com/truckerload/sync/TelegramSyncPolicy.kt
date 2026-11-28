package com.truckerload.sync

/**
 * Pure reconnect / backoff policy for Telegram long-poll.
 */
object TelegramSyncPolicy {
    const val DEFAULT_MAX_ATTEMPTS = 5
    const val DEFAULT_BASE_DELAY_MS = 1_000L
    const val DEFAULT_MAX_DELAY_MS = 30_000L

    fun backoffDelayMs(attemptIndex: Int, baseDelayMs: Long = DEFAULT_BASE_DELAY_MS): Long {
        val exp = baseDelayMs * (1L shl attemptIndex.coerceIn(0, 8))
        return exp.coerceAtMost(DEFAULT_MAX_DELAY_MS)
    }

    /** First retry delay of the in-process poll after an error or with no network. */
    const val POLL_RETRY_BASE_DELAY_MS = 5_000L

    /** In-process poll retry: 5 s, 10 s, 20 s, then 30 s until a poll succeeds. */
    fun pollRetryDelayMs(attemptIndex: Int): Long = backoffDelayMs(attemptIndex, POLL_RETRY_BASE_DELAY_MS)

    fun isRetryable(errorMessage: String?): Boolean {
        val m = errorMessage.orEmpty().lowercase()
        if (m.contains("401") || m.contains("unauthorized") || m.contains("token")) return false
        return m.contains("timeout") ||
            m.contains("connection") ||
            m.contains("unable to resolve") ||
            m.contains("503") ||
            m.contains("502") ||
            m.contains("429") ||
            m.contains("failed") ||
            m.contains("reset")
    }

    fun shouldResetOffset(conflictDetected: Boolean, unauthorized: Boolean): Boolean =
        conflictDetected && !unauthorized

    /**
     * The background watchdog is wanted unless there is no bot token or Play said there is
     * no Premium. Null [hasToken] (token key still locked) keeps it so loads are not missed.
     */
    fun watchdogWanted(hasToken: Boolean?, premiumLocked: Boolean): Boolean = hasToken != false && !premiumLocked
}
