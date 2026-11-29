package com.truckerload.domain.premium

/** The three in-app trial touches. Each is shown at most once; there are no push messages. */
enum class TrialTouch {
    /** Day 7, after a load save: the first week's numbers, no sales button. */
    WEEK_RECAP,

    /** Day 12, on a load save or analytics open: value report, honest warning, plan choice. */
    VALUE_REPORT,

    /** First open after the trial: the data is safe, Premium can come back any time. */
    TRIAL_ENDED,
}

/** What just happened in the app; touches only appear at the end of an action. */
enum class TrialEvent {
    APP_OPEN,
    LOAD_SAVED,
    ANALYTICS_OPENED,
}

/**
 * In-app reverse trial: every feature, Premium included, is open for [TRIAL_DAYS] days from
 * the first launch. Afterwards Premium screens become blurred teasers; the journal, diesel,
 * pay, backup, the basic goal and all entered data stay free.
 */
object PremiumTrialPolicy {
    /** Every feature is open this many days from the first launch. */
    const val TRIAL_DAYS = 14

    /** Touch 1 (week recap) from this trial day, after a load save. */
    const val WEEK_RECAP_DAY = 7

    /** Touch 2 (value report) from this trial day, on a load save or analytics open. */
    const val VALUE_REPORT_DAY = 12

    /**
     * Optional "Premium free until N saved loads" rule. 0 = off. With e.g. 3, every Premium
     * feature stays open until the driver has saved that many loads, even after the trial.
     */
    const val UNLOCK_UNTIL_LOAD_COUNT = 0

    /** Whole days left (14..1), or 0 when over. The clock high-water mark stops clock rollback. */
    fun daysLeft(startMs: Long, nowMs: Long, highWaterMs: Long): Int {
        if (startMs <= 0L) return 0
        val left = endsAt(startMs) - maxOf(nowMs, highWaterMs)
        return if (left <= 0L) 0 else ((left + DAY_MS - 1) / DAY_MS).toInt().coerceAtMost(TRIAL_DAYS)
    }

    /** Trial day, counting the first launch day as day 1; 0 without a start. */
    fun trialDay(startMs: Long, nowMs: Long, highWaterMs: Long): Int {
        if (startMs <= 0L) return 0
        val now = maxOf(nowMs, highWaterMs)
        return if (now < startMs) 1 else ((now - startMs) / DAY_MS).toInt() + 1
    }

    fun endsAt(startMs: Long): Long = startMs + TRIAL_DAYS * DAY_MS

    /** Milliseconds until the day count changes, so gates close on time without a restart. */
    fun msUntilChange(startMs: Long, nowMs: Long, highWaterMs: Long): Long? {
        if (daysLeft(startMs, nowMs, highWaterMs) == 0) return null
        val toNextDay = (endsAt(startMs) - maxOf(nowMs, highWaterMs)) % DAY_MS
        return if (toNextDay == 0L) DAY_MS else toNextDay
    }

    /**
     * Earliest known trial start: local prefs, Android's install time, Block Store (survives
     * reinstall), a restored backup and the oldest saved load. Zero/null values are unknown.
     */
    fun earliestStart(vararg candidates: Long?): Long =
        candidates.filterNotNull().filter { it > 0L }.minOrNull() ?: 0L

    fun loadRuleOn(limit: Int = UNLOCK_UNTIL_LOAD_COUNT): Boolean = limit > 0

    fun unlockedByLoads(loadCount: Int, limit: Int = UNLOCK_UNTIL_LOAD_COUNT): Boolean =
        loadRuleOn(limit) && loadCount < limit

    /**
     * The touch due for [event], or null. Only for an install that saw its trial running,
     * never for a subscriber, and never twice.
     */
    fun touchDue(event: TrialEvent, state: TrialState, shown: Set<TrialTouch>): TrialTouch? {
        val candidate = when {
            !state.trialSeen || state.subscribed -> null
            state.daysLeft == 0 -> TrialTouch.TRIAL_ENDED
            event == TrialEvent.APP_OPEN -> null
            state.trialDay >= VALUE_REPORT_DAY -> TrialTouch.VALUE_REPORT
            state.trialDay >= WEEK_RECAP_DAY && event == TrialEvent.LOAD_SAVED -> TrialTouch.WEEK_RECAP
            else -> null
        }
        return candidate?.takeUnless { it in shown }
    }
}

/** Where this install is in its trial. [trialSeen] = this install saw the trial running. */
data class TrialState(
    val trialDay: Int,
    val daysLeft: Int,
    val trialSeen: Boolean,
    val subscribed: Boolean,
)

/** Numbers for the touches and teasers, from the driver's own journal. */
data class TrialNumbers(
    val loads: Int = 0,
    val grossCents: Long = 0L,
    val miles: Double = 0.0,
    val dieselCents: Long = 0L,
) {
    val netAfterDieselCents: Long get() = grossCents - dieselCents

    /** Dollars per mile, or null without miles. */
    val avgRpm: Double? get() = if (miles > 0.0) grossCents / CENTS_PER_DOLLAR / miles else null
}

/** A touch claimed for display, with the driver's numbers filled in. */
data class ShownTouch(val touch: TrialTouch, val numbers: TrialNumbers, val daysLeft: Int)

private const val CENTS_PER_DOLLAR = 100.0

private const val DAY_MS = 24L * 60L * 60L * 1000L
