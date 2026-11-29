package com.truckerload.data.premium

import android.content.Context
import androidx.core.content.edit
import com.truckerload.domain.premium.PremiumTrialPolicy
import com.truckerload.domain.premium.TrialState
import com.truckerload.domain.premium.TrialTouch

/**
 * Local state of the in-app trial. The start only ever moves earlier: Android's install
 * time, Block Store, a restored backup and the oldest saved load can all pull it back, so
 * a reinstall or a backup restore does not reopen the 14 days.
 */
class PremiumTrialStore(context: Context) {
    private val app = context.applicationContext
    private val prefs = app.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    /** Stored start merged with Android's first-install time; 0 when neither is known. */
    @Synchronized
    fun startedAt(): Long {
        val start = PremiumTrialPolicy.earliestStart(prefs.getLong(KEY_START, 0L), installTime())
        if (start > 0L && start != prefs.getLong(KEY_START, 0L)) prefs.edit { putLong(KEY_START, start) }
        return start
    }

    /** Stored start only, for the backup file and Block Store. */
    fun startedAtOrNull(): Long? = prefs.getLong(KEY_START, 0L).takeIf { it > 0L }

    /** Pull the start back to [candidateMs] when it is earlier (backup, Block Store, journal). */
    @Synchronized
    fun mergeEarliest(candidateMs: Long?) {
        val merged = PremiumTrialPolicy.earliestStart(prefs.getLong(KEY_START, 0L), installTime(), candidateMs)
        if (merged > 0L) prefs.edit { putLong(KEY_START, merged) }
    }

    /**
     * Days left now. Remembers the latest clock value, so moving the clock back does not
     * stretch the trial. [markSeen] stays false until Block Store answered, so a reinstall
     * whose old start ends the trial at once does not count as "saw the trial running".
     */
    @Synchronized
    fun daysLeft(nowMs: Long, markSeen: Boolean = true): Int {
        val start = startedAt()
        val highWater = maxOf(prefs.getLong(KEY_HIGH_WATER, 0L), nowMs)
        val left = PremiumTrialPolicy.daysLeft(start, nowMs, highWater)
        prefs.edit {
            putLong(KEY_HIGH_WATER, highWater)
            if (left > 0 && markSeen) putBoolean(KEY_SEEN, true)
        }
        return left
    }

    fun msUntilChange(nowMs: Long): Long? =
        PremiumTrialPolicy.msUntilChange(startedAt(), nowMs, maxOf(prefs.getLong(KEY_HIGH_WATER, 0L), nowMs))

    fun state(nowMs: Long, subscribed: Boolean, markSeen: Boolean = false): TrialState {
        val left = daysLeft(nowMs, markSeen)
        val highWater = prefs.getLong(KEY_HIGH_WATER, nowMs)
        return TrialState(
            trialDay = PremiumTrialPolicy.trialDay(startedAt(), nowMs, highWater),
            daysLeft = left,
            trialSeen = prefs.getBoolean(KEY_SEEN, false),
            subscribed = subscribed,
        )
    }

    fun shownTouches(): Set<TrialTouch> = prefs.getStringSet(KEY_TOUCHES, emptySet()).orEmpty()
        .mapNotNull { name -> TrialTouch.entries.firstOrNull { it.name == name } }
        .toSet()

    @Synchronized
    fun markShown(touch: TrialTouch) {
        val next = prefs.getStringSet(KEY_TOUCHES, emptySet()).orEmpty() + touch.name
        prefs.edit { putStringSet(KEY_TOUCHES, next) }
    }

    /** 0 when Android does not report it (unit tests); then only a stored start counts. */
    @Suppress("DEPRECATION")
    private fun installTime(): Long = runCatching {
        app.packageManager.getPackageInfo(app.packageName, 0).firstInstallTime
    }.getOrDefault(0L)

    private companion object {
        const val PREFS = "truckorig_premium_trial"
        const val KEY_START = "trial_started_at"
        const val KEY_HIGH_WATER = "clock_high_water"
        const val KEY_SEEN = "trial_seen_active"
        const val KEY_TOUCHES = "touches_shown"
    }
}
