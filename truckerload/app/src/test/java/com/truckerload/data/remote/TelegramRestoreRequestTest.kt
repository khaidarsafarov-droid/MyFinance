package com.truckerload.data.remote

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TelegramRestoreRequestTest {

    @Test
    fun slashCommandsAreRestoreRequests() {
        assertTrue(TelegramBotFeatures.isRestoreRequest("/restore"))
        assertTrue(TelegramBotFeatures.isRestoreRequest("/восстановить"))
        assertTrue(TelegramBotFeatures.isRestoreRequest("  /restore@TruckoRigBot  "))
    }

    @Test
    fun shortWholeMessageRequestsAreAccepted() {
        assertTrue(TelegramBotFeatures.isRestoreRequest("restore"))
        assertTrue(TelegramBotFeatures.isRestoreRequest("Please restore"))
        assertTrue(TelegramBotFeatures.isRestoreRequest("восстанови данные"))
        assertTrue(TelegramBotFeatures.isRestoreRequest("востонави данные"))
    }

    @Test
    fun rateConfirmationWithRestoreSubstringIsIgnored() {
        val cons = "Rate confirmation restored load ATL to DAL at \$2500. Pay on delivery."
        assertFalse(TelegramBotFeatures.isRestoreRequest(cons))
        assertFalse(TelegramBotFeatures.isRestoreRequest("load restored yesterday, please add it"))
        assertFalse(
            TelegramBotFeatures.isRestoreRequest("restore this\nsecond line of a long rate confirmation"),
        )
    }
}
