package com.truckerload.sync

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log

/**
 * Перезапуск Telegram polling после перезагрузки телефона.
 *
 * The receiver does not wait for the journal: it re-arms load alarms (SharedPreferences
 * and AlarmManager only) and hands the Telegram restart to [TelegramSyncWorker], which
 * itself skips the poll when there is no active account, no Premium or no bot token.
 * Waiting up to 30 s for Room inside goAsync() risked a broadcast ANR at boot.
 */
class TelegramBootReceiver : BroadcastReceiver() {
    @Suppress("TooGenericExceptionCaught")
    override fun onReceive(context: Context, intent: Intent?) {
        if (intent?.action != Intent.ACTION_BOOT_COMPLETED) return
        val pending = goAsync()
        val appContext = context.applicationContext
        Thread {
            try {
                runCatching { LoadAlarmScheduler.rescheduleAll(appContext) }
                    .onFailure { error -> Log.e(TAG, "load alarm re-arm failed", error) }
                TelegramSyncWorker.enqueueEnsureService(appContext)
            } catch (error: Exception) {
                // An uncaught exception on this thread kills the process during boot.
                Log.e(TAG, "boot-time Telegram restart failed", error)
            } finally {
                pending.finish()
            }
        }.start()
    }

    private companion object {
        const val TAG = "TelegramBoot"
    }
}
