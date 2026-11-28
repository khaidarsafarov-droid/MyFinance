package com.truckerload.sync

import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Guards the background crash loop seen on 1.6.4: an update that threw an exception outside
 * the reported subset (for example a NullPointerException from a parser) escaped the poller's
 * coroutine scope and killed the process. The offset never advanced, so every background
 * restart (WorkManager follow-up, watchdog, widget, app start) crashed on the same message.
 */
class TelegramPoisonCrashGuardTest {

    @Test
    fun engineCountsTheAttemptBeforeHandlingAndCatchesAnyException() {
        val engine = readMainSource("com/truckerload/sync/TelegramBotSyncEngine.kt")
        val process = engine.substringAfter("private suspend fun processUpdate(")
        val attempt = process.indexOf("val attempt = recordAttempt(")
        val handle = process.indexOf("tryUpdate(batch, update, attempt, handle)")
        assertTrue("attempt must be recorded", attempt > 0)
        assertTrue("attempt must be recorded before handling", attempt < handle)
        assertTrue(engine.contains("processUpdate(batch, update) {"))
        assertTrue(engine.contains("prefs.edit(commit = true) { putInt(key, next) }"))
        assertTrue(engine.contains("attempt > MAX_POISON_RETRIES"))
        assertTrue(engine.contains("catch (e: CancellationException)"))
        assertTrue(engine.contains("catch (e: Exception)"))
        assertTrue(engine.contains("catch (e: StackOverflowError)"))
    }

    @Test
    fun pollerScopeCannotCrashTheProcess() {
        val poller = readMainSource("com/truckerload/sync/TelegramBotForegroundService.kt")
        assertTrue(poller.contains("CoroutineExceptionHandler"))
        assertTrue(poller.contains("catch (e: Exception)"))
        assertTrue(!poller.contains("runReportedSuspending"))
    }

    @Test
    fun appStartupScopeLogsInsteadOfCrashing() {
        val app = readMainSource("com/truckerload/TruckerLoadApp.kt")
        assertTrue(app.contains("SupervisorJob() + Dispatchers.Main + CoroutineExceptionHandler"))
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
