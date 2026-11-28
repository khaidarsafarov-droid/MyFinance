package com.truckerload.data.preferences

import android.util.Log
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/**
 * Bounded wait for [AuthStore]'s cold start on a background thread. A stuck cold start
 * must not hang a worker or receiver thread forever; after [TIMEOUT_MS] the user is
 * reported as unknown (null), the same answer the main thread gets.
 */
internal object AuthSessionWait {
    const val TIMEOUT_MS = 8_000L
    private const val TAG = "AuthStore"

    /** Test-only bound. Null uses [TIMEOUT_MS]. */
    @Volatile var timeoutOverrideForTests: Long? = null

    fun await(latch: CountDownLatch): Boolean {
        val waitMs = timeoutOverrideForTests ?: TIMEOUT_MS
        val ready = try {
            latch.await(waitMs, TimeUnit.MILLISECONDS)
        } catch (_: InterruptedException) {
            Thread.currentThread().interrupt()
            false
        }
        if (!ready) Log.w(TAG, "Session not known after ${waitMs}ms; treating user as unknown")
        return ready
    }
}
