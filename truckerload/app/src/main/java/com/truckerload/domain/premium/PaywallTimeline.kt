package com.truckerload.domain.premium

/**
 * Day numbers for the store-trial timeline and the local reminder.
 *
 * A 14-day trial is Today / Day 12 / Day 14. A 7-day trial is Today / Day 5 / Day 7.
 * The reminder is always [REMINDER_LEAD_DAYS] before the plan starts. Month and year
 * phases are not a fixed day count, so the timeline stays hidden.
 */
data class PaywallTimeline(val trialDays: Int, val reminderDay: Int)

object PaywallTimelinePlanner {
    /** Days before the store trial ends. 14 → day 12, 7 → day 5. */
    const val REMINDER_LEAD_DAYS = 2

    fun fromPeriod(iso: String?): PaywallTimeline? {
        val days = wholeDays(TrialPeriod.parse(iso))?.takeIf { it > REMINDER_LEAD_DAYS } ?: return null
        return PaywallTimeline(trialDays = days, reminderDay = days - REMINDER_LEAD_DAYS)
    }

    /** Exact day count for a day or week phase. Null for months, years, and blank periods. */
    fun wholeDays(period: TrialPeriod?): Int? = when (period?.unit) {
        TrialPeriodUnit.DAYS -> period.count
        TrialPeriodUnit.WEEKS -> period.count * DAYS_PER_WEEK
        TrialPeriodUnit.MONTHS, TrialPeriodUnit.YEARS, null -> null
    }

    private const val DAYS_PER_WEEK = 7
}
