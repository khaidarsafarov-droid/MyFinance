@file:Suppress("ktlint")

package com.truckerload.sync

import android.content.Context
import android.content.SharedPreferences
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.util.Log
import androidx.core.content.edit
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ProcessLifecycleOwner
import com.truckerload.data.preferences.AuthStore
import com.truckerload.data.preferences.TelegramTokenStore
import com.truckerload.data.remote.TelegramApi
import com.truckerload.data.remote.TelegramBotBranding
import com.truckerload.data.remote.TelegramBotTokenFingerprint
import com.truckerload.utils.LogRedactor
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger

/**
 * In-process Telegram long-poll while the app is on screen, plus a short grace period
 * after the user leaves (see [BACKGROUND_GRACE_MS]). It starts only when the process is
 * in the foreground: a process that WorkManager, an alarm, a widget or boot started in
 * the background polls through [TelegramSyncWorker] instead, so Doze can batch it.
 * Not an Android foreground service. Call sites should use [TelegramBotPoller].
 */
object TelegramBotForegroundService {
    private const val TAG = "TelegramBotPoller"
    private const val KEY_BOT_FEATURES_SETUP = "bot_features_setup_v5"
    private val COMMAND_MENU_LANGUAGES = listOf("", "en", "ru", "es", "fr")

    // The poll keeps running after the app leaves the screen, often in a process the
    // system started in the background. An exception that escapes here must not kill it.
    private val scope = CoroutineScope(
        SupervisorJob() + Dispatchers.IO + CoroutineExceptionHandler { _, error ->
            Log.e(TAG, "Telegram poll stopped by an unexpected error", LogRedactor.redactThrowable(error))
        },
    )
    private val isRunningFlag = AtomicBoolean(false)
    private val startRequested = AtomicBoolean(false)
    private val pollGeneration = AtomicInteger(0)
    private var pollJob: Job? = null

    fun isRunning(): Boolean = isRunningFlag.get()

    /**
     * True while an activity of this app is started. Tests replace it; a background process
     * start (worker, alarm, widget, boot) reports false.
     */
    @Volatile
    internal var isProcessForeground: () -> Boolean = {
        runCatching {
            ProcessLifecycleOwner.get().lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)
        }.getOrDefault(false)
    }

    /** True when the network has internet. Tests replace it. */
    @Volatile
    internal var hasNetwork: (Context) -> Boolean = ::hasInternet

    fun canStart(context: Context): Boolean {
        val userId = AuthStore(context).currentUserIdOrNull() ?: return false
        return TelegramTokenStore(context, userId).getToken().isNotBlank()
    }

    fun start(context: Context) {
        val access = com.truckerload.data.premium.PremiumAccess.get(context)
        if (!access.isReady()) {
            access.whenReady { start(context) }
            return
        }
        if (!access.isUnlocked()) return
        if (!canStart(context)) return
        if (rejectedToken(context)) return
        // A background process start must not hold a long-poll open: the worker polls instead.
        if (!isProcessForeground()) return
        val app = context.applicationContext
        if (isRunningFlag.get() || TelegramPollCoordinator.isForegroundPolling()) return
        if (!startRequested.compareAndSet(false, true)) return
        val userId = AuthStore(app).currentUserIdOrNull()
        val token = userId?.let { TelegramTokenStore(app, it).getToken() }.orEmpty()
        if (userId == null || token.isBlank()) {
            startRequested.set(false)
            return
        }
        startRequested.set(false)
        isRunningFlag.set(true)
        setupBotFeaturesOnce(app, token)
        val generation = pollGeneration.incrementAndGet()
        pollJob?.cancel()
        TelegramPollCoordinator.markForegroundPolling(true)
        pollJob = scope.launch {
            try {
                pollLoop(app, token, userId)
            } finally {
                if (pollGeneration.get() == generation) {
                    TelegramPollCoordinator.markForegroundPolling(false)
                    isRunningFlag.set(false)
                }
            }
        }
    }

    /** Telegram answered 401 for the saved token: do not poll until a new token is saved. */
    private fun rejectedToken(context: Context): Boolean {
        val userId = AuthStore(context).currentUserIdOrNull() ?: return false
        val token = runCatching { TelegramTokenStore(context, userId).getToken() }.getOrDefault("")
        return com.truckerload.sync.telegram.TelegramTokenHealth.isRejected(context, token)
    }

    fun stop(@Suppress("UNUSED_PARAMETER") context: Context) {
        startRequested.set(false)
        isRunningFlag.set(false)
        pollJob?.cancel()
        TelegramPollCoordinator.markForegroundPolling(false)
    }

    fun stopForLogout(context: Context) = stop(context)

    /**
     * How long the in-process poll stays up after the app leaves the screen. Covers a quick
     * switch to Telegram to forward a rate confirmation; after it the worker polls.
     */
    const val BACKGROUND_GRACE_MS = 2 * 60 * 1000L

    /** Longest retry_after the poll loop waits for after HTTP 429. */
    private const val MAX_RETRY_AFTER_DELAY_SECONDS = 15 * 60L

    /**
     * The app has been in the background for [BACKGROUND_GRACE_MS]. Stop the in-process
     * long-poll and let [TelegramSyncWorker] poll, which the system can defer in Doze.
     */
    fun handOffToWorker(context: Context) {
        if (!isRunningFlag.get()) return
        stop(context)
        TelegramSyncWorker.enqueueFollowUp(context.applicationContext)
    }

    private fun setupBotFeaturesOnce(app: Context, token: String) {
        val prefs = app.getSharedPreferences(TelegramSyncWorker.PREFS_NAME, Context.MODE_PRIVATE)
        val tokenFp = TelegramBotTokenFingerprint.of(token)
        val featuresDone = storedTokenFingerprint(prefs, KEY_BOT_FEATURES_SETUP) == tokenFp
        if (featuresDone &&
            TelegramBotBranding.isNameApplied(prefs, token) &&
            TelegramBotBranding.isPhotoAndDescriptionApplied(prefs, token)
        ) return
        scope.launch {
            val api = TelegramApi(token)
            if (!featuresDone) {
                api.deleteWebhook().onFailure { e ->
                    Log.w(TAG, "deleteWebhook: ${LogRedactor.redact(e.message)}")
                }
                var commandsOk = true
                for (languageCode in COMMAND_MENU_LANGUAGES) {
                    api.setMyCommands(languageCode).onFailure { e ->
                        commandsOk = false
                        Log.w(TAG, "setMyCommands: ${LogRedactor.redact(e.message)}")
                    }
                }
                if (commandsOk) {
                    prefs.edit { putString(KEY_BOT_FEATURES_SETUP, tokenFp) }
                }
                api.setChatMenuButton().onFailure { e ->
                    Log.w(TAG, "setChatMenuButton: ${LogRedactor.redact(e.message)}")
                }
            }
            TelegramBotBranding.apply(app, token)
        }
    }

    private fun storedTokenFingerprint(prefs: SharedPreferences, key: String): String =
        prefs.all[key] as? String ?: ""

    @Suppress("TooGenericExceptionCaught")
    private suspend fun pollLoop(app: Context, token: String, expectedUserId: String) {
        val engine = TelegramBotSyncEngine(app)
        var retryAttempt = 0
        var keepPolling = true
        while (keepPolling && scope.isActive && isRunningFlag.get()) {
            // No network (a dead zone on the road): wait with backoff instead of retrying DNS
            // and TCP every few seconds.
            if (!hasNetwork(app)) {
                delay(TelegramSyncPolicy.pollRetryDelayMs(retryAttempt++))
            } else {
                keepPolling = try {
                    pollOnce(app, engine, token, expectedUserId).also { retryAttempt = 0 }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    // Any exception: the reported subset used to let the rest crash the process.
                    Log.e(TAG, "pollLoop error — retrying", LogRedactor.redactThrowable(e))
                    delay(TelegramSyncPolicy.pollRetryDelayMs(retryAttempt++))
                    true
                }
            }
        }
    }

    private fun hasInternet(context: Context): Boolean {
        val cm = context.getSystemService(ConnectivityManager::class.java) ?: return true
        return runCatching {
            val network = cm.activeNetwork ?: return@runCatching false
            val caps = cm.getNetworkCapabilities(network) ?: return@runCatching false
            caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
        }.getOrDefault(true)
    }

    /** One poll. False stops the loop (account or token changed). */
    private suspend fun pollOnce(app: Context, engine: TelegramBotSyncEngine, token: String, userId: String): Boolean {
        val activeUserId = AuthStore(app).currentUserIdOrNull()
        val activeToken = activeUserId?.let { TelegramTokenStore(app, it).getToken() }.orEmpty()
        val keepPolling = when {
            activeUserId.isNullOrBlank() || activeUserId != userId -> {
                Log.w(TAG, "Active user changed — stopping pollLoop")
                false
            }

            activeToken.isBlank() || activeToken != token -> {
                Log.w(TAG, "Bot token changed — stopping pollLoop")
                false
            }

            else -> {
                val result = engine.runOnce(token, expectedUserId = userId)
                val delaySec = result.nextDelaySeconds.coerceIn(0, 60)
                // A long retry_after on 429 is honored in full, not cut to one minute.
                if (result.retryAfterHonored) {
                    delay(result.nextDelaySeconds.coerceAtMost(MAX_RETRY_AFTER_DELAY_SECONDS) * 1000)
                } else if (delaySec > 0L) {
                    delay(delaySec * 1000)
                }
                if (com.truckerload.sync.telegram.TelegramTokenHealth.isRejected(app, token)) {
                    Log.w(TAG, "Bot token rejected by Telegram (401) — stopping pollLoop")
                    false
                } else {
                    true
                }
            }
        }
        return keepPolling
    }
}

/** In-process poller. The old name described a foreground service this app does not run. */
typealias TelegramBotPoller = TelegramBotForegroundService
