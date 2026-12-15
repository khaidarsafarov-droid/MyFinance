package com.truckerload.sync.telegram

import android.util.Log
import com.truckerload.utils.LogRedactor
import kotlinx.coroutines.delay

/**
 * Retries an outgoing Telegram call (sendMessage / sendDocument) with backoff, honoring
 * retry_after on HTTP 429. A 401 marks the token as rejected so Settings shows the error state.
 */
object TelegramSendRetry {
    private const val TAG = "TelegramBotSync"

    suspend fun <T> run(
        token: String,
        sleep: suspend (Long) -> Unit = { delay(it) },
        call: suspend () -> Result<T>,
    ): Result<T> {
        var attempt = 1
        while (true) {
            val result = call()
            val error = result.exceptionOrNull() ?: return result
            val message = error.message
            if (TelegramRetryPolicy.isUnauthorized(message)) {
                TelegramTokenHealth.reportUnauthorized(token)
                return result
            }
            val canRetry = attempt < TelegramRetryPolicy.MAX_SEND_ATTEMPTS && TelegramRetryPolicy.isRetryable(message)
            if (!canRetry) {
                Log.e(TAG, "send failed after $attempt attempt(s): ${LogRedactor.redact(message)}")
                return result
            }
            val wait = TelegramRetryPolicy.delayMs(attempt, message)
            Log.w(TAG, "send failed (attempt $attempt), retrying in ${wait}ms")
            sleep(wait)
            attempt++
        }
    }
}
