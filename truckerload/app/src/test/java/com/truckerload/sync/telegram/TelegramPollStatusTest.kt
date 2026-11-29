package com.truckerload.sync.telegram

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class TelegramPollStatusTest {

    private fun prefs() = ApplicationProvider.getApplicationContext<Context>()
        .getSharedPreferences("poll_status_test", Context.MODE_PRIVATE).also { it.edit().clear().commit() }

    @Test
    fun nothingRecorded_isZero() {
        assertEquals(0L, TelegramPollStatus.lastSuccessMs(prefs()))
    }

    @Test
    fun record_storesTheTime() {
        val prefs = prefs()
        TelegramPollStatus.record(prefs, 1_000_000L)
        assertEquals(1_000_000L, TelegramPollStatus.lastSuccessMs(prefs))
    }

    @Test
    fun record_withinHalfAMinute_doesNotRewrite() {
        val prefs = prefs()
        TelegramPollStatus.record(prefs, 1_000_000L)
        TelegramPollStatus.record(prefs, 1_000_000L + TelegramPollStatus.MIN_WRITE_INTERVAL_MS - 1)
        assertEquals(1_000_000L, TelegramPollStatus.lastSuccessMs(prefs))
        TelegramPollStatus.record(prefs, 1_000_000L + TelegramPollStatus.MIN_WRITE_INTERVAL_MS)
        assertEquals(1_000_000L + TelegramPollStatus.MIN_WRITE_INTERVAL_MS, TelegramPollStatus.lastSuccessMs(prefs))
    }

    @Test
    fun record_clockMovedBack_overwrites() {
        val prefs = prefs()
        TelegramPollStatus.record(prefs, 5_000_000L)
        TelegramPollStatus.record(prefs, 1_000_000L)
        assertEquals(1_000_000L, TelegramPollStatus.lastSuccessMs(prefs))
    }
}
