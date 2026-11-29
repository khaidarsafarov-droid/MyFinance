package com.truckerload.domain.notifications

/**
 * Quiet hours. Stored values of 0..23 are legacy clock hours (treated as HH:00);
 * 24..1439 are minutes from midnight, so 22:30 is 1350.
 */
object QuietHours {
    const val MINUTES_PER_HOUR = 60
    const val MINUTES_IN_DAY = 24 * MINUTES_PER_HOUR
    const val DEFAULT_START_HOUR = 22
    const val DEFAULT_END_HOUR = 7

    fun toMinutes(stored: Int): Int = when {
        stored in 0..23 -> stored * MINUTES_PER_HOUR
        else -> stored.coerceIn(0, MINUTES_IN_DAY - 1)
    }

    fun isActive(nowHourOrMinutes: Int, startHourOrMinutes: Int, endHourOrMinutes: Int, enabled: Boolean): Boolean {
        if (!enabled) return false
        val now = toMinutes(nowHourOrMinutes)
        val start = toMinutes(startHourOrMinutes)
        val end = toMinutes(endHourOrMinutes)
        return when {
            start == end -> true
            start < end -> now in start until end
            else -> now >= start || now < end
        }
    }

    fun label(stored: Int): String {
        val minutes = toMinutes(stored)
        return String.format(
            java.util.Locale.US,
            "%02d:%02d",
            minutes / MINUTES_PER_HOUR,
            minutes % MINUTES_PER_HOUR,
        )
    }
}
