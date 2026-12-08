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

    /** Two leave events (activity onPause, then process onStop) closer than this paint once. */
    const val FLUSH_DEBOUNCE_MS = 2_000L

    private val refreshMutex = Mutex()
    private var refreshRunning = false
    private var refreshQueued = false
    private var queuedForce = false

    /** Fingerprint of the stats last painted by a Room refresh. Null until the first paint. */
    @Volatile
    private var lastPaintedFingerprint: Int? = null

    @Volatile
    private var lastFlushAtMs = 0L

    /**
     * Reload week stats from Room (IO), then apply Glance on Main so launchers
     * actually paint instead of deferring until the next widget tap.
     *
     * [force] false (periodic worker, leaving the app) skips the Glance redraw when the
     * stats are the same as the last paint. Journal writes and settings changes force it,
     * because theme, language and units are not part of the stats.
     */
    suspend fun refreshAndUpdate(context: Context, force: Boolean = true) {
        if (!DatabaseStartup.awaitReadyOrFalse()) return
        val appContext = context.applicationContext
        val stats = WidgetDataProvider.refresh(appContext)
        val fingerprint = renderFingerprint(stats)
        if (!shouldRepaint(force, lastPaintedFingerprint, fingerprint)) {
            Log.d(TAG, "Widget stats unchanged — skip redraw")
            return
        }
        applyGlance(appContext)
        lastPaintedFingerprint = fingerprint
    }

    internal fun renderFingerprint(stats: WidgetStats): Int =
        stats.copy(updatedAtMillis = 0L).hashCode()

    internal fun shouldRepaint(force: Boolean, lastPainted: Int?, fingerprint: Int): Boolean =
        force || lastPainted == null || lastPainted != fingerprint

    internal fun shouldFlush(nowMs: Long, lastFlushMs: Long): Boolean =
        lastFlushMs <= 0L || nowMs < lastFlushMs || nowMs - lastFlushMs >= FLUSH_DEBOUNCE_MS

    /** Glance apply only — last committed [WidgetDataStore] snapshot. */
    suspend fun applyGlance(context: Context) {
        val appContext = context.applicationContext
        withContext(Dispatchers.Main.immediate) {
            runCatchingCancellable { com.truckerload.widget.glance.OneUiGlanceWidgets.updateAll(appContext) }
                .onFailure { logFailure(TAG, "Glance widget update failed", it) }
                .onSuccess { Log.d(TAG, "Glance widgets updated") }
        }
    }

    fun refreshAndUpdateAsync(context: Context, force: Boolean = true) {
        val appContext = context.applicationContext
        scope.launch {
            val alreadyRunning = refreshMutex.withLock {
                if (refreshRunning) {
                    refreshQueued = true
                    queuedForce = queuedForce || force
                    true
                } else {
                    refreshRunning = true
                    false
                }
            }
            if (alreadyRunning) return@launch
            var runForce = force
            try {
                do {
                    val thisForce = runForce
                    runCatchingCancellable { refreshAndUpdate(appContext, thisForce) }
                        .onFailure { logFailure(TAG, "Widget refresh failed", it) }
                } while (
                    refreshMutex.withLock {
                        if (refreshQueued) {
                            refreshQueued = false
                            runForce = queuedForce
                            queuedForce = false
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
                        queuedForce = false
                    }
                }
            }
        }
    }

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
     * Leaving the app: paint cache this frame, then refresh Room and paint again only if
     * the stats changed. OEM launchers often ignore Glance updates once the process is
     * backgrounded until the user taps the widget — this is the tap-then-it-updates bug.
     * MainActivity.onPause and the process onStop both call this; the second call within
     * [FLUSH_DEBOUNCE_MS] is skipped so one leave paints once.
     */
    fun flushForHomeScreen(context: Context) {
        val now = System.currentTimeMillis()
        if (!shouldFlush(now, lastFlushAtMs)) return
        lastFlushAtMs = now
        val appContext = context.applicationContext
        paintCached(appContext)
        refreshAndUpdateAsync(appContext, force = false)
    }
}
