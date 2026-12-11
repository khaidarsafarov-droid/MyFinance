@file:Suppress("ktlint")

package com.truckerload.sync

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.core.content.edit
import androidx.core.net.toUri
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import androidx.hilt.work.HiltWorker
import com.truckerload.R
import com.truckerload.data.local.DatabaseStartup
import com.truckerload.data.preferences.AuthStore
import com.truckerload.data.preferences.SettingsDataStore
import com.truckerload.di.UserComponentManager
import com.truckerload.presentation.MainActivity
import com.truckerload.presentation.navigation.Routes
import com.truckerload.domain.week.WeekStartRuntime
import com.truckerload.domain.notifications.QuietHours
import com.truckerload.utils.getCurrentWeekNumberAndYear
import com.truckerload.utils.getWeekRange
import com.truckerload.utils.logFailure
import com.truckerload.utils.runReportedSuspending
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import com.truckerload.utils.shiftWeekNumberAndYear
import java.util.Calendar
import kotlinx.coroutines.flow.first

/**
 * At most one paycheck + one diesel reminder per ISO week, and one bundled maintenance alert
 * (not one shade entry per task). Stable notification IDs prevent stacking duplicates.
 */
@HiltWorker
class SmartNotificationWorker @AssistedInject constructor(
    @Assisted context: Context,
    @Assisted params: WorkerParameters,
    private val authStore: AuthStore,
    private val userComponentManager: UserComponentManager,
    private val settingsDataStore: SettingsDataStore,
) : CoroutineWorker(context, params) {

    companion object {
        const val CHANNEL_MISSING = "truckerload_missing"
        const val CHANNEL_ALERTS = "truckerload_alerts"
        private const val PREFS = "smart_notifications"
        private const val KEY_MISSING_WEEK = "missing_notified_week"
        internal const val ID_PAYCHECK = 1
        internal const val ID_DIESEL = 2
        private const val LEGACY_MAINTENANCE_ID_START = 100
        private const val LEGACY_MAINTENANCE_ID_END = 130
    }

    override suspend fun doWork(): Result {
        if (!DatabaseStartup.awaitReadyOrFalse()) return Result.retry()
        val userId = authStore.currentUserIdOrNull() ?: return Result.success()
        val session = userComponentManager.startSession(userId)
        val paycheckRepo = session.paycheckRepository
        val dieselRepo = session.dieselRepository

        val quietEnabled = settingsDataStore.getQuietHoursEnabledOnce()
        val quietStart = settingsDataStore.getQuietHoursStartOnce()
        val quietEnd = settingsDataStore.getQuietHoursEndOnce()
        val now = Calendar.getInstance()
        val nowMinutes = now.get(Calendar.HOUR_OF_DAY) * QuietHours.MINUTES_PER_HOUR + now.get(Calendar.MINUTE)
        if (QuietHours.isActive(nowMinutes, quietStart, quietEnd, quietEnabled)) {
            return Result.success()
        }

        val allowMissingWeek = settingsDataStore.getNotifyMissingWeekOnce()

        createChannels()
        cancelLegacyPerTaskMaintenanceAlerts()
        val (currentWeek, year) = getCurrentWeekNumberAndYear()
        val (lastWeek, lastYear) = shiftWeekNumberAndYear(currentWeek, year, -1)
        val (dieselCurrentWeek, dieselCurrentYear) = getCurrentWeekNumberAndYear(WeekStartRuntime.diesel)
        val (lastDieselWeek, lastDieselYear) = shiftWeekNumberAndYear(
            dieselCurrentWeek,
            dieselCurrentYear,
            -1,
            WeekStartRuntime.diesel,
        )
        val weekKey = "$lastYear-W$lastWeek"
        val prefs = applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val alreadyNotifiedMissing = prefs.getString(KEY_MISSING_WEEK, null) == weekKey

        return runReportedSuspending(
            block = {
                val paycheck = paycheckRepo.getPaycheckForWeek(lastWeek, lastYear)
                val offDuty = getWeekRange(lastWeek, lastYear).first in paycheckRepo.getOffDutyWeeksOnce()
                val diesel = dieselRepo.getDieselForWeek(lastDieselWeek, lastDieselYear).first()
                // Maintenance rings on its own exact-alarm channel. This worker used to
                // bundle it into a default-importance alert that Doze could delay and mute.
                val plan = SmartNotificationPlanner.plan(
                    hasPaycheckForLastWeek = paycheck != null,
                    dieselEntriesLastWeek = diesel.size,
                    maintenanceDueTitles = emptyList(),
                    alreadyNotifiedMissingWeek = alreadyNotifiedMissing || !allowMissingWeek,
                    lastWeekOffDuty = offDuty,
                )
                if (allowMissingWeek && postMissingWeek(plan, lastWeek, lastDieselWeek)) {
                    prefs.edit { putString(KEY_MISSING_WEEK, weekKey) }
                }
                Result.success()
            },
            onFailure = { e ->
                logFailure("SmartNotification", "check failed", e)
                Result.retry()
            },
        )
    }

    /**
     * Posts the missing paycheck / diesel reminders. Returns false when nothing was posted —
     * also when notifications are not allowed, so the week is not marked and can still ring later.
     */
    private fun postMissingWeek(plan: SmartNotificationPlanner.Plan, lastWeek: Int, lastDieselWeek: Int): Boolean {
        val wanted = plan.notifyMissingPaycheck || plan.notifyMissingDiesel
        if (!wanted || !MissingWeekNotifications.canPost(applicationContext)) return false
        if (plan.notifyMissingPaycheck) {
            MissingWeekNotifications.post(
                applicationContext,
                ID_PAYCHECK,
                applicationContext.getString(R.string.notify_add_paycheck_title),
                applicationContext.getString(R.string.notify_missing_week_body, lastWeek),
                Routes.ADD_PAYCHECK,
            )
        }
        if (plan.notifyMissingDiesel) {
            MissingWeekNotifications.post(
                applicationContext,
                ID_DIESEL,
                applicationContext.getString(R.string.notify_add_diesel_title),
                applicationContext.getString(R.string.notify_missing_week_body, lastDieselWeek),
                Routes.ADD_DIESEL,
            )
        }
        return true
    }

    private fun cancelLegacyPerTaskMaintenanceAlerts() {
        val nm = applicationContext.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        // Older builds posted one notification per due task (ids 100..N). Keep id 100 for the bundle.
        for (id in (LEGACY_MAINTENANCE_ID_START + 1)..LEGACY_MAINTENANCE_ID_END) {
            nm.cancel(id)
        }
    }

    private fun createChannels() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = applicationContext.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            nm.createNotificationChannel(
                NotificationChannel(
                    CHANNEL_MISSING,
                    applicationContext.getString(R.string.notify_channel_missing_name),
                    NotificationManager.IMPORTANCE_DEFAULT
                ).apply { setShowBadge(true) }
            )
            nm.createNotificationChannel(
                NotificationChannel(
                    CHANNEL_ALERTS,
                    applicationContext.getString(R.string.notify_channel_alerts_name),
                    NotificationManager.IMPORTANCE_DEFAULT
                ).apply { setShowBadge(true) }
            )
        }
    }
}

/**
 * "Add last week's paycheck / diesel" reminders (audit G5-08): a tap opens the right add screen,
 * each kind has its own PendingIntent (requestCode + data URI) so one never overwrites the other,
 * and the small icon is a monochrome vector tinted Midnight & Gold.
 */
internal object MissingWeekNotifications {
    private const val GOLD = 0xFFD6BC85.toInt()

    fun canPost(context: Context): Boolean {
        val granted = Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
            PackageManager.PERMISSION_GRANTED
        return granted && NotificationManagerCompat.from(context).areNotificationsEnabled()
    }

    fun build(context: Context, id: Int, title: String, text: String, route: String): Notification {
        val open = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                Intent.FLAG_ACTIVITY_CLEAR_TOP or
                Intent.FLAG_ACTIVITY_SINGLE_TOP
            putExtra(MainActivity.EXTRA_ROUTE, route)
            data = "truckerload://app/$route".toUri()
        }
        val pending = PendingIntent.getActivity(
            context,
            id,
            open,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        return NotificationCompat.Builder(context, SmartNotificationWorker.CHANNEL_MISSING)
            .setSmallIcon(R.drawable.ic_stat_truckorig)
            .setColor(GOLD)
            .setContentTitle(title)
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setContentIntent(pending)
            .setOnlyAlertOnce(true)
            .setAutoCancel(true)
            .build()
    }

    fun post(context: Context, id: Int, title: String, text: String, route: String) {
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        nm.notify(id, build(context, id, title, text, route))
    }
}
