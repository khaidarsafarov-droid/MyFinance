package com.truckerload.sync.telegram

import kotlinx.coroutines.delay

/**
 * Retries an outgoing Telegram call (sendMessage / sendDocument) with backoff, honoring
 * retry_after on HTTP 429. A 401 marks the token as rejected so Settings shows the error state.
 */
object TelegramSendRetry {
    @Suppress("MaxLineLength")
    suspend fun <T> run(token: String, sleep: suspend (Long) -> Unit = { delay(it) }, call: suspend () -> Result<T>): Result<T> {
        var attempt = 1
        var result = call()
        while (true) {
            val error = result.exceptionOrNull()
            val message = error?.message
            val retry = error != null &&
                !TelegramRetryPolicy.isUnauthorized(message) &&
                attempt < TelegramRetryPolicy.MAX_SEND_ATTEMPTS &&
                TelegramRetryPolicy.isRetryable(message)
            if (error != null && TelegramRetryPolicy.isUnauthorized(message)) {
                TelegramTokenHealth.reportUnauthorized(token)
            }
            if (!retry) break
            val wait = TelegramRetryPolicy.delayMs(attempt, message)
            sleep(wait)
            attempt++
            result = call()
        }
        return result
    }
}
