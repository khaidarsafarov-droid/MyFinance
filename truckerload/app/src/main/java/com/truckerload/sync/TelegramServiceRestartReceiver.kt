package com.truckerload.sync

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log

/**
 * Legacy receiver — defers to WorkManager instead of restarting FGS.
 * Enqueueing is non-blocking, so no goAsync() and no wait for the journal here;
 * [TelegramSyncWorker] waits for the account and token itself.
 */
class TelegramServiceRestartReceiver : BroadcastReceiver() {
    @Suppress("TooGenericExceptionCaught")
    override fun onReceive(context: Context, intent: Intent?) {
        try {
            TelegramSyncWorker.enqueueEnsureService(context.applicationContext, replace = true)
        } catch (error: Exception) {
            // An uncaught exception here kills the process.
            Log.e("TelegramRestart", "Telegram restart hand-off failed", error)
        }
    }
}
