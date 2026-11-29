package com.truckerload.data.preferences

import com.truckerload.domain.notifications.QuietHours
import com.truckerload.domain.units.DistanceUnit
import com.truckerload.domain.week.WeekStartDay

/**
 * Settings screen fields read from one DataStore emission.
 * Defaults match the values [com.truckerload.presentation.screens.settings.SettingsScreen]
 * used to pass to each flow before the first emission.
 */
data class SettingsScreenSnapshot(
    val themeMode: AppThemeMode = AppThemeMode.SYSTEM,
    val oledDark: Boolean = false,
    val dynamicColor: Boolean = false,
    val reduceMotion: Boolean = false,
    val quietHoursEnabled: Boolean = false,
    val quietHoursStart: Int = QuietHours.toMinutes(QuietHours.DEFAULT_START_HOUR),
    val quietHoursEnd: Int = QuietHours.toMinutes(QuietHours.DEFAULT_END_HOUR),
    val notifyMissingWeek: Boolean = true,
    val notifyMaintenance: Boolean = true,
    val loadWeekStartDay: WeekStartDay = WeekStartDay.DEFAULT,
    val dieselWeekStartDay: WeekStartDay = WeekStartDay.DEFAULT,
    val explicitDistanceUnit: DistanceUnit? = null,
)
