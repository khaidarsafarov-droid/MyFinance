package com.truckerload.sync

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Stage 1 background-crash fixes: follow-up poll cadence, receivers that do not block
 * inside goAsync(), Keystore lock handled as a retry, and scopes that log instead of crash.
 */
class BackgroundStabilityGuardsTest {

    @Test
    fun followUpDelay_isAdaptive() {
        assertEquals(15L, TelegramSyncWorker.followUpDelaySeconds(pollerRunning = false, hadUpdates = true))
        assertEquals(120L, TelegramSyncWorker.followUpDelaySeconds(pollerRunning = false, hadUpdates = false))
        assertEquals(45L, TelegramSyncWorker.followUpDelaySeconds(pollerRunning = true, hadUpdates = true))
    }

    @Test
    fun followUp_keepsOnePendingRun() {
        val worker = readMainSource("com/truckerload/sync/TelegramSyncWorker.kt")
        val followUp = worker.substringAfter("fun enqueueFollowUp(").substringBefore("override suspend fun doWork")
        assertTrue(followUp.contains("ExistingWorkPolicy.REPLACE"))
        assertFalse(followUp.contains("APPEND_OR_REPLACE"))
        assertTrue(worker.contains("enqueueFollowUp(applicationContext, hadUpdates = hadUpdates)"))
    }

    @Test
    fun keystoreLock_retriesTheWorkerInsteadOfFailing() {
        val worker = readMainSource("com/truckerload/sync/TelegramSyncWorker.kt")
        assertTrue(worker.contains("KeystoreLock.isLockFailure(error)"))
        assertTrue(worker.contains("KeystoreLock.isLockFailure(e)"))
        assertTrue(worker.contains("Result.retry()"))
    }

    @Test
    fun telegramReceivers_doNotWaitForTheJournal() {
        val boot = readMainSource("com/truckerload/sync/TelegramBootReceiver.kt")
        assertFalse(boot.contains("awaitReadyBlockingOrFalse"))
        assertTrue(boot.contains("TelegramSyncWorker.enqueueEnsureService(appContext)"))
        assertTrue(boot.contains("LoadAlarmScheduler.rescheduleAll(appContext)"))
        val restart = readMainSource("com/truckerload/sync/TelegramServiceRestartReceiver.kt")
        assertFalse(restart.contains("awaitReadyBlockingOrFalse"))
        assertFalse(restart.contains("= goAsync()"))
        assertTrue(restart.contains("enqueueEnsureService(context.applicationContext, replace = true)"))
    }

    @Test
    fun maintenanceReceiver_waitsAtMostFiveSeconds() {
        val coordinator = readMainSource("com/truckerload/sync/MaintenanceReminderCoordinator.kt")
        assertTrue(coordinator.contains("RECEIVER_DB_WAIT_MS = 5_000L"))
        assertTrue(coordinator.contains("awaitReadyBlockingOrFalse(dbWaitMs)"))
        for (handler in listOf("private fun onClockOrBoot(", "private fun onFire(", "private fun onAction(")) {
            val body = coordinator.substringAfter(handler).substringBefore("\n    private fun ")
            assertTrue("$handler must use the bounded receiver sync", body.contains("syncFromReceiver(app)"))
            assertFalse("$handler must not use the 30 s sync", body.contains("syncBlocking(app)"))
        }
    }

    @Test
    fun backupAndBillingScopes_logInsteadOfCrashing() {
        val backup = readMainSource("com/truckerload/utils/BackupService.kt")
        assertTrue(backup.contains("SupervisorJob() + Dispatchers.IO + CoroutineExceptionHandler"))
        val billing = readMainSource("com/truckerload/data/premium/BillingManager.kt")
        assertTrue(billing.contains("SupervisorJob() + Dispatchers.IO + CoroutineExceptionHandler"))
    }

    private fun readMainSource(path: String): String {
        val candidates = listOf(
            java.io.File("src/main/java/$path"),
            java.io.File("app/src/main/java/$path"),
            java.io.File("truckerload/app/src/main/java/$path"),
        )
        return candidates.firstOrNull(java.io.File::isFile)?.readText()
            ?: error("Missing source $path")
    }
}
