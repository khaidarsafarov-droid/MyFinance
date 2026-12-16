@file:Suppress("ktlint")

package com.truckerload.data.preferences

import android.content.Context
import androidx.core.content.edit as editShared
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.truckerload.domain.model.EquipmentType
import com.truckerload.domain.notifications.QuietHours
import com.truckerload.domain.units.DistanceUnit
import com.truckerload.domain.week.WeekStartDay
import com.truckerload.utils.AppLanguageManager
import java.security.SecureRandom
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.settingsDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "truckerload_settings",
    corruptionHandler = replaceCorruptedPreferences,
)

private val KEY_FIRST_RUN = booleanPreferencesKey("is_first_run")
private val KEY_TELEGRAM_CHAT_ID = longPreferencesKey("telegram_chat_id")
private val KEY_TELEGRAM_CHAT_ID_LEGACY_CLAIMED = booleanPreferencesKey("telegram_chat_id_legacy_claimed")
private val KEY_TELEGRAM_PAIRING_CODE = stringPreferencesKey("telegram_pairing_code")
private const val PAIRING_CODE_ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"
private const val PAIRING_CODE_LENGTH = 8
private val KEY_TELEGRAM_UPDATE_OFFSET = longPreferencesKey("telegram_last_update_offset")
private val KEY_THEME_MODE = intPreferencesKey("app_theme_mode")
private val KEY_LANGUAGE = intPreferencesKey("app_language")
private val KEY_PARSER_AUTO_UPDATE = booleanPreferencesKey("parser_auto_update")
private val KEY_PARSER_PRICE_THRESHOLD = floatPreferencesKey("parser_price_threshold_percent")
private val KEY_REDUCE_MOTION = booleanPreferencesKey("reduce_motion")
private val KEY_OLED_DARK = booleanPreferencesKey("oled_dark")
private val KEY_DYNAMIC_COLOR = booleanPreferencesKey("dynamic_color")
private val KEY_QUIET_HOURS_ENABLED = booleanPreferencesKey("quiet_hours_enabled")
private val KEY_QUIET_HOURS_START = intPreferencesKey("quiet_hours_start")
private const val QUIET_START_MINUTES = "quiet_hours_start_min"
private const val QUIET_END_MINUTES = "quiet_hours_end_min"
private val KEY_QUIET_HOURS_END = intPreferencesKey("quiet_hours_end")
private val KEY_NOTIFY_MISSING_WEEK = booleanPreferencesKey("notify_missing_week")
private val KEY_NOTIFY_MAINTENANCE = booleanPreferencesKey("notify_maintenance")
private val KEY_LOAD_WEEK_START_DAY = intPreferencesKey("load_week_start_day")
private val KEY_DIESEL_WEEK_START_DAY = intPreferencesKey("diesel_week_start_day")
private val KEY_DISTANCE_UNIT = stringPreferencesKey("distance_unit")

class SettingsDataStore(context: Context) {

    private val appContext = context.applicationContext

    companion object {
        private const val SYNC_PREFS_NAME = "truckerload_settings_sync"
        private const val KEY_LANGUAGE_TAG = "app_language_tag"

        fun readLegacyLanguageTag(context: Context): String? {
            return context.applicationContext
                .getSharedPreferences(SYNC_PREFS_NAME, Context.MODE_PRIVATE)
                .getString(KEY_LANGUAGE_TAG, null)
        }

        fun readStoredLanguage(context: Context): AppLanguage {
            val tag = readLegacyLanguageTag(context)
            return if (tag.isNullOrBlank()) {
                AppLanguage.fromTag(AppLanguageManager.getCurrentLanguageCode())
            } else {
                AppLanguage.fromTag(tag)
            }
        }
    }

    private fun accountPart(): String? =
        AuthStore(appContext).currentUserIdOrNull()?.let(AccountIds::sanitizeFilePart)

    private fun boolKey(base: String, account: String?) =
        booleanPreferencesKey(if (account != null) "${base}_$account" else base)

    private fun intKey(base: String, account: String?) =
        intPreferencesKey(if (account != null) "${base}_$account" else base)

    private fun floatKey(base: String, account: String?) =
        floatPreferencesKey(if (account != null) "${base}_$account" else base)

    val isFirstRun: Flow<Boolean> = appContext.settingsDataStore.data.map { prefs ->
        prefs[KEY_FIRST_RUN] ?: true
    }

    val telegramChatId: Flow<Long?> = appContext.settingsDataStore.data.map { prefs ->
        prefs[KEY_TELEGRAM_CHAT_ID]
    }

    // Device-global UX
    val themeMode: Flow<AppThemeMode> = appContext.settingsDataStore.data.map { prefs ->
        AppThemeMode.fromOrdinal(prefs[KEY_THEME_MODE] ?: AppThemeMode.SYSTEM.ordinal)
    }

    val language: Flow<AppLanguage> = appContext.settingsDataStore.data.map { prefs ->
        prefs[KEY_LANGUAGE]?.let { AppLanguage.fromOrdinal(it) }
            ?: AppLanguage.fromTag(AppLanguageManager.getCurrentLanguageCode())
    }

    val reduceMotion: Flow<Boolean> = appContext.settingsDataStore.data.map { prefs ->
        prefs[KEY_REDUCE_MOTION] ?: false
    }

    val oledDark: Flow<Boolean> = appContext.settingsDataStore.data.map { prefs ->
        prefs[KEY_OLED_DARK] ?: false
    }

    /** Material You dynamic color. Off by default so the brand palette stays consistent. */
    val dynamicColor: Flow<Boolean> = appContext.settingsDataStore.data.map { prefs ->
        prefs[KEY_DYNAMIC_COLOR] ?: false
    }

    // FIX Stage3: account-scoped parser / quiet hours / notify / share-path
    val parserAutoUpdate: Flow<Boolean> = appContext.settingsDataStore.data.map { prefs ->
        accountScopedBool(prefs, "parser_auto_update", KEY_PARSER_AUTO_UPDATE, default = true)
    }

    val parserPriceThreshold: Flow<Double> = appContext.settingsDataStore.data.map { prefs ->
        val account = accountPart()
        val scoped = prefs[floatKey("parser_price_threshold_percent", account)]?.toDouble()
        scoped ?: prefs[KEY_PARSER_PRICE_THRESHOLD]?.toDouble() ?: 1.0
    }

    val quietHoursEnabled: Flow<Boolean> = appContext.settingsDataStore.data.map { prefs ->
        accountScopedBool(prefs, "quiet_hours_enabled", KEY_QUIET_HOURS_ENABLED, default = false)
    }

    val quietHoursStart: Flow<Int> = appContext.settingsDataStore.data.map { prefs ->
        quietMinutes(prefs, start = true)
    }

    val quietHoursEnd: Flow<Int> = appContext.settingsDataStore.data.map { prefs ->
        quietMinutes(prefs, start = false)
    }

    val notifyMissingWeek: Flow<Boolean> = appContext.settingsDataStore.data.map { prefs ->
        accountScopedBool(prefs, "notify_missing_week", KEY_NOTIFY_MISSING_WEEK, default = true)
    }

    val notifyMaintenance: Flow<Boolean> = appContext.settingsDataStore.data.map { prefs ->
        accountScopedBool(prefs, "notify_maintenance", KEY_NOTIFY_MAINTENANCE, default = true)
    }

    val loadWeekStartDay: Flow<WeekStartDay> = appContext.settingsDataStore.data.map { prefs ->
        WeekStartDay.fromCalendarDay(
            accountScopedInt(
                prefs,
                "load_week_start_day",
                KEY_LOAD_WEEK_START_DAY,
                default = WeekStartDay.DEFAULT.calendarDay,
            ),
        )
    }

    val dieselWeekStartDay: Flow<WeekStartDay> = appContext.settingsDataStore.data.map { prefs ->
        WeekStartDay.fromCalendarDay(
            accountScopedInt(
                prefs,
                "diesel_week_start_day",
                KEY_DIESEL_WEEK_START_DAY,
                default = WeekStartDay.DEFAULT.calendarDay,
            ),
        )
    }

    /** One read of the settings screen fields. Keys and defaults match the individual flows. */
    val screenSnapshot: Flow<SettingsScreenSnapshot> = appContext.settingsDataStore.data.map { prefs ->
        readScreenSnapshot(prefs)
    }

    fun readScreenSnapshot(prefs: Preferences): SettingsScreenSnapshot = SettingsScreenSnapshot(
        themeMode = AppThemeMode.fromOrdinal(prefs[KEY_THEME_MODE] ?: AppThemeMode.SYSTEM.ordinal),
        oledDark = prefs[KEY_OLED_DARK] ?: false,
        dynamicColor = prefs[KEY_DYNAMIC_COLOR] ?: false,
        reduceMotion = prefs[KEY_REDUCE_MOTION] ?: false,
        quietHoursEnabled = accountScopedBool(prefs, "quiet_hours_enabled", KEY_QUIET_HOURS_ENABLED, false),
        quietHoursStart = quietMinutes(prefs, start = true),
        quietHoursEnd = quietMinutes(prefs, start = false),
        notifyMissingWeek = accountScopedBool(prefs, "notify_missing_week", KEY_NOTIFY_MISSING_WEEK, true),
        notifyMaintenance = accountScopedBool(prefs, "notify_maintenance", KEY_NOTIFY_MAINTENANCE, true),
        loadWeekStartDay = WeekStartDay.fromCalendarDay(
            accountScopedInt(
                prefs,
                "load_week_start_day",
                KEY_LOAD_WEEK_START_DAY,
                WeekStartDay.DEFAULT.calendarDay,
            ),
        ),
        dieselWeekStartDay = WeekStartDay.fromCalendarDay(
            accountScopedInt(
                prefs,
                "diesel_week_start_day",
                KEY_DIESEL_WEEK_START_DAY,
                WeekStartDay.DEFAULT.calendarDay,
            ),
        ),
        explicitDistanceUnit = DistanceUnit.fromStored(prefs[KEY_DISTANCE_UNIT]),
    )

    private fun accountScopedBool(
        prefs: Preferences,
        base: String,
        legacy: Preferences.Key<Boolean>,
        default: Boolean,
    ): Boolean {
        val account = accountPart()
        if (account != null) {
            prefs[boolKey(base, account)]?.let { return it }
            // One-shot read of legacy global value (not for share_path privacy).
            return prefs[legacy] ?: default
        }
        return prefs[legacy] ?: default
    }

    /** Quiet-hours bound in minutes: exact minute keys win, else the legacy hour key is converted once. */
    private fun quietMinutes(prefs: Preferences, start: Boolean): Int {
        val account = accountPart()
        val exact = prefs[intKey(if (start) QUIET_START_MINUTES else QUIET_END_MINUTES, account)]
        if (exact != null) return QuietHours.normalize(exact)
        val legacy = if (start) {
            accountScopedInt(prefs, "quiet_hours_start", KEY_QUIET_HOURS_START, QuietHours.DEFAULT_START_HOUR)
        } else {
            accountScopedInt(prefs, "quiet_hours_end", KEY_QUIET_HOURS_END, QuietHours.DEFAULT_END_HOUR)
        }
        return QuietHours.fromLegacyStorage(legacy)
    }

    private fun accountScopedInt(
        prefs: Preferences,
        base: String,
        legacy: Preferences.Key<Int>,
        default: Int,
    ): Int {
        val account = accountPart()
        if (account != null) {
            prefs[intKey(base, account)]?.let { return it }
            return prefs[legacy] ?: default
        }
        return prefs[legacy] ?: default
    }

    suspend fun isFirstRunOnce(): Boolean = isFirstRun.first()

    suspend fun getTelegramChatIdOnce(): Long? {
        val userId = AuthStore(appContext).currentUserIdOrNull()
        if (userId != null) {
            val key = longPreferencesKey("telegram_chat_id_${AccountIds.sanitizeFilePart(userId)}")
            val prefs = appContext.settingsDataStore.data.first()
            prefs[key]?.let { return it }
            // FIX: one-shot migrate — clear global so later accounts do not inherit the same chat
            if (prefs[KEY_TELEGRAM_CHAT_ID_LEGACY_CLAIMED] == true) return null
            val legacy = prefs[KEY_TELEGRAM_CHAT_ID] ?: return null
            appContext.settingsDataStore.edit { editPrefs ->
                editPrefs[key] = legacy
                editPrefs.remove(KEY_TELEGRAM_CHAT_ID)
                editPrefs[KEY_TELEGRAM_CHAT_ID_LEGACY_CLAIMED] = true
            }
            return legacy
        }
        return telegramChatId.first()
    }

    suspend fun markFirstRunComplete() {
        appContext.settingsDataStore.edit { prefs ->
            prefs[KEY_FIRST_RUN] = false
        }
    }

    suspend fun saveTelegramChatId(chatId: Long) {
        val userId = AuthStore(appContext).currentUserIdOrNull()
        appContext.settingsDataStore.edit { prefs ->
            if (userId != null) {
                prefs[longPreferencesKey("telegram_chat_id_${AccountIds.sanitizeFilePart(userId)}")] = chatId
            } else {
                prefs[KEY_TELEGRAM_CHAT_ID] = chatId
            }
        }
    }

    /** Paired chat of the device profile, for UI; [getTelegramChatIdOnce] does the legacy migration. */
    fun observeTelegramChatId(): Flow<Long?> {
        val userId = AuthStore(appContext).currentUserIdOrNull()
        return appContext.settingsDataStore.data.map { prefs ->
            val scoped = userId?.let {
                prefs[longPreferencesKey("telegram_chat_id_${AccountIds.sanitizeFilePart(it)}")]
            }
            scoped ?: prefs[KEY_TELEGRAM_CHAT_ID]?.takeUnless { prefs[KEY_TELEGRAM_CHAT_ID_LEGACY_CLAIMED] == true }
        }
    }

    suspend fun clearTelegramChatId() {
        val userId = AuthStore(appContext).currentUserIdOrNull()
        appContext.settingsDataStore.edit { prefs ->
            if (userId != null) {
                prefs.remove(longPreferencesKey("telegram_chat_id_${AccountIds.sanitizeFilePart(userId)}"))
                prefs[KEY_TELEGRAM_CHAT_ID_LEGACY_CLAIMED] = true
            }
            prefs.remove(KEY_TELEGRAM_CHAT_ID)
            prefs.remove(KEY_TELEGRAM_PAIRING_CODE)
        }
    }

    /**
     * Copies the paired chat and getUpdates offset onto [targetUserId] when that
     * account has none yet. Used when an update opened an empty profile beside an
     * older journal. Does not overwrite a chat the target already paired.
     */
    internal suspend fun copyTelegramLinkIfTargetEmpty(sourceUserId: String?, targetUserId: String) {
        if (sourceUserId == targetUserId) return
        val targetPart = AccountIds.sanitizeFilePart(targetUserId)
        val targetChat = longPreferencesKey("telegram_chat_id_$targetPart")
        val targetOffset = longPreferencesKey("telegram_last_update_offset_$targetPart")
        appContext.settingsDataStore.edit { prefs ->
            if (prefs[targetChat] == null) {
                chatIdFor(prefs, sourceUserId)?.let { prefs[targetChat] = it }
            }
            if (prefs[targetOffset] == null) {
                offsetFor(prefs, sourceUserId)?.let { prefs[targetOffset] = it }
            }
        }
    }

    private fun chatIdFor(prefs: Preferences, userId: String?): Long? {
        if (userId == null) return prefs[KEY_TELEGRAM_CHAT_ID]
        return prefs[longPreferencesKey("telegram_chat_id_${AccountIds.sanitizeFilePart(userId)}")]
    }

    private fun offsetFor(prefs: Preferences, userId: String?): Long? {
        if (userId == null) return prefs[KEY_TELEGRAM_UPDATE_OFFSET]
        return prefs[longPreferencesKey("telegram_last_update_offset_${AccountIds.sanitizeFilePart(userId)}")]
    }

    /**
     * Copies every account-scoped setting (week start, quiet hours, notify flags)
     * onto [targetUserId] when that key is still absent.
     */
    internal suspend fun copyAccountPreferencesIfTargetEmpty(sourceUserId: String, targetUserId: String) {
        val sourcePart = AccountIds.sanitizeFilePart(sourceUserId)
        val targetPart = AccountIds.sanitizeFilePart(targetUserId)
        if (sourcePart == targetPart) return
        val suffix = "_$sourcePart"
        appContext.settingsDataStore.edit { prefs ->
            val existing = prefs.asMap().keys.map { it.name }.toMutableSet()
            for ((key, value) in prefs.asMap().entries.toList()) {
                if (!key.name.endsWith(suffix)) continue
                val renamed = key.name.removeSuffix(suffix) + "_$targetPart"
                if (!existing.add(renamed)) continue
                when (value) {
                    is Boolean -> prefs[booleanPreferencesKey(renamed)] = value
                    is Int -> prefs[intPreferencesKey(renamed)] = value
                    is Long -> prefs[longPreferencesKey(renamed)] = value
                    is Float -> prefs[floatPreferencesKey(renamed)] = value
                    is String -> prefs[stringPreferencesKey(renamed)] = value
                    is Set<*> -> prefs[stringSetPreferencesKey(renamed)] =
                        value.filterIsInstance<String>().toSet()
                }
            }
        }
    }

    /**
     * Optional `/start <code>` payload. The Telegram Start button pairs without it.
     * Rotated by [consumeTelegramPairingCode] and [clearTelegramChatId].
     */
    suspend fun getOrCreateTelegramPairingCode(): String {
        appContext.settingsDataStore.data.first()[KEY_TELEGRAM_PAIRING_CODE]?.let { return it }
        var code = ""
        appContext.settingsDataStore.edit { prefs ->
            code = prefs[KEY_TELEGRAM_PAIRING_CODE] ?: newPairingCode().also {
                prefs[KEY_TELEGRAM_PAIRING_CODE] = it
            }
        }
        return code
    }

    /** True (and the code is rotated) when [candidate] matches the current pairing code. */
    suspend fun consumeTelegramPairingCode(candidate: String): Boolean {
        val normalized = candidate.trim().uppercase()
        if (normalized.isEmpty()) return false
        var matched = false
        appContext.settingsDataStore.edit { prefs ->
            if (prefs[KEY_TELEGRAM_PAIRING_CODE] == normalized) {
                matched = true
                prefs.remove(KEY_TELEGRAM_PAIRING_CODE)
            }
        }
        return matched
    }

    private fun newPairingCode(): String {
        val random = SecureRandom()
        return String(CharArray(PAIRING_CODE_LENGTH) { PAIRING_CODE_ALPHABET[random.nextInt(PAIRING_CODE_ALPHABET.length)] })
    }

    /** Next offset for getUpdates (last processed update_id + 1). Scoped per active account. */
    suspend fun getLastUpdateOffset(): Long {
        val userId = AuthStore(appContext).currentUserIdOrNull()
        if (userId != null) {
            val key = longPreferencesKey("telegram_last_update_offset_${AccountIds.sanitizeFilePart(userId)}")
            val scoped = appContext.settingsDataStore.data.first()[key]
            // FIX: never fall back to global offset — that skipped updates for new accounts
            return scoped ?: 0L
        }
        return appContext.settingsDataStore.data.first()[KEY_TELEGRAM_UPDATE_OFFSET] ?: 0L
    }

    suspend fun saveLastUpdateOffset(offset: Long) {
        val safe = offset.coerceAtLeast(0L)
        val userId = AuthStore(appContext).currentUserIdOrNull()
        appContext.settingsDataStore.edit { prefs ->
            if (userId != null) {
                prefs[longPreferencesKey("telegram_last_update_offset_${AccountIds.sanitizeFilePart(userId)}")] = safe
            } else {
                prefs[KEY_TELEGRAM_UPDATE_OFFSET] = safe
            }
        }
    }

    suspend fun getThemeModeOnce(): AppThemeMode = themeMode.first()

    suspend fun getLanguageOnce(): AppLanguage =
        getExplicitLanguageOnce()
            ?: AppLanguage.fromTag(AppLanguageManager.getCurrentLanguageCode())

    suspend fun getExplicitLanguageOnce(): AppLanguage? {
        val ordinal = appContext.settingsDataStore.data.first()[KEY_LANGUAGE] ?: return null
        return AppLanguage.fromOrdinal(ordinal)
    }

    /** "System language": forget the in-app choice (and the old prefs tag) so the phone's language wins. */
    suspend fun clearLanguage() {
        appContext.settingsDataStore.edit { prefs -> prefs.remove(KEY_LANGUAGE) }
        appContext.getSharedPreferences(SYNC_PREFS_NAME, Context.MODE_PRIVATE).editShared { remove(KEY_LANGUAGE_TAG) }
    }

    suspend fun saveLanguage(language: AppLanguage) {
        appContext.settingsDataStore.edit { prefs ->
            prefs[KEY_LANGUAGE] = language.ordinal
        }
    }

    /** Null until the driver picks Miles or Kilometers. Language must not write this. */
    suspend fun getExplicitDistanceUnitOnce(): DistanceUnit? =
        DistanceUnit.fromStored(appContext.settingsDataStore.data.first()[KEY_DISTANCE_UNIT])

    suspend fun saveDistanceUnit(unit: DistanceUnit) {
        appContext.settingsDataStore.edit { prefs ->
            prefs[KEY_DISTANCE_UNIT] = unit.storageTag
        }
    }

    /** Test helper. Removing the key means the driver has made no choice. */
    internal suspend fun clearExplicitDistanceUnit() {
        appContext.settingsDataStore.edit { prefs ->
            prefs.remove(KEY_DISTANCE_UNIT)
        }
    }

    /** Test helper. Removing the key restores "follow the system language". */
    internal suspend fun clearExplicitLanguage() {
        appContext.settingsDataStore.edit { prefs ->
            prefs.remove(KEY_LANGUAGE)
        }
    }

    suspend fun saveThemeMode(mode: AppThemeMode) {
        appContext.settingsDataStore.edit { prefs ->
            prefs[KEY_THEME_MODE] = mode.ordinal
        }
    }

    suspend fun getParserAutoUpdateOnce(): Boolean = parserAutoUpdate.first()

    suspend fun getParserPriceThresholdOnce(): Double = parserPriceThreshold.first()

    suspend fun saveParserAutoUpdate(enabled: Boolean) {
        val account = accountPart()
        appContext.settingsDataStore.edit { prefs ->
            prefs[boolKey("parser_auto_update", account)] = enabled
        }
    }

    suspend fun saveParserPriceThreshold(percent: Double) {
        val account = accountPart()
        appContext.settingsDataStore.edit { prefs ->
            prefs[floatKey("parser_price_threshold_percent", account)] = percent.toFloat()
        }
    }

    suspend fun getReduceMotionOnce(): Boolean = reduceMotion.first()

    suspend fun saveReduceMotion(enabled: Boolean) {
        appContext.settingsDataStore.edit { prefs ->
            prefs[KEY_REDUCE_MOTION] = enabled
        }
    }

    suspend fun getOledDarkOnce(): Boolean = oledDark.first()

    suspend fun saveOledDark(enabled: Boolean) {
        appContext.settingsDataStore.edit { prefs ->
            prefs[KEY_OLED_DARK] = enabled
        }
    }

    suspend fun getDynamicColorOnce(): Boolean = dynamicColor.first()

    suspend fun saveDynamicColor(enabled: Boolean) {
        appContext.settingsDataStore.edit { prefs ->
            prefs[KEY_DYNAMIC_COLOR] = enabled
        }
    }

    suspend fun getQuietHoursEnabledOnce(): Boolean = quietHoursEnabled.first()

    suspend fun saveQuietHoursEnabled(enabled: Boolean) {
        val account = accountPart()
        appContext.settingsDataStore.edit { prefs ->
            prefs[boolKey("quiet_hours_enabled", account)] = enabled
        }
    }

    suspend fun getQuietHoursStartOnce(): Int = quietHoursStart.first()

    /** [minutes] is minutes from midnight (0..1439). */
    suspend fun saveQuietHoursStart(minutes: Int) {
        val account = accountPart()
        appContext.settingsDataStore.edit { prefs ->
            prefs[intKey(QUIET_START_MINUTES, account)] = QuietHours.normalize(minutes)
        }
    }

    suspend fun getQuietHoursEndOnce(): Int = quietHoursEnd.first()

    /** [minutes] is minutes from midnight (0..1439). */
    suspend fun saveQuietHoursEnd(minutes: Int) {
        val account = accountPart()
        appContext.settingsDataStore.edit { prefs ->
            prefs[intKey(QUIET_END_MINUTES, account)] = QuietHours.normalize(minutes)
        }
    }

    suspend fun getNotifyMissingWeekOnce(): Boolean = notifyMissingWeek.first()

    suspend fun saveNotifyMissingWeek(enabled: Boolean) {
        val account = accountPart()
        appContext.settingsDataStore.edit { prefs ->
            prefs[boolKey("notify_missing_week", account)] = enabled
        }
    }

    suspend fun getNotifyMaintenanceOnce(): Boolean = notifyMaintenance.first()

    suspend fun getLoadWeekStartDayOnce(): WeekStartDay = loadWeekStartDay.first()

    suspend fun saveLoadWeekStartDay(day: WeekStartDay) {
        val account = accountPart()
        appContext.settingsDataStore.edit { prefs ->
            prefs[intKey("load_week_start_day", account)] = day.calendarDay
        }
    }

    suspend fun getDieselWeekStartDayOnce(): WeekStartDay = dieselWeekStartDay.first()

    suspend fun saveDieselWeekStartDay(day: WeekStartDay) {
        val account = accountPart()
        appContext.settingsDataStore.edit { prefs ->
            prefs[intKey("diesel_week_start_day", account)] = day.calendarDay
        }
    }

    suspend fun saveNotifyMaintenance(enabled: Boolean) {
        val account = accountPart()
        appContext.settingsDataStore.edit { prefs ->
            prefs[boolKey("notify_maintenance", account)] = enabled
        }
    }

    fun lastEquipmentType(): Flow<EquipmentType?> = appContext.settingsDataStore.data.map { prefs ->
        EquipmentType.fromStorage(prefs[stringKey("last_equipment_type", accountPart())])
    }

    suspend fun getLastEquipmentTypeOnce(): EquipmentType? = lastEquipmentType().first()

    suspend fun saveLastEquipmentType(type: EquipmentType) {
        val account = accountPart()
        appContext.settingsDataStore.edit { prefs ->
            prefs[stringKey("last_equipment_type", account)] = type.name
        }
    }

    private fun stringKey(base: String, account: String?) =
        stringPreferencesKey(if (account != null) "${base}_$account" else base)
}
