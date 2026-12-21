@file:Suppress("ktlint")

package com.truckerload.presentation

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.os.SystemClock
import android.os.Trace
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.core.app.NotificationManagerCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.truckerload.R
import com.truckerload.data.local.DatabaseStartup
import com.truckerload.data.local.DbState
import com.truckerload.data.preferences.AppThemeMode
import com.truckerload.data.preferences.AuthStore
import com.truckerload.data.preferences.SettingsDataStore
import com.truckerload.domain.week.WeekStartRuntime
import com.truckerload.data.preferences.StartupRepairStore
import com.truckerload.data.preferences.TelegramTokenStore
import com.truckerload.data.preferences.UserProfileStore
import com.truckerload.data.repository.LoadRepository
import com.truckerload.di.UserComponent
import com.truckerload.di.UserComponentManager
import com.truckerload.utils.CrashReporting
import com.truckerload.presentation.components.AutoRestoreDialog
import com.truckerload.presentation.components.LegacyAbsorbDialog
import com.truckerload.sync.SessionTeardown
import com.truckerload.presentation.navigation.AuthNavHost
import com.truckerload.presentation.navigation.NavGraph
import com.truckerload.presentation.navigation.OnboardingGateViewModel
import androidx.hilt.navigation.compose.hiltViewModel
import com.truckerload.presentation.startup.DatabaseStartupFailed
import com.truckerload.presentation.startup.DatabaseStartupLoading
import com.truckerload.presentation.theme.TruckerLoadTheme
import com.truckerload.presentation.auth.BiometricSession
import com.truckerload.sync.TelegramBotPoller
import com.truckerload.utils.AppLocale
import com.truckerload.utils.FeedbackManager
import com.truckerload.widget.WidgetDataUpdater
import com.truckerload.widget.WidgetDeepLink
import com.truckerload.widget.WidgetRefresh
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@AndroidEntryPoint
class MainActivity : AppCompatActivity() {

    @Inject
    lateinit var settingsDataStore: SettingsDataStore

    @Inject
    lateinit var authStore: AuthStore

    @Inject
    lateinit var userProfileStore: UserProfileStore

    @Inject
    lateinit var userComponentManager: UserComponentManager

    override fun attachBaseContext(base: Context) {
        super.attachBaseContext(AppLocale.wrap(base))
    }

    private var deepLinkRoute by mutableStateOf<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        handleIncomingIntent(intent)
        WidgetDataUpdater.updateWidgetData(applicationContext)
        enableEdgeToEdge()
        FeedbackManager.init(applicationContext)

        setContent {
            var session by remember { mutableStateOf<UserComponent?>(null) }
            var sessionReady by remember { mutableStateOf(false) }
            val sessionKnown by authStore.sessionKnown.collectAsStateWithLifecycle()
            val isLoggedIn by authStore.isLoggedIn.collectAsStateWithLifecycle()
            val userId by authStore.userId.collectAsStateWithLifecycle()
            val dbState by DatabaseStartup.state.collectAsStateWithLifecycle()

            // Session setup overlaps the SQLCipher open. Waiting for [DbState.Ready]
            // first left a second spinner after the journal was already open.
            LaunchedEffect(sessionKnown, isLoggedIn, userId) {
                if (!sessionKnown) {
                    sessionReady = false
                    return@LaunchedEffect
                }
                if (isLoggedIn && !userId.isNullOrBlank()) {
                    val activeUserId = userId as String
                    val needsRebuild = session == null || session?.userId != activeUserId
                    if (needsRebuild) {
                        BiometricSession.unlockedThisProcess = false
                        session = null
                        sessionReady = false
                        val deps = withContext(Dispatchers.IO) {
                            WeekStartRuntime.install(
                                settingsDataStore.getLoadWeekStartDayOnce(),
                                settingsDataStore.getDieselWeekStartDayOnce(),
                            )
                            userComponentManager.startSession(activeUserId)
                        }
                        session = deps
                        TelegramBotPoller.stopForLogout(applicationContext)
                        // GB-137 area 3 #12: SecurePreferences reads stay off the main thread.
                        val hasToken = withContext(Dispatchers.IO) {
                            val tokenStore = TelegramTokenStore(applicationContext, activeUserId)
                            tokenStore.bootstrapFromBuildConfigIfEmpty()
                            tokenStore.hasToken()
                        }
                        if (hasToken) {
                            TelegramBotPoller.start(applicationContext)
                        }
                        sessionReady = true
                        withContext(Dispatchers.IO) {
                            com.truckerload.data.auth.SilentAuthRestorer.restore(
                                context = applicationContext,
                                authStore = authStore,
                                userProfileStore = userProfileStore,
                            )
                            runCatching {
                                runSessionRepairsIfNeeded(activeUserId, deps.loadRepository)
                            }.onFailure { e ->
                                android.util.Log.w("MainActivity", "Load repair failed", e)
                            }
                        }
                    } else {
                        sessionReady = true
                    }
                } else {
                    BiometricSession.unlockedThisProcess = false
                    SessionTeardown.beforeLogout(applicationContext)
                    userComponentManager.endSession()
                    session = null
                    sessionReady = true
                }
            }

            val themeMode by settingsDataStore.themeMode.collectAsStateWithLifecycle(
                initialValue = AppThemeMode.SYSTEM,
            )
            val oledDark by settingsDataStore.oledDark.collectAsStateWithLifecycle(
                initialValue = false,
            )
            val dynamicColor by settingsDataStore.dynamicColor.collectAsStateWithLifecycle(
                initialValue = false,
            )
            val reduceMotionPref by settingsDataStore.reduceMotion.collectAsStateWithLifecycle(
                initialValue = false,
            )
            val darkTheme = when (themeMode) {
                AppThemeMode.DARK -> true
                AppThemeMode.LIGHT -> false
                AppThemeMode.SYSTEM -> isSystemInDarkTheme()
            }
            TruckerLoadTheme(
                darkTheme = darkTheme,
                themeMode = themeMode,
                dynamicColor = dynamicColor,
                oledDark = oledDark,
                reduceMotion = reduceMotionPref,
            ) {
                when (val startup = dbState) {
                    DbState.Loading -> DatabaseStartupLoading()

                    is DbState.Failed -> DatabaseStartupFailed(
                        recoverable = startup.recoverable,
                        onRetry = { DatabaseStartup.retry() },
                        onRecover = { DatabaseStartup.restore() },
                    )

                    DbState.Ready -> Surface(
                        modifier = Modifier.fillMaxSize(),
                        color = MaterialTheme.colorScheme.background,
                    ) {
                        when {
                            !sessionReady -> {
                                Box(
                                    modifier = Modifier.fillMaxSize(),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    CircularProgressIndicator()
                                }
                            }

                            !isLoggedIn || session == null -> {
                                AuthNavHost(
                                    authStore = authStore,
                                    onLoginSuccess = { /* session LaunchedEffect rebuilds deps */ },
                                )
                            }

                            else -> {
                                val deps = session
                                if (deps != null) {
                                    val biometricStore = remember {
                                        com.truckerload.data.preferences.BiometricUnlockStore(applicationContext)
                                    }
                                    // GB-137 area 3 #1: App Lock applies to local accounts too, not only email.
                                    val lockChanges by com.truckerload.data.preferences.BiometricUnlockStore.changes
                                        .collectAsStateWithLifecycle()
                                    val gateEnabled = remember(lockChanges) { biometricStore.isEnabled() }
                                    // GB-137 area 4 #2: keep income and loads out of the Recents preview.
                                    LaunchedEffect(gateEnabled) {
                                        if (gateEnabled) {
                                            window.addFlags(android.view.WindowManager.LayoutParams.FLAG_SECURE)
                                        } else {
                                            window.clearFlags(android.view.WindowManager.LayoutParams.FLAG_SECURE)
                                        }
                                    }
                                    com.truckerload.presentation.auth.BiometricUnlockGate(
                                        enabled = gateEnabled,
                                        onSignInWithPassword = {
                                            // No biometrics and no phone PIN: the lock can't open.
                                            // Turn it off and sign out; the password login unlocks.
                                            biometricStore.setEnabled(false)
                                            lifecycleScope.launch {
                                                com.truckerload.sync.SessionTeardown.signOut(
                                                    context = applicationContext,
                                                    authStore = authStore,
                                                    endSession = { userComponentManager.endSession() },
                                                )
                                            }
                                        },
                                    ) {
                                        // Reset Nav/ViewModel stores when the account changes.
                                        key(deps.userId) {
                                            com.truckerload.presentation.components.OverlayDepthHost {
                                                com.truckerload.presentation.components.WinCelebrationHost {
                                                    NavGraph(
                                                        deepLinkRoute = deepLinkRoute,
                                                        onDeepLinkHandled = { deepLinkRoute = null },
                                                    )
                                                }
                                            }
                                        }
                                        // GB-137 area 3 #9: restore prompts wait until the first-run gates are done.
                                        val gate: OnboardingGateViewModel = hiltViewModel()
                                        val setupPending by gate.needsSetup.collectAsStateWithLifecycle()
                                        val tgPending by gate.needsTelegramOnboarding.collectAsStateWithLifecycle()
                                        if (setupPending == false && tgPending == false) {
                                            AutoRestoreDialog(loadRepository = deps.loadRepository)
                                            LegacyAbsorbDialog(
                                                onSessionRebuilt = { rebuilt ->
                                                    session = rebuilt
                                                },
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    override fun onPause() {
        super.onPause()
        // Paint while still foreground — Samsung/OEM launchers often queue Glance
        // updates until the next widget tap once the activity is stopped.
        WidgetRefresh.flushForHomeScreen(applicationContext)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIncomingIntent(intent)
        WidgetDataUpdater.updateWidgetData(applicationContext)
    }

    private fun handleIncomingIntent(intent: Intent?) {
        if (intent == null) return
        val doneTask = intent.getLongExtra(EXTRA_MAINTENANCE_DONE_TASK, 0L)
        if (doneTask > 0L) {
            com.truckerload.presentation.screens.maintenance.MaintenanceDoneRequests.request(doneTask)
            intent.removeExtra(EXTRA_MAINTENANCE_DONE_TASK)
            // Action buttons don't auto-cancel; clear the reminder from the shade (7#13).
            val notificationId = intent.getIntExtra(EXTRA_NOTIFICATION_ID, 0)
            if (notificationId != 0) NotificationManagerCompat.from(this).cancel(notificationId)
            intent.removeExtra(EXTRA_NOTIFICATION_ID)
        }
        applySanitizedRoute(intent.getStringExtra(EXTRA_ROUTE))
        intent.dataString
            ?.takeIf { it.startsWith("truckerload://app/") }
            ?.let { uri ->
                val path = uri.removePrefix("truckerload://app/").substringBefore('?').trim('/')
                applySanitizedRoute(path)
            }
    }

    private fun applySanitizedRoute(raw: String?) {
        val route = WidgetDeepLink.sanitizeIncomingRoute(raw) ?: return
        deepLinkRoute = route
        if (WidgetDeepLink.isJournalThisWeekToken(raw)) {
            WidgetDeepLink.markOpenJournalThisWeek(this)
        }
    }

    /**
     * One-shot per account: date + inflated-miles repairs.
     * Traced; slow runs (>500ms) reported to Crashlytics as slow_session_repair.
     */
    private suspend fun runSessionRepairsIfNeeded(userId: String, loadRepository: LoadRepository) {
        val store = StartupRepairStore(this)
        if (store.isSessionRepairDone(userId)) return
        Trace.beginSection("session_repair")
        val started = SystemClock.elapsedRealtime()
        try {
            loadRepository.repairMislabeledLoadDates()
            loadRepository.repairInflatedLoadedMiles()
            store.markSessionRepairDone(userId)
        } finally {
            Trace.endSection()
            val elapsed = SystemClock.elapsedRealtime() - started
            if (elapsed > 500L) {
                CrashReporting.setCustomKey("slow_session_repair_ms", elapsed)
                CrashReporting.setCustomKey("slow_session_repair_user", userId)
                CrashReporting.recordException(
                    RuntimeException("slow_session_repair elapsedMs=$elapsed"),
                )
            }
        }
    }

    companion object {
        const val EXTRA_ROUTE = "truckerload.route"

        /** Reminder id whose "Done" sheet opens on the Maintenance screen (notification action). */
        const val EXTRA_MAINTENANCE_DONE_TASK = "truckerload.maintenance.done_task"
        const val EXTRA_NOTIFICATION_ID = "truckerload.notification_id"
        const val ROUTE_ADD_LOAD = "add_load"
        const val ROUTE_JOURNAL_THIS_WEEK = WidgetDeepLink.ROUTE_JOURNAL_THIS_WEEK
    }
}
