package com.truckerload.sync

import android.content.Context
import android.util.Log
import androidx.hilt.work.HiltWorker
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.truckerload.data.local.KeystoreLock
import com.truckerload.data.preferences.AuthStore
import com.truckerload.data.preferences.TelegramTokenStore
import com.truckerload.data.remote.TelegramBotBranding
import com.truckerload.utils.LogRedactor
import com.truckerload.utils.runReportedSuspending
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import java.util.concurrent.TimeUnit

/**
 * Background Telegram poll via WorkManager.
 * One long-poll per run, then the next run is queued so texts and files still
 * arrive after the app leaves the screen or is closed. Skips the network call, and
 * does not chain another run, while the in-process poller holds the connection.
 */
@HiltWorker
class TelegramSyncWorker @AssistedInject constructor(
    @Assisted context: Context,
    @Assisted params: WorkerParameters,
    private val authStore: AuthStore,
) : CoroutineWorker(context, params) {

    companion object {
        const val UNIQUE_ENSURE_SERVICE_WORK = "telegram_sync_ensure_service"
        const val UNIQUE_FOLLOW_UP_WORK = "telegram_sync_followup"
        const val UNIQUE_WATCHDOG_WORK = "telegram_bot_watchdog"
        const val PREFS_NAME = "telegram_sync"
        const val KEY_LAST_OFFSET = "last_update_offset"
        const val KEY_MANUAL_RESTORE_PREFIX = "manual_restore_mode_"
        const val KEY_MANUAL_RESTORE_COUNT_PREFIX = "manual_restore_count_"
        const val KEY_MANUAL_RESTORE_LAST_ACTIVITY_PREFIX = "manual_restore_last_activity_"
        const val KEY_IMPORT_MODE_PREFIX = "import_mode_"
        const val KEY_IMPORT_LAST_ACTIVITY_PREFIX = "import_last_activity_"
        const val KEY_IMPORT_FILES_PREFIX = "import_files_"
        const val MANUAL_RESTORE_TIMEOUT_MS = 5 * 60 * 1000L
        const val MAX_FILE_SIZE_BYTES = 20 * 1024 * 1024

        fun enqueueEnsureService(context: Context, replace: Boolean = false) {
            val constraints = Constraints.Builder()
                .setRequiredNetworkType(NetworkType.CONNECTED)
                .build()
            val request = OneTimeWorkRequestBuilder<TelegramSyncWorker>()
                .setConstraints(constraints)
                .build()
            WorkManager.getInstance(context.applicationContext).enqueueUniqueWork(
                UNIQUE_ENSURE_SERVICE_WORK,
                if (replace) ExistingWorkPolicy.REPLACE else ExistingWorkPolicy.KEEP,
                request,
            )
        }

        /** Next poll soon after a run that received updates; a driver often sends several in a row. */
        const val FOLLOW_UP_ACTIVE_DELAY_SEC = 15L

        /** Next poll after a quiet run. The 15-minute watchdog still covers a missed run. */
        const val FOLLOW_UP_IDLE_DELAY_SEC = 120L

        /** Watchdog: catches a missed follow-up (process killed, chain dropped). */
        const val WATCHDOG_INTERVAL_MIN = 15L

        internal fun followUpDelaySeconds(hadUpdates: Boolean): Long =
            if (hadUpdates) FOLLOW_UP_ACTIVE_DELAY_SEC else FOLLOW_UP_IDLE_DELAY_SEC

        /**
         * Queue the next background poll. REPLACE keeps exactly one pending follow-up; the old
         * APPEND_OR_REPLACE chain grew with every caller and re-ran every 3 seconds.
         * Each run is a 25 s long-poll, so 15 s / 120 s does not delay a message by more than
         * one interval. While the in-process poller runs, nothing is chained: it is queued again
         * when the poller hands off ([TelegramBotPoller.handOffToWorker]).
         *
         * [delaySeconds] overrides the adaptive delay (the hand-off backup queued on leaving
         * the app fires when the grace period ends).
         */
        fun enqueueFollowUp(context: Context, hadUpdates: Boolean = false, delaySeconds: Long? = null) {
            val app = context.applicationContext
            val delaySec = delaySeconds ?: followUpDelaySeconds(hadUpdates)
            val constraints = Constraints.Builder()
                .setRequiredNetworkType(NetworkType.CONNECTED)
                .build()
            val request = OneTimeWorkRequestBuilder<TelegramSyncWorker>()
                .setConstraints(constraints)
                .setInitialDelay(delaySec, TimeUnit.SECONDS)
                .build()
            WorkManager.getInstance(app).enqueueUniqueWork(
                UNIQUE_FOLLOW_UP_WORK,
                ExistingWorkPolicy.REPLACE,
                request,
            )
        }

        /** The app is back on screen: the in-process poller owns the connection again. */
        fun cancelFollowUp(context: Context) {
            runCatching {
                WorkManager.getInstance(context.applicationContext).cancelUniqueWork(UNIQUE_FOLLOW_UP_WORK)
            }
        }

        /** Periodic safety net for the background poll. KEEP: calling it again is cheap. */
        fun scheduleWatchdog(context: Context) {
            val constraints = Constraints.Builder()
                .setRequiredNetworkType(NetworkType.CONNECTED)
                .build()
            val request = PeriodicWorkRequestBuilder<TelegramSyncWorker>(WATCHDOG_INTERVAL_MIN, TimeUnit.MINUTES)
                .setConstraints(constraints)
                .build()
            WorkManager.getInstance(context.applicationContext).enqueueUniquePeriodicWork(
                UNIQUE_WATCHDOG_WORK,
                ExistingPeriodicWorkPolicy.KEEP,
                request,
            )
        }

        /** Watchdog on for a bot token with Premium, off otherwise (no 15-minute no-op wakes). */
        fun syncWatchdog(context: Context, wanted: Boolean) {
            if (wanted) {
                scheduleWatchdog(context)
            } else {
                WorkManager.getInstance(context.applicationContext).cancelUniqueWork(UNIQUE_WATCHDOG_WORK)
            }
        }

        /** Unique Telegram works. Logout cancels all of them. */
        val ALL_UNIQUE_WORK: List<String> = listOf(
            UNIQUE_ENSURE_SERVICE_WORK,
            UNIQUE_FOLLOW_UP_WORK,
            UNIQUE_WATCHDOG_WORK,
        )

        /** Logout: no background poll for an account that is gone. Login re-arms them. */
        fun cancelAll(context: Context) {
            val wm = runCatching { WorkManager.getInstance(context.applicationContext) }.getOrNull() ?: return
            ALL_UNIQUE_WORK.forEach { name -> runCatching { wm.cancelUniqueWork(name) } }
        }
    }

    /** Telegram rejected this key (401): do not poll; Settings asks for a new token. */
    private fun tokenRejected(context: android.content.Context, token: String): Boolean {
        com.truckerload.sync.telegram.TelegramTokenHealth.install(context)
        if (!com.truckerload.sync.telegram.TelegramTokenHealth.isRejected(context, token)) return false
        Log.w("TelegramSync", "Bot token rejected by Telegram (401) - skip background poll")
        return true
    }

    override suspend fun doWork(): Result {
        if (!com.truckerload.data.premium.PremiumAccess.get(applicationContext).isUnlocked()) {
            Log.d("TelegramSync", "Premium locked — skip background poll")
            return Result.success()
        }
        val userId = authStore.currentUserIdOrNull()
        if (userId.isNullOrBlank()) {
            Log.w("TelegramSync", "No active user — skip background poll")
            return Result.success()
        }
        val token = try {
            TelegramTokenStore(applicationContext, userId).getToken()
        } catch (error: IllegalStateException) {
            // Locked screen and the token still uses the unlocked-only key: try again later.
            if (!KeystoreLock.isLockFailure(error)) throw error
            Log.w("TelegramSync", "Keystore locked — retry background poll later")
            return Result.retry()
        }
        if (token.isBlank()) {
            Log.w("TelegramSync", "No bot token — skip background poll")
            return Result.success()
        }
        if (tokenRejected(applicationContext, token)) return Result.success()
        runCatching { TelegramBotBranding.apply(applicationContext, token) }
        if (TelegramBotPoller.isRunning()) {
            // The poller holds the connection. Hand-off queues the next background poll.
            Log.d("TelegramSync", "In-process poller is active — skip background poll")
            return Result.success()
        }
        var hadUpdates = false
        var retryAfterSeconds: Long? = null
        runReportedSuspending(
            block = {
                val engine = TelegramBotSyncEngine(applicationContext)
                val result = engine.runOnce(token, expectedUserId = userId)
                if (result.retryAfterHonored) retryAfterSeconds = result.nextDelaySeconds
                if (result.pollLockContention) {
                    Log.d("TelegramSync", "Poll lock contention — retry background poll")
                    return@runReportedSuspending Result.retry()
                }
                hadUpdates = result.processedUpdates > 0
                Log.d("TelegramSync", "Background poll completed")
                null
            },
            onFailure = { e ->
                if (KeystoreLock.isLockFailure(e)) {
                    // The journal key is locked until the user unlocks the phone.
                    Log.w("TelegramSync", "Keystore locked during poll — retry later")
                    return@runReportedSuspending Result.retry()
                }
                Log.w("TelegramSync", "Background poll failed", LogRedactor.redactThrowable(e))
                null
            },
        )?.let { return it }
        // The user may have opened the app during this run; the poller then owns the chain.
        if (!TelegramBotPoller.isRunning()) {
            // Honor Telegram's retry_after after HTTP 429 instead of polling again right away.
            enqueueFollowUp(applicationContext, hadUpdates = hadUpdates, delaySeconds = retryAfterSeconds)
        }
        return Result.success()
    }
}
