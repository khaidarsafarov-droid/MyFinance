package com.truckerload.widget

import com.truckerload.domain.premium.PremiumPolicy
import com.truckerload.sync.TelegramSyncPolicy
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/**
 * Battery fixes for startup and the widget: a background wake skips UI-only work, the
 * Telegram watchdog runs only for a token with Premium, retired cloud work is cancelled once,
 * billing asks Play only when its answer is old, and the widget refreshes hourly, only while
 * pinned, without redrawing unchanged stats. Journal writes still repaint the widget at once.
 */
class StartupWidgetBatteryTest {

    @Test
    fun widgetRepaint_skipsOnlyUnchangedNonForcedRefresh() {
        val stats = WidgetStats(loadsCount = 3, netProfit = 1200.0, updatedAtMillis = 10L)
        val fp = WidgetRefresh.renderFingerprint(stats)
        assertEquals(fp, WidgetRefresh.renderFingerprint(stats.copy()))
        assertEquals(fp, WidgetRefresh.renderFingerprint(stats.copy(updatedAtMillis = 99L)))
        assertNotEquals(fp, WidgetRefresh.renderFingerprint(stats.copy(loadsCount = 4)))
        assertFalse(WidgetRefresh.shouldRepaint(force = false, lastPainted = fp, fingerprint = fp))
        assertTrue(WidgetRefresh.shouldRepaint(force = true, lastPainted = fp, fingerprint = fp))
        assertTrue(WidgetRefresh.shouldRepaint(force = false, lastPainted = null, fingerprint = fp))
        assertTrue(WidgetRefresh.shouldRepaint(force = false, lastPainted = fp, fingerprint = fp + 1))
    }

    @Test
    fun leavingTheApp_paintsOncePerLeave() {
        assertTrue(WidgetRefresh.shouldFlush(nowMs = 10_000L, lastFlushMs = 0L))
        assertFalse(WidgetRefresh.shouldFlush(nowMs = 10_500L, lastFlushMs = 10_000L))
        assertTrue(WidgetRefresh.shouldFlush(nowMs = 12_000L, lastFlushMs = 10_000L))
        // Clock set back: never stuck.
        assertTrue(WidgetRefresh.shouldFlush(nowMs = 5_000L, lastFlushMs = 10_000L))
        val src = readMain("widget/WidgetRefresh.kt")
        val flush = src.substringAfter("fun flushForHomeScreen")
        assertTrue(flush.contains("paintCached(appContext)"))
        assertTrue(flush.contains("refreshAndUpdateAsync(appContext, force = false)"))
    }

    @Test
    fun journalWritesAndSettings_stillForceTheRepaint() {
        val refresh = readMain("widget/WidgetRefresh.kt")
        assertTrue(refresh.contains("suspend fun refreshAndUpdate(context: Context, force: Boolean = true)"))
        assertTrue(refresh.contains("fun refreshAndUpdateAsync(context: Context, force: Boolean = true)"))
        val updater = readMain("widget/WidgetDataUpdater.kt")
        assertTrue(updater.contains("WidgetRefresh.refreshAndUpdateAsync(context.applicationContext)"))
        val effects = readMain("sync/AppJournalWriteEffects.kt")
        assertTrue(effects.contains("WidgetDataUpdater.updateWidgetData(app)"))
    }

    @Test
    fun widgetWorker_isHourlyAndOnlyWhilePinned() {
        assertEquals(60L, WidgetUpdateWorker.REFRESH_INTERVAL_MINUTES)
        val src = readMain("widget/WidgetUpdateWorker.kt")
        assertTrue(src.contains("ExistingPeriodicWorkPolicy.UPDATE"))
        assertTrue(src.contains("OneUiSquareGlanceReceiver::class.java"))
        assertTrue(src.contains("OneUiWideGlanceReceiver::class.java"))
        assertTrue(src.contains("WidgetRefresh.refreshAndUpdate(applicationContext, force = false)"))
        assertTrue(src.contains("setRequiresBatteryNotLow(true)"))
        val app = readMain("TruckerLoadApp.kt")
        assertFalse(app.contains("WidgetUpdateWorker.schedule(this)"))
        assertTrue(app.contains("WidgetUpdateWorker.syncScheduling(this)"))
        val onStop = app.substringAfter("override fun onStop").substringBefore("MaintenanceReminderCoordinator")
        assertTrue(onStop.contains("WidgetUpdateWorker.syncScheduling"))
    }

    @Test
    fun telegramWatchdog_onlyForTokenWithPremium() {
        assertTrue(TelegramSyncPolicy.watchdogWanted(hasToken = true, premiumLocked = false))
        assertFalse(TelegramSyncPolicy.watchdogWanted(hasToken = false, premiumLocked = false))
        assertFalse(TelegramSyncPolicy.watchdogWanted(hasToken = true, premiumLocked = true))
        // Token key still locked after a reboot: keep the watchdog so loads are not missed.
        assertTrue(TelegramSyncPolicy.watchdogWanted(hasToken = null, premiumLocked = false))
        val app = readMain("TruckerLoadApp.kt")
        assertFalse(app.contains("scheduleTelegramWatchdog()"))
        assertTrue(app.contains("TelegramSyncWorker.syncWatchdog(this@TruckerLoadApp, wanted)"))
        assertTrue(app.contains("isSubscribed.collect { syncTelegramWatchdog() }"))
    }

    @Test
    fun billing_asksPlayOnlyWhenTheAnswerIsOld() {
        val hour = 60L * 60L * 1000L
        val now = 100L * hour
        val fg = PremiumPolicy.FOREGROUND_REFRESH_AGE_MS
        val minute = 60L * 1000L
        assertTrue(PremiumPolicy.shouldRefresh(now, lastCheckAtMs = 0L, lastAttemptAtMs = 0L, minAgeMs = fg))
        // Resume right after a Play answer: no second query.
        assertFalse(PremiumPolicy.shouldRefresh(now, now - minute, 0L, fg))
        // Resume a bit later: Play is asked again so refunds and expiries are seen quickly.
        assertTrue(PremiumPolicy.shouldRefresh(now, now - 10 * minute, 0L, fg))
        assertTrue(PremiumPolicy.shouldRefresh(now, now - 7 * hour, 0L, fg))
        // Process start and onStart in the same minute: one request.
        assertFalse(PremiumPolicy.shouldRefresh(now, now - 7 * hour, now - 1_000L, fg))
        assertTrue(PremiumPolicy.shouldRefresh(now, now + hour, 0L, fg))
        assertTrue(PremiumPolicy.BACKGROUND_REFRESH_AGE_MS < PremiumPolicy.SUBSCRIPTION_CACHE_TTL_MS)
        val app = readMain("TruckerLoadApp.kt")
        val unlock = app.substringAfter("fun startAfterUnlock()").substringBefore("override fun onStart")
        assertFalse(unlock.contains(".refresh()"))
        val onStart = app.substringAfter("override fun onStart").substringBefore("override fun onStop")
        assertTrue(onStart.contains("PremiumAccess.get(this@TruckerLoadApp).refreshIfStale()"))
        val access = readMain("data/premium/PremiumAccess.kt")
        assertFalse(access.contains("billing.start()"))
    }

    @Test
    fun backgroundWake_skipsUiOnlyWork() {
        val frame = readMain("presentation/startup/AfterFirstFrame.kt")
        assertFalse(frame.contains("postDelayed"))
        assertTrue(frame.contains("onActivityResumed"))
        val app = readMain("TruckerLoadApp.kt")
        assertTrue(app.contains("private fun cancelRetiredCloudWorkOnce()"))
        assertTrue(app.contains("KEY_RETIRED_CLOUD_WORK_CANCELLED, true"))
        assertFalse(app.contains("cancelRetiredCloudWork()\n"))
        val backup = readMain("utils/BackupService.kt")
        val restore = backup.substringAfter("fun restoreLatestCompanionBackupIfEmpty").substringBefore("Auto-restore")
        assertTrue(restore.contains("countLoads() > 0"))
        assertFalse(restore.contains("getAllLoadsOnce"))
        assertTrue(readMain("data/local/dao/LoadDao.kt").contains("SELECT COUNT(*) FROM loads"))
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
class StartupWidgetBatteryRobolectricTest {

    @Test
    fun noWidgetOnTheHomeScreen_meansNoPeriodicRefresh() {
        assertEquals(false, WidgetUpdateWorker.hasPinnedWidgets(RuntimeEnvironment.getApplication()))
    }
}
