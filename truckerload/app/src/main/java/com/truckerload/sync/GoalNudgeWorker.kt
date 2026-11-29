package com.truckerload.sync

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.content.edit
import androidx.core.net.toUri
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.truckerload.R
import com.truckerload.data.local.DatabaseStartup
import com.truckerload.data.preferences.GoalPlanPrefs
import com.truckerload.data.preferences.SettingsDataStore
import com.truckerload.data.preferences.WeeklyProfitGoalStore
import com.truckerload.data.premium.PremiumAccess
import com.truckerload.domain.goal.GoalPlanTools
import com.truckerload.domain.goal.GoalWorkDays
import com.truckerload.domain.money.Money
import com.truckerload.domain.notifications.QuietHours
import com.truckerload.domain.premium.PremiumFeature
import com.truckerload.presentation.MainActivity
import com.truckerload.presentation.utils.MoneyFormat
import com.truckerload.utils.getCurrentWeekNumberAndYear
import com.truckerload.utils.logFailure
import com.truckerload.utils.runReportedSuspending
import com.truckerload.widget.WidgetDeepLink
import com.truckerload.widget.WidgetStatsLoader
import com.truckerload.widget.WidgetWeekDayHelper
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import java.time.LocalDateTime
import java.util.concurrent.TimeUnit

/**
 * Thursday-afternoon and Saturday-evening goal pushes (GB-73). Wakes every couple of hours, does
 * nothing outside the two windows, skips quiet hours, and rings each slot at most once a week.
 * Scheduled from the goal tab; users switch it off in the goal edit form ([GoalPlanPrefs.nudgesEnabled]).
 */
@HiltWorker
class GoalNudgeWorker @AssistedInject constructor(
    @Assisted context: Context,
    @Assisted params: WorkerParameters,
    private val settingsDataStore: SettingsDataStore,
) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        val now = LocalDateTime.now()
        // The Thursday push is the load helper, a Premium tool (the 14-day trial counts as unlocked).
        val slot = GoalNudgePlanner.slot(now)?.takeIf { it != GoalNudgeSlot.THURSDAY || paceUnlocked() }
        val planPrefs = GoalPlanPrefs(applicationContext)
        if (slot != null && mayPost(planPrefs, now.hour)) {
            runReportedSuspending(
                block = { check(slot, now, planPrefs) },
                onFailure = { e -> logFailure(TAG, "goal nudge failed", e) },
            )
        }
        return Result.success()
    }

    private fun paceUnlocked(): Boolean {
        val status = PremiumAccess.get(applicationContext).status.value
        return status.allows(PremiumFeature.WEEKLY_GOAL)
    }

    private suspend fun mayPost(planPrefs: GoalPlanPrefs, hour: Int): Boolean {
        val allowed = planPrefs.nudgesEnabled.value && MissingWeekNotifications.canPost(applicationContext)
        if (!allowed) return false
        val quiet = QuietHours.isActive(
            hour,
            settingsDataStore.getQuietHoursStartOnce(),
            settingsDataStore.getQuietHoursEndOnce(),
            settingsDataStore.getQuietHoursEnabledOnce(),
        )
        return !quiet && DatabaseStartup.awaitReadyOrFalse()
    }

    private suspend fun check(slot: GoalNudgeSlot, now: LocalDateTime, planPrefs: GoalPlanPrefs) {
        val (week, year) = getCurrentWeekNumberAndYear()
        val key = GoalNudgePlanner.sentKey(year, week, slot)
        val prefs = applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val goal = Money.fromDollars(WeeklyProfitGoalStore(applicationContext).getGoal())
        val stats = WidgetStatsLoader.refresh(applicationContext)
        val today = now.toLocalDate()
        val daysLeft = GoalWorkDays.workDaysLeft(WidgetWeekDayHelper.startOfWeek(today), today, planPrefs.offDays.value)
        val gross = Money.fromDollars(stats.totalLoadRate)
        val kind = GoalNudgePlanner.kind(slot, goal, gross, daysLeft, prefs.getString(KEY_LAST, null) == key) ?: return
        val (title, body) = texts(kind, NudgeNumbers(goal, gross, daysLeft, stats.currentWeeklyRpm))
        post(applicationContext, title, body)
        prefs.edit { putString(KEY_LAST, key) }
    }

    private fun texts(kind: GoalNudgeKind, n: NudgeNumbers): Pair<String, String> {
        val ctx = applicationContext
        val (goal, gross, daysLeft) = n
        val money = { m: Money -> MoneyFormat.formatCurrency(m, decimals = 0) }
        val gap = Money.fromCents(kotlin.math.abs(goal.cents - gross.cents))
        return when (kind) {
            GoalNudgeKind.PUSH -> {
                val rate = n.weekRpm.takeIf { it > 0.0 } ?: GoalPlanTools.DEFAULT_RATE_PER_MILE
                val need = GoalPlanTools.loadNeed(gap, daysLeft, rate)
                val miles = MoneyFormat.formatMiles(need?.milesOneLoad?.toDouble() ?: 0.0)
                ctx.getString(R.string.goal_nudge_push_title, money(gap)) to
                    ctx.getString(R.string.goal_nudge_push_body, daysLeft, miles, MoneyFormat.formatRpm(rate))
            }

            GoalNudgeKind.WEEK_MET ->
                ctx.getString(R.string.goal_nudge_met_title, money(gross), money(gap)) to
                    ctx.getString(R.string.goal_nudge_met_body)

            GoalNudgeKind.WEEK_SHORT ->
                ctx.getString(R.string.goal_nudge_short_title, money(gross), money(goal)) to
                    ctx.getString(R.string.goal_nudge_short_body, money(gap))
        }
    }

    companion object {
        private const val TAG = "GoalNudge"
        private const val WORK_NAME = "truckerload_goal_nudges"
        private const val PREFS = "goal_nudges"
        private const val KEY_LAST = "last_sent"
        const val CHANNEL_GOAL = "truckerload_goal"
        private const val NOTIFICATION_ID = 7301
        private const val CHECK_HOURS = 2L
        private const val GOLD = 0xFFD6BC85.toInt()

        fun schedule(context: Context) {
            val request = PeriodicWorkRequestBuilder<GoalNudgeWorker>(CHECK_HOURS, TimeUnit.HOURS).build()
            val policy = ExistingPeriodicWorkPolicy.KEEP
            WorkManager.getInstance(context).enqueueUniquePeriodicWork(WORK_NAME, policy, request)
        }

        private fun post(context: Context, title: String, body: String) {
            val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val name = context.getString(R.string.goal_nudge_channel_name)
                val importance = NotificationManager.IMPORTANCE_DEFAULT
                nm.createNotificationChannel(NotificationChannel(CHANNEL_GOAL, name, importance))
            }
            val route = WidgetDeepLink.ROUTE_WEEKLY_GOAL
            val open = Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                    Intent.FLAG_ACTIVITY_CLEAR_TOP or
                    Intent.FLAG_ACTIVITY_SINGLE_TOP
                putExtra(MainActivity.EXTRA_ROUTE, route)
                data = "truckerload://app/$route".toUri()
            }
            val flags = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            val pending = PendingIntent.getActivity(context, NOTIFICATION_ID, open, flags)
            val notification = NotificationCompat.Builder(context, CHANNEL_GOAL)
                .setSmallIcon(R.drawable.ic_stat_truckorig)
                .setColor(GOLD)
                .setContentTitle(title)
                .setContentText(body)
                .setStyle(NotificationCompat.BigTextStyle().bigText(body))
                .setContentIntent(pending)
                .setAutoCancel(true)
                .build()
            nm.notify(NOTIFICATION_ID, notification)
        }
    }
}

/** The week's numbers a nudge is written from. */
private data class NudgeNumbers(val goal: Money, val gross: Money, val daysLeft: Int, val weekRpm: Double)
