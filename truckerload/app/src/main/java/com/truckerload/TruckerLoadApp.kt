package com.truckerload

import android.app.Application
import android.content.Context
import android.os.StrictMode
import android.util.Log
import com.truckerload.data.repository.JournalWriteEffects
import com.truckerload.sync.AppJournalWriteEffects
import com.truckerload.sync.MaintenanceReminderCoordinator
import com.truckerload.utils.DirectBoot
import java.util.concurrent.atomic.AtomicBoolean
import androidx.core.content.edit
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.ProcessLifecycleOwner
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.Configuration
import androidx.hilt.work.HiltWorkerFactory
import com.truckerload.BuildConfig
import com.truckerload.data.local.AppDatabase
import com.truckerload.data.local.DatabasePassphraseStore
import com.truckerload.data.local.DatabaseStartup
import com.truckerload.data.local.InstalledJournalRecovery
import com.truckerload.data.local.JournalRecoveryGate
import com.truckerload.data.local.MediaStorageMigration
import com.truckerload.data.preferences.AuthStore
import com.truckerload.data.repository.LoadPendingDeleteApplier
import com.truckerload.data.preferences.StartupRepairStore
import com.truckerload.data.preferences.TelegramTokenStore
import com.google.android.material.color.DynamicColors
import com.truckerload.data.preferences.AppThemeMode
import com.truckerload.data.preferences.SettingsDataStore
import com.truckerload.domain.units.DisplayUnits
import com.truckerload.domain.units.DistanceUnit
import com.truckerload.domain.units.DistanceUnitPolicy
import com.truckerload.domain.week.WeekStartRuntime
import com.truckerload.presentation.startup.AfterFirstFrame
import com.truckerload.presentation.theme.ThemeManager
import com.truckerload.di.UserComponentManager
import com.truckerload.sync.TelegramBotPoller
import com.truckerload.sync.TelegramSyncPolicy
import com.truckerload.sync.TelegramSyncWorker
import com.truckerload.data.premium.Day7SurveyStore
import com.truckerload.data.premium.PremiumAccess
import com.truckerload.domain.premium.Day7SurveyPolicy
import com.truckerload.sync.Day7SurveyNotifications
import com.truckerload.sync.Day7SurveyScheduler
import com.truckerload.sync.SmartNotificationWorker
import com.truckerload.utils.BackupService
import com.truckerload.utils.CrashReporting
import com.truckerload.widget.WidgetDataUpdater
import com.truckerload.widget.WidgetRefresh
import com.truckerload.widget.WidgetUpdateWorker
import com.truckerload.utils.AppLanguageManager
import com.truckerload.utils.AppLocale
import dagger.hilt.android.HiltAndroidApp
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import android.widget.Toast
import com.truckerload.utils.PdfBox

@HiltAndroidApp
class TruckerLoadApp : Application(), Configuration.Provider {

    @Inject
    lateinit var workerFactory: HiltWorkerFactory

    @Inject
    lateinit var authStore: AuthStore

    @Inject
    lateinit var settingsDataStore: SettingsDataStore

    @Inject
    lateinit var userComponentManager: UserComponentManager

    override val workManagerConfiguration: Configuration
        get() = Configuration.Builder()
            .setWorkerFactory(workerFactory)
            .build()

    // Startup work also runs when WorkManager, an alarm or a widget starts the process in
    // the background. A failure there is logged; it must not crash-loop the app.
    private val appScope = CoroutineScope(
        SupervisorJob() + Dispatchers.Main + CoroutineExceptionHandler { _, error ->
            Log.e(TAG, "Background startup task failed", error)
            CrashReporting.recordException(error)
        },
    )
    private val unlockedStart = AtomicBoolean(false)
    private var backgroundPollHandOff: Job? = null

    fun isUnlockStartDone(): Boolean = unlockedStart.get()

    override fun attachBaseContext(base: Context) {
        // Arm before super so a content provider cannot open SQLCipher first.
        // Robolectric tests open Room on the main test thread and skip the gate.
        if (!DatabasePassphraseStore.isRobolectric()) {
            JournalRecoveryGate.arm()
        }
        val wrapped = if (DirectBoot.isUserUnlocked(base)) AppLocale.wrap(base) else base
        super.attachBaseContext(wrapped)
        // Before any repository can write: journal writes refresh widgets, queue
        // backups and re-plan reminders through the app, not from data/.
        JournalWriteEffects.install(AppJournalWriteEffects(this))
    }

    override fun onCreate() {
        super.onCreate()
        enableMainThreadStrictMode()
        // Glyph lists are only needed for a PDF export. Loading them here blocked the first frame.
        appScope.launch(Dispatchers.IO) { PdfBox.init(this@TruckerLoadApp) }
        if (DirectBoot.isUserUnlocked(this)) {
            startAfterUnlock()
        }
    }

    /** Debug builds log disk reads and writes on the main thread. Tests stay quiet. */
    private fun enableMainThreadStrictMode() {
        if (!BuildConfig.DEBUG || DatabasePassphraseStore.isRobolectric()) return
        StrictMode.setThreadPolicy(
            StrictMode.ThreadPolicy.Builder()
                .detectDiskReads()
                .detectDiskWrites()
                .penaltyLog()
                .build(),
        )
    }

    /** Runs once, on the main thread, after the user unlocks credential storage. */
    fun startAfterUnlock() {
        if (!unlockedStart.compareAndSet(false, true)) return
        userComponentManager.onUserUnlocked()
        authStore.retryBootstrapAfterUnlock()
        // Before Room opens: an update can leave the session on an empty profile
        // while the previous journal is still on disk. Production runs this on IO.
        if (DatabasePassphraseStore.isRobolectric()) {
            InstalledJournalRecovery.recoverBlocking(this, authStore)
        } else {
            InstalledJournalRecovery.start(appScope, this, authStore)
            appScope.launch(Dispatchers.IO) {
                authStore.awaitReady()
                withContext(Dispatchers.Main) { startTelegramForActiveUser() }
            }
        }
        // Returns immediately. The SQLCipher open continues on Dispatchers.IO.
        DatabaseStartup.start(this, authStore)
        initializeCrashReporting()
        if (DatabasePassphraseStore.isRobolectric()) {
            // Tests replace Dispatchers.Main with UnconfinedTestDispatcher. Finishing
            // this read on that dispatcher crashes the next runTest.
            applyStartupChromeOnCaller()
        } else {
            // Theme and per-app language recreate the activity if applied after it exists.
            // Read them once, on a worker, before the first activity is created.
            applyThemeAndLanguageBeforeFirstActivity()
            appScope.launch(Dispatchers.IO) {
                authStore.awaitReady()
                WeekStartRuntime.install(
                    settingsDataStore.getLoadWeekStartDayOnce(),
                    settingsDataStore.getDieselWeekStartDayOnce(),
                )
                val unit = settingsDataStore.getExplicitDistanceUnitOnce()
                val language = settingsDataStore.getExplicitLanguageOnce()?.tag
                    ?: SettingsDataStore.readLegacyLanguageTag(this@TruckerLoadApp)
                withContext(Dispatchers.Main) {
                    DisplayUnits.install(DistanceUnitPolicy.resolve(unit, language))
                }
            }
        }
        DynamicColors.applyToActivitiesIfAvailable(this)
        if (!DatabasePassphraseStore.isRobolectric()) {
            appScope.launch(Dispatchers.IO) {
                cancelRetiredCloudWorkOnce()
                com.truckerload.data.backup.RemovedDriveSyncCleanup.runOnce(this@TruckerLoadApp)
            }
        }
        // Do not force SYSTEM here — that races the saved Light/Dark preference and can
        // recreate MainActivity in a loop with Compose's themeMode initialValue.
        if (DatabasePassphraseStore.isRobolectric()) {
            startTelegramForActiveUser()
        }
        scheduleTelegramSync()
        watchPremiumForTelegramWatchdog()
        scheduleSmartNotifications()
        WidgetUpdateWorker.syncScheduling(this)
        // UI-only work: runs after the first frame of an opened screen, never on a background wake.
        AfterFirstFrame.run(this) {
            scheduleDay7Survey()
            // One deferred widget paint at cold start; periodic worker keeps it fresh.
            WidgetUpdateWorker.refreshNow(this)
            if (!DatabasePassphraseStore.isRobolectric()) {
                runCatching { com.truckerload.share.ShareShortcutPublisher.publish(this) }
            }
        }
        refreshLoadReportingWeeks()
        ProcessLifecycleOwner.get().lifecycle.addObserver(object : DefaultLifecycleObserver {
            override fun onStart(owner: LifecycleOwner) {
                com.truckerload.presentation.auth.BiometricSession.onForeground(
                    android.os.SystemClock.elapsedRealtime(),
                )
                backgroundPollHandOff?.cancel()
                backgroundPollHandOff = null
                if (authStore.sessionKnown.value) {
                    startTelegramForActiveUser()
                }
                if (TelegramBotPoller.isRunning()) {
                    // The in-process poller owns the connection; no background chain on top.
                    TelegramSyncWorker.cancelFollowUp(this@TruckerLoadApp)
                }
                // Re-arms the safety net after a logout and login in the same process.
                syncTelegramWatchdog()
                // Every open or resume re-reads Play purchases (deduped): refunds and expiries apply fast.
                PremiumAccess.get(this@TruckerLoadApp).refreshIfStale()
                WidgetUpdateWorker.syncScheduling(this@TruckerLoadApp)
                WidgetDataUpdater.updateWidgetData(this@TruckerLoadApp)
            }

            override fun onStop(owner: LifecycleOwner) {
                com.truckerload.presentation.auth.BiometricSession.onBackground(
                    android.os.SystemClock.elapsedRealtime(),
                )
                // Keep the long-poll for a grace period. The driver often leaves this app to
                // send a text or a file in Telegram; stopping at once dropped those updates.
                // After the grace period WorkManager polls instead, so Doze can batch it.
                // The backup follow-up fires when the grace ends, so a process killed during
                // the grace (swiped away) still polls within about two minutes.
                if (TelegramBotPoller.isRunning()) {
                    TelegramSyncWorker.enqueueFollowUp(
                        this@TruckerLoadApp,
                        delaySeconds = TelegramBotPoller.BACKGROUND_GRACE_MS / 1000L,
                    )
                }
                backgroundPollHandOff?.cancel()
                backgroundPollHandOff = appScope.launch {
                    delay(TelegramBotPoller.BACKGROUND_GRACE_MS)
                    TelegramBotPoller.handOffToWorker(this@TruckerLoadApp)
                }
                WidgetRefresh.flushForHomeScreen(this@TruckerLoadApp)
                // A bot token or Premium set up on this visit, or a widget just pinned.
                syncTelegramWatchdog()
                WidgetUpdateWorker.syncScheduling(this@TruckerLoadApp)
            }
        })
        MaintenanceReminderCoordinator.enqueue(this)
    }

    /**
     * Saved Light/Dark and per-app language recreate every activity when applied
     * after [MainActivity] exists. Read them before the first activity starts.
     * Week-start stays off this path: it is account-scoped and opens [AuthStore].
     */
    private fun applyThemeAndLanguageBeforeFirstActivity() {
        val chrome = runBlocking(Dispatchers.IO) {
            val explicitLanguage = settingsDataStore.getExplicitLanguageOnce()
            val legacyTag = SettingsDataStore.readLegacyLanguageTag(this@TruckerLoadApp)
            val themeMode = runCatching { settingsDataStore.getThemeModeOnce() }
                .getOrDefault(AppThemeMode.SYSTEM)
            themeMode to (explicitLanguage?.tag ?: legacyTag)
        }
        AppLanguageManager.migrateLegacyIfNeeded(chrome.second)
        ThemeManager.apply(chrome.first)
    }

    /**
     * Robolectric publishes the session on this thread. Read the device-global theme and
     * language on a worker, then apply them here. Week-start settings are account-scoped
     * and would open [AuthStore] during [onCreate], pinning a profile before the test runs.
     */
    private fun applyStartupChromeOnCaller() {
        val chrome = runBlocking(Dispatchers.Default) {
            val explicitLanguage = settingsDataStore.getExplicitLanguageOnce()
            val legacyTag = SettingsDataStore.readLegacyLanguageTag(this@TruckerLoadApp)
            val themeMode = runCatching { settingsDataStore.getThemeModeOnce() }
                .getOrDefault(AppThemeMode.SYSTEM)
            StartupChrome(
                languageTag = explicitLanguage?.tag ?: legacyTag,
                themeMode = themeMode,
                explicitDistanceUnit = settingsDataStore.getExplicitDistanceUnitOnce(),
            )
        }
        chrome.applyOnCaller()
    }

    private data class StartupChrome(
        val languageTag: String?,
        val themeMode: AppThemeMode,
        val explicitDistanceUnit: DistanceUnit?,
    ) {
        fun applyOnCaller() {
            AppLanguageManager.migrateLegacyIfNeeded(languageTag)
            ThemeManager.apply(themeMode)
            val language = languageTag?.takeIf { it.isNotBlank() }
                ?: AppLanguageManager.getCurrentLanguageCode()
            DisplayUnits.install(DistanceUnitPolicy.resolve(explicitDistanceUnit, language))
        }
    }

    /** Starts the in-process poller only in the foreground (see [TelegramBotPoller.start]). */
    private fun startTelegramForActiveUser() {
        com.truckerload.sync.telegram.TelegramTokenHealth.install(this)
        val userId = authStore.currentUserIdOrNull() ?: return
        val tokenStore = TelegramTokenStore(this, userId)
        tokenStore.bootstrapFromBuildConfigIfEmpty()
        if (tokenStore.hasToken()) {
            TelegramBotPoller.start(this)
        }
    }

    private fun initializeCrashReporting() {
        // No crash-reporting SDK is linked. FIREBASE_CONFIGURED stays false.
    }

    private fun scheduleTelegramSync() {
        TelegramSyncWorker.enqueueEnsureService(this)
    }

    /** The 15-minute Telegram watchdog runs only for a bot token with Premium. */
    private fun syncTelegramWatchdog() {
        if (DatabasePassphraseStore.isRobolectric()) {
            runCatching { TelegramSyncWorker.scheduleWatchdog(this) }
            return
        }
        appScope.launch(Dispatchers.IO) {
            authStore.awaitReady()
            val userId = authStore.currentUserIdOrNull()
            // Null: the token key is locked (phone not unlocked yet). Keep the watchdog then.
            val hasToken: Boolean? = if (userId == null) {
                false
            } else {
                runCatching { TelegramTokenStore(this@TruckerLoadApp, userId).hasToken() }.getOrNull()
            }
            val premiumKnownLocked = PremiumAccess.get(this@TruckerLoadApp).isKnownLocked()
            val wanted = TelegramSyncPolicy.watchdogWanted(hasToken, premiumKnownLocked)
            runCatching { TelegramSyncWorker.syncWatchdog(this@TruckerLoadApp, wanted) }
        }
    }

    /** Premium turning on or off (Play answer, purchase) re-checks the watchdog. */
    private fun watchPremiumForTelegramWatchdog() {
        if (DatabasePassphraseStore.isRobolectric()) {
            syncTelegramWatchdog()
            return
        }
        appScope.launch {
            PremiumAccess.get(this@TruckerLoadApp).isSubscribed.collect { syncTelegramWatchdog() }
        }
    }

    private fun scheduleDay7Survey() {
        appScope.launch(Dispatchers.IO) {
            val store = Day7SurveyStore(this@TruckerLoadApp)
            val now = System.currentTimeMillis()
            store.ensureFirstLaunch(now)
            val delay = Day7SurveyPolicy.nextCheckDelayMillis(
                record = store.read(),
                nowMillis = now,
                premiumActive = PremiumAccess.get(this@TruckerLoadApp).isUnlocked(),
                notificationsPermitted = Day7SurveyNotifications.canPost(this@TruckerLoadApp),
            )
            if (delay == null) {
                Day7SurveyScheduler.cancel(this@TruckerLoadApp)
            } else {
                Day7SurveyScheduler.enqueue(this@TruckerLoadApp, delay)
            }
        }
    }

    private fun scheduleSmartNotifications() {
        val request = PeriodicWorkRequestBuilder<SmartNotificationWorker>(24, TimeUnit.HOURS)
            .build()
        WorkManager.getInstance(this).enqueueUniquePeriodicWork(
            "smart_notifications",
            ExistingPeriodicWorkPolicy.KEEP,
            request,
        )
    }

    /**
     * Drop leftover WorkManager jobs from the removed Ktor/Supabase cloud stack
     * so upgrades do not keep retrying missing worker classes.
     */
    private fun cancelRetiredCloudWorkOnce() {
        val prefs = getSharedPreferences(STARTUP_MIGRATIONS_PREFS, MODE_PRIVATE)
        if (prefs.getBoolean(KEY_RETIRED_CLOUD_WORK_CANCELLED, false)) return
        val wm = WorkManager.getInstance(this)
        listOf(
            "cloud_sync_oneshot",
            "cloud_sync_periodic",
            "outbound_sync_drain",
            "media_cloud_sync_oneshot",
            "media_cloud_sync_periodic",
            "push_token_registration",
            "server_telegram_inbox_oneshot",
            "server_telegram_inbox_periodic",
            // Google Drive sync (removed).
            "drive_sync_periodic",
        ).forEach { name ->
            wm.cancelUniqueWork(name)
        }
        prefs.edit { putBoolean(KEY_RETIRED_CLOUD_WORK_CANCELLED, true) }
    }

    /**
     * QUALITY_100 #76: startup backfill + orphan cleanup run on [Dispatchers.IO]
     * (never on the main thread from [onCreate]).
     *
     * Backfill success is per-user and recorded only when every step succeeds.
     */
    private fun refreshLoadReportingWeeks() {
        appScope.launch(Dispatchers.IO) {
            authStore.awaitReady()
            WeekStartRuntime.install(
                settingsDataStore.getLoadWeekStartDayOnce(),
                settingsDataStore.getDieselWeekStartDayOnce(),
            )
            val userId = authStore.currentUserIdOrNull() ?: return@launch
            val repo = userComponentManager.startSession(userId).loadRepository
            // Before anything reads photos, scans or local backups: move them to internal storage.
            runCatching {
                val db = AppDatabase.getInstance(this@TruckerLoadApp, userId)
                MediaStorageMigration.run(this@TruckerLoadApp, db.openHelper.writableDatabase)
            }.onFailure { e -> Log.e(TAG, "Media storage migration failed", e) }
            val repairStore = StartupRepairStore(this@TruckerLoadApp)
            runCatching { LoadPendingDeleteApplier.apply(repo) }
                .onFailure { e -> Log.e(TAG, "Pending load deletes failed", e) }
            BackupService.restoreLatestCompanionBackupIfEmpty(this@TruckerLoadApp)
                ?.onSuccess { message ->
                    if (!DatabasePassphraseStore.isRobolectric()) {
                        withContext(Dispatchers.Main) {
                            Toast.makeText(this@TruckerLoadApp, message, Toast.LENGTH_LONG).show()
                        }
                    }
                    WidgetUpdateWorker.refreshNow(this@TruckerLoadApp)
                }
                ?.onFailure { e ->
                    Log.e(TAG, "Companion backup restore failed", e)
                    CrashReporting.recordException(e)
                }
            if (!repairStore.isBackfillDone(userId)) {
                val puDel = runCatching { repo.backfillPuDelMillisFromStops() }
                    .onFailure { e ->
                        Log.e(TAG, "PU/DEL backfill failed", e)
                        CrashReporting.recordException(e)
                    }
                val weeks = runCatching { repo.refreshReportingWeeks() }
                    .onFailure { e ->
                        Log.e(TAG, "Reporting weeks refresh failed", e)
                        CrashReporting.recordException(e)
                    }
                if (puDel.isSuccess && weeks.isSuccess) {
                    repairStore.markBackfillDone(userId)
                    WidgetUpdateWorker.refreshNow(this@TruckerLoadApp)
                } else {
                    repairStore.markBackfillNeedsRetry(userId)
                    CrashReporting.setCustomKey("startup_backfill_user", userId)
                    CrashReporting.setCustomKey("startup_backfill_failed", true)
                }
            }
            runCatching { repo.cleanupOrphanAttachments() }
                .onFailure { e -> Log.e(TAG, "Orphan attachment cleanup failed", e) }
        }
    }

    companion object {
        private const val TAG = "TruckerLoadApp"
        private const val STARTUP_MIGRATIONS_PREFS = "startup_migrations"
        private const val KEY_RETIRED_CLOUD_WORK_CANCELLED = "retired_cloud_work_cancelled_v1"
    }
}
