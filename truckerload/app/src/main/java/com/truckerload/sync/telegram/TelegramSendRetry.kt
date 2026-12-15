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
            } else if (error != null && !retry) {
                Log.e(TAG, "send failed after $attempt attempt(s): ${LogRedactor.redact(message)}")
            }
            if (!retry) break
            val wait = TelegramRetryPolicy.delayMs(attempt, message)
            Log.w(TAG, "send failed (attempt $attempt), retrying in ${wait}ms")
            sleep(wait)
            attempt++
            result = call()
        }
        return result
    }
}
