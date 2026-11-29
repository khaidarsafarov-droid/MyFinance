package com.truckerload.presentation.screens.settings

import com.truckerload.R
import org.junit.Assert.assertEquals
import org.junit.Test

class TelegramRowStatusTest {

    @Test
    fun lockedRowSaysPremiumEvenWithStoredKey() {
        assertEquals(R.string.settings_row_telegram_locked, TelegramRowStatus.subtitleRes(false, hasToken = true, chatLinked = true))
        assertEquals(R.string.settings_row_telegram_locked, TelegramRowStatus.subtitleRes(false, hasToken = false, chatLinked = false))
    }

    @Test
    fun unlockedRowFollowsSetupProgress() {
        assertEquals(
            R.string.settings_telegram_status_not_connected,
            TelegramRowStatus.subtitleRes(true, hasToken = false, chatLinked = false),
        )
        assertEquals(R.string.settings_row_telegram_waiting, TelegramRowStatus.subtitleRes(true, hasToken = true, chatLinked = false))
        assertEquals(R.string.settings_row_telegram_connected, TelegramRowStatus.subtitleRes(true, hasToken = true, chatLinked = true))
    }
}
