package com.truckerload.sync

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import com.truckerload.data.local.DatabaseStartup

/** Legacy receiver — now defers to WorkManager instead of restarting FGS. */
class TelegramServiceRestartReceiver : BroadcastReceiver() {
    @Suppress("TooGenericExceptionCaught")
    override fun onReceive(context: Context, intent: Intent?) {
        val pending = goAsync()
        val app = context.applicationContext
        Thread {
            try {
                DatabaseStartup.awaitReadyBlockingOrFalse()
                TelegramSyncWorker.enqueueEnsureService(app, replace = true)
            } catch (error: Exception) {
                // An uncaught exception on this thread kills the process during boot.
                Log.e("TelegramRestart", "boot-time Telegram restart failed", error)
            } finally {
                pending.finish()
            }
        }.start()
    }
}
