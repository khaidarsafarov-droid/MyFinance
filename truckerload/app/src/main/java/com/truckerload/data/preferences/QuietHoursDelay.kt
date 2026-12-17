package com.truckerload.data.preferences

import com.truckerload.domain.notifications.QuietHours
import java.time.LocalTime

private const val MILLIS_PER_MINUTE = 60_000L

/**
 * Minutes from [nowMinutes] (minutes since midnight) until quiet hours end, or null when quiet
 * hours are off, cover the whole day, or are not active right now (7#9).
 */
fun quietMinutesLeft(nowMinutes: Int, startStored: Int, endStored: Int, enabled: Boolean): Int? {
    val start = QuietHours.normalize(startStored)
    val end = QuietHours.normalize(endStored)
    val inside = when {
        !enabled || start == end -> false
        start < end -> nowMinutes in start until end
        else -> nowMinutes >= start || nowMinutes < end
    }
    return if (inside) (end - nowMinutes + QuietHours.MINUTES_IN_DAY) % QuietHours.MINUTES_IN_DAY else null
}

/** How long a one-off reminder should wait for quiet hours to end; null means post now. */
suspend fun SettingsDataStore.quietDelayMillis(now: LocalTime = LocalTime.now()): Long? = quietMinutesLeft(
    nowMinutes = now.hour * QuietHours.MINUTES_PER_HOUR + now.minute,
    startStored = getQuietHoursStartOnce(),
    endStored = getQuietHoursEndOnce(),
    enabled = getQuietHoursEnabledOnce(),
)?.let { it * MILLIS_PER_MINUTE }
