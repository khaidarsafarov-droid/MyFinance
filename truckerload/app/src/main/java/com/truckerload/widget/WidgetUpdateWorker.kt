package com.truckerload.widget

import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import androidx.hilt.work.HiltWorker
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.truckerload.utils.logFailure
import com.truckerload.utils.runReportedSuspending
import com.truckerload.widget.glance.OneUiSquareGlanceReceiver
import com.truckerload.widget.glance.OneUiWideGlanceReceiver
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import java.util.concurrent.TimeUnit

/**
 * Hourly safety refresh for pinned widgets (the day and week roll over without a journal
 * write). Journal writes still repaint the widget at once through [WidgetDataUpdater].
 */
@HiltWorker
class WidgetUpdateWorker @AssistedInject constructor(
    @Assisted appContext: Context,
    @Assisted params: WorkerParameters,
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        if (hasPinnedWidgets(applicationContext) == false) {
            // The last widget was removed: stop waking the phone for nothing.
            cancel(applicationContext)
            return Result.success()
        }
        return runReportedSuspending(
            block = {
                WidgetRefresh.refreshAndUpdate(applicationContext, force = false)
                Result.success()
            },
            onFailure = { e ->
                logFailure(TAG, "Widget update failed", e)
                Result.retry()
            },
        )
    }

    companion object {
        private const val TAG = "WidgetUpdateWorker"
        private const val WORK_NAME = "truckerload_widget_refresh"
        const val REFRESH_INTERVAL_MINUTES = 60L

        /** Periodic refresh only while a widget is on the home screen. */
        fun syncScheduling(context: Context) {
            if (hasPinnedWidgets(context) == false) {
                cancel(context)
            } else {
                schedule(context)
            }
        }

        fun schedule(context: Context) {
            val constraints = Constraints.Builder()
                .setRequiresBatteryNotLow(true)
                .build()
            val request = PeriodicWorkRequestBuilder<WidgetUpdateWorker>(REFRESH_INTERVAL_MINUTES, TimeUnit.MINUTES)
                .setConstraints(constraints)
                .build()
            // UPDATE moves an existing 30-minute schedule to the new interval without a reset.
            WorkManager.getInstance(context.applicationContext).enqueueUniquePeriodicWork(
                WORK_NAME,
                ExistingPeriodicWorkPolicy.UPDATE,
                request,
            )
        }

        fun cancel(context: Context) {
            runCatching { WorkManager.getInstance(context.applicationContext).cancelUniqueWork(WORK_NAME) }
        }

        /** Null when the launcher could not be asked; callers then keep the refresh. */
        fun hasPinnedWidgets(context: Context): Boolean? = runCatching {
            val manager = AppWidgetManager.getInstance(context.applicationContext) ?: return@runCatching null
            listOf(OneUiSquareGlanceReceiver::class.java, OneUiWideGlanceReceiver::class.java).any { receiver ->
                manager.getAppWidgetIds(ComponentName(context.applicationContext, receiver)).isNotEmpty()
            }
        }.getOrNull()

        fun refreshNow(context: Context) {
            WidgetRefresh.refreshAndUpdateAsync(context.applicationContext)
        }
    }
}
