package com.truckerload.presentation.screens.home

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class HomeBotStatusTest {

    @Test
    fun withoutPremium_theDotIsNeverLit() {
        val status = HomeBotStatus(ApplicationProvider.getApplicationContext<Application>())
        status.premiumUnlocked = { false }
        assertEquals(HomeBotStatus.State.INACTIVE, runBlocking { status.check() })
    }

    @Test
    fun withPremiumAndNoKey_isNotConfigured() {
        val status = HomeBotStatus(ApplicationProvider.getApplicationContext<Application>())
        status.premiumUnlocked = { true }
        assertEquals(HomeBotStatus.State.NOT_CONFIGURED, runBlocking { status.check() })
    }
}
