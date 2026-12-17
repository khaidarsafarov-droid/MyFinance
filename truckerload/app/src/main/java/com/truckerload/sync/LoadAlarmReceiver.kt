@file:Suppress("ktlint")

package com.truckerload.sync

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.RingtoneManager
import android.os.Build
import androidx.annotation.RequiresApi
import android.provider.Settings
import android.text.format.DateFormat
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.net.toUri
import com.truckerload.R
import com.truckerload.presentation.MainActivity
import com.truckerload.presentation.navigation.Routes
import java.time.ZoneId
import java.util.Locale

/** Fires a high-priority notification when a scheduled load pickup alarm triggers. */
class LoadAlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        if (intent?.action == ACTION_SNOOZE) {
            snooze(context.applicationContext, intent)
            return
        }
        if (intent?.action != LoadAlarmScheduler.ACTION_LOAD_ALARM) return
        val app = context.applicationContext
        val loadId = intent.getStringExtra(LoadAlarmScheduler.EXTRA_LOAD_ID).orEmpty()
        val tripId = intent.getStringExtra(LoadAlarmScheduler.EXTRA_TRIP_ID).orEmpty()
        val pickupMillis = intent.getLongExtra(LoadAlarmScheduler.EXTRA_PICKUP_MILLIS, 0L)
        if (loadId.isNotEmpty()) {
            LoadAlarmStore(app).remove(loadId)
        }
        show(
            app,
            LoadAlarmStore.Entry(loadId, tripId, 0L, pickupMillis),
            urgent = false,
        )
    }

    /** "Snooze 15 min" from the pickup alarm: clear it and ring again in 15 minutes (7#19). */
    private fun snooze(app: Context, intent: Intent) {
        val loadId = intent.getStringExtra(LoadAlarmScheduler.EXTRA_LOAD_ID).orEmpty()
        val tripId = intent.getStringExtra(LoadAlarmScheduler.EXTRA_TRIP_ID).orEmpty()
        val pickupMillis = intent.getLongExtra(LoadAlarmScheduler.EXTRA_PICKUP_MILLIS, 0L)
        app.getSystemService(NotificationManager::class.java)?.cancel(notifyId(loadId))
        val at = System.currentTimeMillis() + SNOOZE_MILLIS
        LoadAlarmScheduler.schedule(app, LoadAlarmStore.Entry(loadId, tripId, at, pickupMillis))
    }

    companion object {
        const val CHANNEL_ID = "truckerload_load_alarms_v2"
        private const val ACTION_SNOOZE = "com.truckorig.action.LOAD_PICKUP_ALARM_SNOOZE"
        private const val SNOOZE_MILLIS = 15 * 60_000L
        private const val LEGACY_CHANNEL_ID = "truckerload_load_alarms"
        private const val NOTIFY_BASE = 4200
        private const val NOTIFY_SLOT = 0x0FFF
        private const val TAG = "LoadAlarm"

        // With notifications off the alarm stays stored instead of counting as delivered (7#13).
        fun show(context: Context, entry: LoadAlarmStore.Entry, urgent: Boolean): Boolean {
            if (!MissingWeekNotifications.canPost(context)) return false
            return runCatching { post(context, entry, urgent) }
                .onFailure { error -> Log.w(TAG, "notification not posted", error) }
                .getOrDefault(false)
        }

        internal fun formatPickupLabel(
            pickupMillis: Long,
            zone: ZoneId,
            locale: Locale = Locale.getDefault(),
            is24Hour: Boolean = false,
        ): String = LoadAlarmTimeFormat.format(pickupMillis, zone, locale, is24Hour)

        private fun post(context: Context, entry: LoadAlarmStore.Entry, urgent: Boolean): Boolean {
            ensureChannel(context)
            val is24Hour = DateFormat.is24HourFormat(context)
            val pickupLabel = pickupLabel(entry.pickupMillis, is24Hour)
            val title = title(context, urgent)
            val body = body(context, entry.tripId, pickupLabel, urgent)
            val notification = NotificationCompat.Builder(context, CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_stat_truckorig)
                .setContentTitle(title)
                .setContentText(body)
                .setStyle(NotificationCompat.BigTextStyle().bigText(body))
                .setPriority(if (urgent) NotificationCompat.PRIORITY_MAX else NotificationCompat.PRIORITY_HIGH)
                .setCategory(NotificationCompat.CATEGORY_ALARM)
                .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
                .setSound(alarmSound())
                .setAutoCancel(true)
                .setContentIntent(contentIntent(context, entry.loadId))
                .also { builder ->
                    if (entry.pickupMillis - System.currentTimeMillis() > SNOOZE_MILLIS) {
                        val label = context.getString(R.string.load_alarm_snooze_15)
                        builder.addAction(0, label, snoozeIntent(context, entry))
                    }
                }
                .build()
            val manager = context.getSystemService(NotificationManager::class.java) ?: return false
            manager.notify(notifyId(entry.loadId), notification)
            return true
        }

        private fun pickupLabel(pickupMillis: Long, is24Hour: Boolean): String {
            if (pickupMillis <= 0L) return "—"
            return formatPickupLabel(
                pickupMillis,
                ZoneId.systemDefault(),
                Locale.getDefault(),
                is24Hour,
            )
        }

        private fun title(context: Context, urgent: Boolean): String {
            val res = if (urgent) R.string.load_alarm_missed_title else R.string.load_alarm_notify_title
            return context.getString(res)
        }

        private fun body(context: Context, tripId: String, pickupLabel: String, urgent: Boolean): String {
            if (urgent) {
                return if (tripId.isNotBlank()) {
                    context.getString(R.string.load_alarm_missed_body, tripId, pickupLabel)
                } else {
                    context.getString(R.string.load_alarm_missed_body_no_trip, pickupLabel)
                }
            }
            return if (tripId.isNotBlank()) {
                context.getString(R.string.load_alarm_notify_body, tripId, pickupLabel)
            } else {
                context.getString(R.string.load_alarm_notify_body_no_trip, pickupLabel)
            }
        }

        private fun contentIntent(context: Context, loadId: String): PendingIntent {
            val route = if (loadId.isNotEmpty()) Routes.loadDetail(loadId) else Routes.HOME
            val openIntent = Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                putExtra(MainActivity.EXTRA_ROUTE, route)
                data = "truckerload://app/$route".toUri()
            }
            return PendingIntent.getActivity(
                context,
                LoadAlarmScheduler.requestCode(loadId),
                openIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
        }

        private fun snoozeIntent(context: Context, entry: LoadAlarmStore.Entry): PendingIntent {
            val intent = Intent(context, LoadAlarmReceiver::class.java).apply {
                action = ACTION_SNOOZE
                putExtra(LoadAlarmScheduler.EXTRA_LOAD_ID, entry.loadId)
                putExtra(LoadAlarmScheduler.EXTRA_TRIP_ID, entry.tripId)
                putExtra(LoadAlarmScheduler.EXTRA_PICKUP_MILLIS, entry.pickupMillis)
            }
            return PendingIntent.getBroadcast(
                context,
                notifyId(entry.loadId),
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
        }

        private fun ensureChannel(context: Context) {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
            val manager = context.getSystemService(NotificationManager::class.java) ?: return
            manager.deleteNotificationChannel(LEGACY_CHANNEL_ID)
            val existing = manager.getNotificationChannel(CHANNEL_ID)
            if (existing == null) {
                createAlarmChannel(context, manager)
            } else {
                // Keeps the channel name in the current app language (7#14).
                existing.name = context.getString(R.string.load_alarm_channel_name)
                existing.description = context.getString(R.string.load_alarm_channel_desc)
                manager.createNotificationChannel(existing)
            }
        }

        @RequiresApi(Build.VERSION_CODES.O)
        private fun createAlarmChannel(context: Context, manager: NotificationManager) {
            val attributes = AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_ALARM)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build()
            val channel = NotificationChannel(
                CHANNEL_ID,
                context.getString(R.string.load_alarm_channel_name),
                NotificationManager.IMPORTANCE_HIGH,
            )
            channel.description = context.getString(R.string.load_alarm_channel_desc)
            channel.setSound(alarmSound(), attributes)
            channel.enableVibration(true)
            channel.lockscreenVisibility = Notification.VISIBILITY_PUBLIC
            manager.createNotificationChannel(channel)
        }

        private fun alarmSound() = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
            ?: Settings.System.DEFAULT_ALARM_ALERT_URI

        private fun notifyId(loadId: String): Int {
            if (loadId.isEmpty()) return NOTIFY_BASE
            return NOTIFY_BASE + (loadId.hashCode() and NOTIFY_SLOT)
        }
    }
}
