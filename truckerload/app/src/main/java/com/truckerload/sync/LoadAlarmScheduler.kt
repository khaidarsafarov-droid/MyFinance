package com.truckerload.sync

import android.annotation.SuppressLint
import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.util.Log
import androidx.core.net.toUri
import com.truckerload.presentation.MainActivity
import com.truckerload.presentation.navigation.Routes

/** Outcome of trying to arm one pickup alarm. Exact denial is not success. */
enum class LoadAlarmScheduleResult {
    SCHEDULED,
    EXACT_DENIED,
    REJECTED,
}

/** Schedules exact alarms that fire [LoadAlarmReceiver] for upcoming load pickups. */
object LoadAlarmScheduler {

    const val ACTION_LOAD_ALARM = "com.truckorig.action.LOAD_PICKUP_ALARM"
    const val EXTRA_LOAD_ID = "load_id"
    const val EXTRA_TRIP_ID = "trip_id"
    const val EXTRA_PICKUP_MILLIS = "pickup_millis"

    private const val REQUEST_MASK = 0x7FFFFFFF
    private const val SHOW_SALT = 0x40000000
    private const val TAG = "LoadAlarm"

    fun schedule(context: Context, entry: LoadAlarmStore.Entry): LoadAlarmScheduleResult {
        val app = context.applicationContext
        val now = System.currentTimeMillis()
        val valid = LoadAlarmPlanner.isValidAlarmTime(
            entry.triggerAtMillis,
            entry.pickupMillis,
            now,
        )
        val armed = if (valid) arm(app, entry) else ArmResult.INVALID
        if (armed == ArmResult.ARMED) LoadAlarmStore(app).put(entry)
        return resultOf(armed)
    }

    fun cancel(context: Context, loadId: String) {
        val app = context.applicationContext
        val alarmManager = app.getSystemService(AlarmManager::class.java) ?: return
        val stored = LoadAlarmStore(app).get(loadId)
        alarmManager.cancel(
            operationIntent(
                app,
                loadId,
                stored?.tripId.orEmpty(),
                stored?.pickupMillis ?: 0L,
            ),
        )
        LoadAlarmStore(app).remove(loadId)
    }

    /**
     * Restores future alarms with one store write.
     * A trigger that already passed while pickup is still ahead posts an urgent
     * notification instead of deleting the row in silence.
     */
    fun rescheduleAll(context: Context) {
        val app = context.applicationContext
        val store = LoadAlarmStore(app)
        val now = System.currentTimeMillis()
        val kept = store.all().mapNotNull { entry -> retain(app, entry, now) }
        store.replaceAll(kept)
    }

    fun requestCode(loadId: String): Int = loadId.hashCode() and REQUEST_MASK

    private fun retain(app: Context, entry: LoadAlarmStore.Entry, now: Long): LoadAlarmStore.Entry? {
        val action = LoadAlarmPlanner.rescheduleAction(
            entry.triggerAtMillis,
            entry.pickupMillis,
            now,
        )
        return when (action) {
            LoadAlarmPlanner.RescheduleAction.DROP -> null

            LoadAlarmPlanner.RescheduleAction.NOTIFY_NOW -> {
                if (LoadAlarmReceiver.show(app, entry, urgent = true)) null else entry
            }

            LoadAlarmPlanner.RescheduleAction.RESCHEDULE -> retainRearm(app, entry, now)
        }
    }

    private fun retainRearm(app: Context, entry: LoadAlarmStore.Entry, now: Long): LoadAlarmStore.Entry? {
        val valid = LoadAlarmPlanner.isValidAlarmTime(entry.triggerAtMillis, entry.pickupMillis, now)
        if (!valid) return null
        // GB-137 area 7 #16: if exact alarms were revoked, keep the row so the grant broadcast re-arms it.
        if (arm(app, entry) != ArmResult.ARMED) {
            Log.w(TAG, "pickup alarm " + entry.loadId + " not re-armed (exact alarms unavailable); kept for retry")
        }
        return entry
    }

    @SuppressLint("MissingPermission")
    private fun arm(app: Context, entry: LoadAlarmStore.Entry): ArmResult {
        val alarmManager = app.getSystemService(AlarmManager::class.java)
        if (alarmManager == null || !ExactAlarmAccess.canScheduleExact(app)) {
            return if (alarmManager != null) ArmResult.DENIED else ArmResult.INVALID
        }
        return setClock(alarmManager, app, entry)
    }

    private fun setClock(alarmManager: AlarmManager, app: Context, entry: LoadAlarmStore.Entry): ArmResult {
        val operation = operationIntent(app, entry.loadId, entry.tripId, entry.pickupMillis)
        val show = showIntent(app, entry.loadId)
        return try {
            val info = AlarmManager.AlarmClockInfo(entry.triggerAtMillis, show)
            alarmManager.setAlarmClock(info, operation)
            ArmResult.ARMED
        } catch (e: SecurityException) {
            Log.w(TAG, "exact alarm denied", e)
            ArmResult.DENIED
        }
    }

    private fun resultOf(armed: ArmResult): LoadAlarmScheduleResult = when (armed) {
        ArmResult.ARMED -> LoadAlarmScheduleResult.SCHEDULED
        ArmResult.DENIED -> LoadAlarmScheduleResult.EXACT_DENIED
        ArmResult.INVALID -> LoadAlarmScheduleResult.REJECTED
    }

    private fun operationIntent(context: Context, loadId: String, tripId: String, pickupMillis: Long): PendingIntent {
        val intent = Intent(context, LoadAlarmReceiver::class.java).apply {
            action = ACTION_LOAD_ALARM
            putExtra(EXTRA_LOAD_ID, loadId)
            putExtra(EXTRA_TRIP_ID, tripId)
            putExtra(EXTRA_PICKUP_MILLIS, pickupMillis)
        }
        val flags = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        return PendingIntent.getBroadcast(context, requestCode(loadId), intent, flags)
    }

    private fun showIntent(context: Context, loadId: String): PendingIntent {
        val route = if (loadId.isNotEmpty()) Routes.loadDetail(loadId) else Routes.HOME
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(MainActivity.EXTRA_ROUTE, route)
            data = "truckerload://app/$route".toUri()
        }
        val flags = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        val code = (requestCode(loadId) xor SHOW_SALT) and REQUEST_MASK
        return PendingIntent.getActivity(context, code, intent, flags)
    }

    private enum class ArmResult { ARMED, DENIED, INVALID }
}
