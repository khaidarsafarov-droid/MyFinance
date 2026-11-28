package com.truckerload.widget

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.util.Log
import com.truckerload.data.local.DatabaseStartup
import com.truckerload.utils.logFailure
import com.truckerload.utils.runCatchingCancellable
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

private const val TAG = "WidgetRefresh"

// Runs when the app goes to the background (flushForHomeScreen). An unexpected error
// while painting widgets is logged; it must not crash the process.
private val scope = CoroutineScope(
    SupervisorJob() + Dispatchers.Default + CoroutineExceptionHandler { _, error ->
        logFailure(TAG, "Widget refresh stopped by an unexpected error", error)
    },
)
private val mainHandler = Handler(Looper.getMainLooper())

object WidgetRefresh {

    private val refreshMutex = Mutex()
    private var refreshRunning = false
    private var refreshQueued = false

    /** Reload week stats from Room (IO), then apply Glance. */
    suspend fun refreshAndUpdate(context: Context) {
        if (!DatabaseStartup.awaitReadyOrFalse()) return
        val appContext = context.applicationContext
        WidgetDataProvider.refresh(appContext)
        applyGlance(appContext)
    }

    /**
     * Glance apply only — last committed [WidgetDataStore] snapshot.
     * Runs on IO: the state writes and the update hand-off touch DataStore and
     * AppWidgetManager, which must not block the main thread.
     */
    suspend fun applyGlance(context: Context) {
        val appContext = context.applicationContext
        withContext(Dispatchers.IO) {
            runCatchingCancellable { com.truckerload.widget.glance.OneUiGlanceWidgets.updateAll(appContext) }
                .onFailure { logFailure(TAG, "Glance widget update failed", it) }
                .onSuccess { Log.d(TAG, "Glance widgets updated") }
        }
    }

    /** Test-only: while true, [refreshAndUpdateAsync] does nothing. */
    @Volatile internal var pausedForTests = false

    fun refreshAndUpdateAsync(context: Context) {
        if (pausedForTests) return
        val appContext = context.applicationContext
        scope.launch {
            val alreadyRunning = refreshMutex.withLock {
                if (refreshRunning) {
                    refreshQueued = true
                    true
                } else {
                    refreshRunning = true
                    false
                }
            }
            if (alreadyRunning) return@launch
            try {
                do {
                    runCatchingCancellable { refreshAndUpdate(appContext) }
                        .onFailure { logFailure(TAG, "Widget refresh failed", it) }
                } while (
                    refreshMutex.withLock {
                        if (refreshQueued) {
                            refreshQueued = false
                            true
                        } else {
                            refreshRunning = false
                            false
                        }
                    }
                )
            } finally {
                refreshMutex.withLock {
                    if (refreshRunning) {
                        refreshRunning = false
                        refreshQueued = false
                    }
                }
            }
        }
    }

    /**
     * Test-only: wait (bounded) until no background refresh is running, so a refresh left
     * over from an earlier Robolectric test cannot write widget prefs during the next one.
     */
    internal fun awaitIdleForTests(timeoutMs: Long = 5_000L) {
        val deadline = System.currentTimeMillis() + timeoutMs
        var idleChecks = 0
        while (idleChecks < 2 && System.currentTimeMillis() < deadline) {
            val busy = runBlocking { refreshMutex.withLock { refreshRunning } }
            idleChecks = if (busy) 0 else idleChecks + 1
            Thread.sleep(IDLE_POLL_MS)
        }
    }

    private const val IDLE_POLL_MS = 25L

    /**
     * Paint last committed stats at the front of the main queue so the
     * launcher applies RemoteViews before [android.app.Activity.onStop].
     */
    fun paintCached(context: Context, appWidgetIds: IntArray? = null) {
        val appContext = context.applicationContext
        mainHandler.postAtFrontOfQueue {
            scope.launch(Dispatchers.Main.immediate) {
                runCatchingCancellable { applyGlance(appContext) }
                    .onFailure { logFailure(TAG, "Cached Glance paint failed", it) }
            }
        }
    }

    /**
     * Leaving the app: paint cache this frame, then refresh Room and paint again.
     * OEM launchers often ignore Glance updates once the process is backgrounded
     * until the user taps the widget — this is the tap-then-it-updates bug.
     */
    fun flushForHomeScreen(context: Context) {
        val appContext = context.applicationContext
        paintCached(appContext)
        refreshAndUpdateAsync(appContext)
    }
}
