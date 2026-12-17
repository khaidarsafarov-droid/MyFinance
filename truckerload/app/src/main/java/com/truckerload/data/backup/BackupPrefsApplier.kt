package com.truckerload.data.backup

import android.content.Context
import androidx.core.content.edit
import com.truckerload.data.preferences.AccountIds
import com.truckerload.data.preferences.AppLanguage
import com.truckerload.data.preferences.AppThemeMode
import com.truckerload.data.preferences.AuthStore
import com.truckerload.data.preferences.RateMapPrefsStore
import com.truckerload.data.preferences.RpmThresholdsStore
import com.truckerload.data.preferences.SettingsDataStore
import com.truckerload.data.preferences.WeeklyProfitGoalStore
import com.truckerload.data.repository.WeekStartRebind
import com.truckerload.domain.model.EquipmentType
import com.truckerload.domain.notifications.QuietHours
import com.truckerload.domain.units.DisplayUnits
import com.truckerload.domain.units.DistanceUnit
import com.truckerload.domain.units.DistanceUnitPolicy
import com.truckerload.domain.week.WeekStartDay
import com.truckerload.domain.week.WeekStartRuntime
import com.truckerload.utils.AppLanguageManager

/** Restores portable prefs from [BackupAppSettings] into the active account. */
object BackupPrefsApplier {

    /** Rate map choices; a file without `rateMapPrefs` keeps the local ones. */
    fun applyRateMap(context: Context, prefs: BackupRateMapPrefs?) {
        if (prefs == null) return
        val app = context.applicationContext
        val userId = AuthStore(app).currentUserIdOrNull() ?: return
        RateMapPrefsStore(app, userId).update { prefs.toPrefs() }
    }

    /** Exact minute keys win; only files without them fall back to the 0..23-hour heuristic. */
    private suspend fun applyQuietHours(store: SettingsDataStore, settings: BackupAppSettings) {
        QuietHours.fromBackup(settings.quietHoursStartMinutes, settings.quietHoursStart)
            ?.let { store.saveQuietHoursStart(it) }
        QuietHours.fromBackup(settings.quietHoursEndMinutes, settings.quietHoursEnd)
            ?.let { store.saveQuietHoursEnd(it) }
    }

    suspend fun apply(context: Context, settings: BackupAppSettings?) {
        if (settings == null) return
        val app = context.applicationContext
        val store = SettingsDataStore(app)
        settings.themeModeOrdinal?.let {
            store.saveThemeMode(AppThemeMode.fromOrdinal(it))
        }
        settings.languageOrdinal?.let {
            val language = AppLanguage.fromOrdinal(it)
            store.saveLanguage(language)
            AppLanguageManager.setLanguage(language.tag)
        }
        settings.reduceMotion?.let { store.saveReduceMotion(it) }
        settings.oledDark?.let { store.saveOledDark(it) }
        settings.dynamicColor?.let { store.saveDynamicColor(it) }
        settings.parserAutoUpdate?.let { store.saveParserAutoUpdate(it) }
        settings.parserPriceThresholdPercent?.let { store.saveParserPriceThreshold(it) }
        settings.quietHoursEnabled?.let { store.saveQuietHoursEnabled(it) }
        applyQuietHours(store, settings)
        settings.notifyMissingWeek?.let { store.saveNotifyMissingWeek(it) }
        settings.notifyMaintenance?.let { store.saveNotifyMaintenance(it) }
        settings.lastEquipmentType?.let { name ->
            EquipmentType.fromStorage(name)?.let { store.saveLastEquipmentType(it) }
        }
        settings.loadWeekStartDay?.let { store.saveLoadWeekStartDay(WeekStartDay.fromCalendarDay(it)) }
        settings.dieselWeekStartDay?.let { store.saveDieselWeekStartDay(WeekStartDay.fromCalendarDay(it)) }
        settings.distanceUnit?.let { tag ->
            DistanceUnit.fromStored(tag)?.let { store.saveDistanceUnit(it) }
        }
        WeekStartRuntime.install(
            store.getLoadWeekStartDayOnce(),
            store.getDieselWeekStartDayOnce(),
        )
        runCatching { WeekStartRebind.rebindIfPossible(app) }
        val explicitUnit = store.getExplicitDistanceUnitOnce()
        DisplayUnits.install(
            DistanceUnitPolicy.resolve(explicitUnit, AppLanguageManager.getCurrentLanguageCode()),
        )

        val userId = AuthStore(app).currentUserIdOrNull() ?: return
        settings.weeklyProfitGoal?.takeIf { it > 0 }?.let { goal ->
            WeeklyProfitGoalStore(app, userId).save(goal)
        }
        val min = settings.rpmMinProfit
        val target = settings.rpmTargetProfit
        if (min != null && target != null) {
            RpmThresholdsStore(app, userId).save(min, target)
        } else if (min != null || target != null) {
            // Partial restore: write prefs directly when only one side is present.
            val prefs = app.getSharedPreferences(
                "truckerload_rpm_${AccountIds.sanitizeFilePart(userId)}",
                Context.MODE_PRIVATE,
            )
            prefs.edit {
                min?.let { putFloat("min_profit_threshold", it.toFloat()) }
                target?.let { putFloat("target_profit_threshold", it.toFloat()) }
            }
        }
    }
}
