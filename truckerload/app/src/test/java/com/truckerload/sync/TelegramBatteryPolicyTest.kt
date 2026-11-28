package com.truckerload.sync

import com.truckerload.data.remote.TelegramBotBranding
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/**
 * Battery fixes for the Telegram bot: the in-process long-poll runs only in the foreground,
 * no 45 s self-chain while it runs, a two-minute grace, offline backoff, a daily cap on failed
 * profile-photo uploads, and logout cancels the background works. Background delivery stays:
 * the worker still long-polls and chains 15 s / 120 s after hand-off.
 */
class TelegramBatteryPolicyTest {

    @Test
    fun pollRetryDelay_backsOffAndCaps() {
        assertEquals(5_000L, TelegramSyncPolicy.pollRetryDelayMs(0))
        assertEquals(10_000L, TelegramSyncPolicy.pollRetryDelayMs(1))
        assertEquals(20_000L, TelegramSyncPolicy.pollRetryDelayMs(2))
        assertEquals(30_000L, TelegramSyncPolicy.pollRetryDelayMs(3))
        assertEquals(30_000L, TelegramSyncPolicy.pollRetryDelayMs(50))
    }

    @Test
    fun followUp_keepsTheTwoMinuteBackgroundDelivery() {
        assertEquals(120L, TelegramSyncWorker.followUpDelaySeconds(hadUpdates = false))
        assertEquals(15L, TelegramSyncWorker.followUpDelaySeconds(hadUpdates = true))
        assertEquals(15L, TelegramSyncWorker.WATCHDOG_INTERVAL_MIN)
    }

    @Test
    fun worker_keepsTheLongPoll() {
        val engine = readMain("sync/TelegramBotSyncEngine.kt")
        assertTrue(engine.contains("timeoutSeconds = 25"))
        assertFalse(engine.contains("timeoutSeconds = 0"))
    }

    @Test
    fun worker_doesNotChainWhileThePollerRuns() {
        val worker = readMain("sync/TelegramSyncWorker.kt")
        val doWork = worker.substringAfter("override suspend fun doWork")
        val pollerBranch = doWork.substringAfter("if (TelegramBotPoller.isRunning()) {").substringBefore("}")
        assertFalse(pollerBranch.contains("enqueueFollowUp"))
        assertTrue(pollerBranch.contains("return Result.success()"))
        val tail = doWork.substringAfter("?.let { return it }")
        assertTrue(tail.contains("if (!TelegramBotPoller.isRunning())"))
        assertTrue(tail.contains("enqueueFollowUp(applicationContext, hadUpdates = hadUpdates)"))
    }

    @Test
    fun poller_startsOnlyInTheForeground() {
        val src = readMain("sync/TelegramBotForegroundService.kt")
        val start = src.substringAfter("fun start(context: Context)").substringBefore("fun stop(")
        val gate = start.indexOf("if (!isProcessForeground()) return")
        assertTrue("start() must check the foreground", gate > 0)
        assertTrue(gate < start.indexOf("scope.launch"))
    }

    @Test
    fun pollLoop_checksTheNetworkBeforeEachPoll() {
        val src = readMain("sync/TelegramBotForegroundService.kt")
        val loop = src.substringAfter("private suspend fun pollLoop").substringBefore("private fun hasInternet")
        assertTrue(loop.indexOf("hasNetwork(app)") in 0 until loop.indexOf("pollOnce("))
        assertTrue(loop.contains("TelegramSyncPolicy.pollRetryDelayMs(retryAttempt++)"))
        assertFalse(loop.contains("delay(5_000)"))
    }

    @Test
    fun app_queuesTheFollowUpOnlyForTheHandOff() {
        val src = readMain("TruckerLoadApp.kt")
        val onStart = src.substringAfter("override fun onStart").substringBefore("override fun onStop")
        assertTrue(onStart.contains("TelegramSyncWorker.cancelFollowUp"))
        val onStop = src.substringAfter("override fun onStop").substringBefore("WidgetRefresh.flushForHomeScreen")
        assertTrue(onStop.contains("delaySeconds = TelegramBotPoller.BACKGROUND_GRACE_MS / 1000L"))
        assertTrue(onStop.contains("TelegramBotPoller.handOffToWorker"))
    }

    @Test
    fun logout_cancelsEveryTelegramWork() {
        assertEquals(
            setOf(
                TelegramSyncWorker.UNIQUE_ENSURE_SERVICE_WORK,
                TelegramSyncWorker.UNIQUE_FOLLOW_UP_WORK,
                TelegramSyncWorker.UNIQUE_WATCHDOG_WORK,
            ),
            TelegramSyncWorker.ALL_UNIQUE_WORK.toSet(),
        )
        val teardown = readMain("sync/SessionTeardown.kt")
        assertTrue(teardown.contains("TelegramSyncWorker.cancelAll(app)"))
    }

    private fun readMain(relativePath: String): String {
        val candidates = listOf(
            java.io.File("src/main/java/com/truckerload/$relativePath"),
            java.io.File("app/src/main/java/com/truckerload/$relativePath"),
            java.io.File("../app/src/main/java/com/truckerload/$relativePath"),
        )
        return candidates.firstOrNull(java.io.File::isFile)?.readText()
            ?: error("Source not found: $relativePath")
    }
}

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class TelegramBatteryRobolectricTest {

    private val defaultForeground = TelegramBotForegroundService.isProcessForeground

    @After
    fun restore() {
        TelegramBotForegroundService.isProcessForeground = defaultForeground
        TelegramBotForegroundService.stop(RuntimeEnvironment.getApplication())
    }

    @Test
    fun noActivityStarted_meansBackground() {
        assertFalse(TelegramBotForegroundService.isProcessForeground())
    }

    @Test
    fun backgroundStart_doesNotLaunchThePoller() {
        TelegramBotForegroundService.isProcessForeground = { false }
        TelegramBotForegroundService.start(RuntimeEnvironment.getApplication())
        assertFalse(TelegramBotForegroundService.isRunning())
    }

    @Test
    fun photoUpload_waitsADayAfterAFailure() {
        val prefs = RuntimeEnvironment.getApplication().getSharedPreferences("telegram_sync", 0)
        prefs.edit().clear().commit()
        val t0 = 1_700_000_000_000L
        assertTrue(TelegramBotBranding.isPhotoRetryAllowed(prefs, t0))
        prefs.edit().putLong(TelegramBotBranding.KEY_PHOTO_LAST_FAILURE_MS, t0).commit()
        assertFalse(TelegramBotBranding.isPhotoRetryAllowed(prefs, t0 + 5 * 60 * 1000L))
        assertFalse(
            TelegramBotBranding.isPhotoRetryAllowed(prefs, t0 + TelegramBotBranding.PHOTO_RETRY_COOLDOWN_MS - 1),
        )
        assertTrue(
            TelegramBotBranding.isPhotoRetryAllowed(prefs, t0 + TelegramBotBranding.PHOTO_RETRY_COOLDOWN_MS),
        )
        // A clock set back must not lock the upload out for good.
        assertTrue(TelegramBotBranding.isPhotoRetryAllowed(prefs, t0 - 1_000L))
    }
}
