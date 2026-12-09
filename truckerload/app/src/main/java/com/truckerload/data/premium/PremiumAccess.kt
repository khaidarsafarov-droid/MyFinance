package com.truckerload.data.premium

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Looper
import com.truckerload.data.local.AppDatabase
import com.truckerload.domain.premium.PremiumOfferQuote
import com.truckerload.domain.premium.PremiumPlan
import com.truckerload.domain.premium.PremiumPolicy
import com.truckerload.domain.premium.PremiumPurchaseNotice
import com.truckerload.domain.premium.PremiumStatus
import com.truckerload.domain.premium.PremiumTrialPolicy
import com.truckerload.domain.premium.TrialState
import com.truckerload.utils.logFailure
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext

/**
 * Фасад для экранов. Статус подписки — это [BillingManager.isSubscribed]:
 * true, если Google Play видит активную подписку или её бесплатный месяц.
 *
 * SecurePreferences and [PremiumTrialStore] open on [Dispatchers.IO]. Compose calls
 * [get] on the main thread, and a Keystore read there can freeze the first frame.
 */
class PremiumAccess private constructor(context: Context) {
    private val appContext = context.applicationContext
    private val scope = CoroutineScope(
        SupervisorJob() + Dispatchers.Main.immediate + CoroutineExceptionHandler { _, error ->
            logFailure("PremiumAccess", "Premium task stopped", error)
        },
    )

    private val subscribedState = MutableStateFlow(false)
    val isSubscribed: StateFlow<Boolean> = subscribedState

    private val purchaseNoticeState = MutableStateFlow<PremiumPurchaseNotice?>(null)
    val purchaseNotice: StateFlow<PremiumPurchaseNotice?> = purchaseNoticeState

    private val autoRenewsState = MutableStateFlow(true)

    /** False only after Play reports an active purchase that will not renew. */
    val autoRenews: StateFlow<Boolean> = autoRenewsState

    private val trialDaysLeft = MutableStateFlow(0)
    private val unlockedByLoads = MutableStateFlow(false)

    @Volatile
    private var billing: BillingManager? = null

    @Volatile
    private var trial: PremiumTrialStore? = null

    private val ready = CompletableDeferred<Unit>()
    private val opening = ThreadLocal<Boolean>()

    val status: StateFlow<PremiumStatus> = combine(subscribedState, trialDaysLeft, unlockedByLoads) { s, d, l ->
        PremiumPolicy.status(s, d, l)
    }.stateIn(scope, SharingStarted.Eagerly, currentStatus())

    @Volatile
    private var trialOriginChecked = false

    private var trialTimer: Job? = null

    @Volatile
    private var lastAttemptAtMs = 0L

    init {
        if (Looper.myLooper() == Looper.getMainLooper()) {
            scope.launch(Dispatchers.IO) { openStores() }
        } else {
            openStores()
        }
    }

    /**
     * Recount the in-app trial (and the optional load rule). Runs on every resume, after a
     * backup restore and when the day count changes, so gates close on time.
     */
    fun reevaluateTrial() {
        val trial = trial ?: return
        trialDaysLeft.value = trial.daysLeft(System.currentTimeMillis(), markSeen = trialOriginChecked)
        if (trialDaysLeft.value > 0 || PremiumTrialPolicy.loadRuleOn()) checkJournal()
        trialTimer?.cancel()
        val wait = trial.msUntilChange(System.currentTimeMillis()) ?: return
        trialTimer = scope.launch {
            delay(wait + TRIAL_TICK_SLACK_MS)
            reevaluateTrial()
        }
    }

    /** Block Store keeps the start across reinstalls: take the earliest, then store it back. */
    private fun checkTrialOrigin() {
        val trial = trial ?: return
        scope.launch(Dispatchers.IO) {
            val blockStore = TrialBlockStore(appContext)
            trial.mergeEarliest(blockStore.read())
            trial.startedAtOrNull()?.let { blockStore.write(it) }
            trialOriginChecked = true
            withContext(Dispatchers.Main) { reevaluateTrial() }
        }
    }

    /** A journal older than the stored start (restored backup) pulls the start back. */
    private fun checkJournal() {
        val trial = trial ?: return
        scope.launch(Dispatchers.IO) {
            val loads = AppDatabase.getInstanceForActiveUser(appContext)?.loadDao()
            trial.mergeEarliest(runCatching { loads?.oldestParsedAt() }.getOrNull())
            trialDaysLeft.value = trial.daysLeft(System.currentTimeMillis(), markSeen = trialOriginChecked)
            if (PremiumTrialPolicy.loadRuleOn()) {
                val count = runCatching { loads?.countLoads() }.getOrNull() ?: 0
                unlockedByLoads.value = PremiumTrialPolicy.unlockedByLoads(count)
            }
        }
    }

    fun refresh() {
        if (!ready.isCompleted) {
            whenReady { refresh() }
            return
        }
        lastAttemptAtMs = System.currentTimeMillis()
        scope.launch(Dispatchers.IO) { billing?.refresh() }
    }

    /**
     * Ask Play only when the last answer is older than [minAgeMs] and no request started in
     * the last few minutes. Opening the app uses [PremiumPolicy.FOREGROUND_REFRESH_AGE_MS].
     */
    fun refreshIfStale(minAgeMs: Long = PremiumPolicy.FOREGROUND_REFRESH_AGE_MS) {
        if (!ready.isCompleted) {
            whenReady { refreshIfStale(minAgeMs) }
            return
        }
        val now = System.currentTimeMillis()
        if (minAgeMs == PremiumPolicy.FOREGROUND_REFRESH_AGE_MS) reevaluateTrial()
        val checkedAt = billing?.lastOnlineCheckAtMs() ?: 0L
        if (!PremiumPolicy.shouldRefresh(now, checkedAt, lastAttemptAtMs, minAgeMs)) return
        refresh()
    }

    /** True only when Play itself said there is no subscription; an old cache is not an answer. */
    fun isKnownLocked(): Boolean {
        awaitReadyIfOffMain()
        return billing?.isKnownUnsubscribed() == true
    }

    /**
     * Play's answer after a fresh query. Null when Play did not answer, so a reminder
     * does not treat an offline phone as a canceled subscription.
     */
    suspend fun refreshKnown(): Boolean? {
        ready.await()
        return withContext(Dispatchers.IO) { billing?.refreshKnown() }
    }

    /** Subscribed, or inside the in-app trial. Workers (Telegram) use this too. */
    fun isUnlocked(): Boolean {
        awaitReadyIfOffMain()
        return currentStatus().unlocked
    }

    fun isReady(): Boolean = ready.isCompleted

    /** Runs [block] after the billing and trial stores have opened. */
    fun whenReady(block: () -> Unit) {
        if (ready.isCompleted) {
            block()
        } else {
            scope.launch {
                ready.await()
                block()
            }
        }
    }

    /** Trial state for the in-app touches. */
    fun trialState(): TrialState {
        awaitReadyIfOffMain()
        val trial = trial ?: return TrialState(0, 0, trialSeen = false, subscribed = isSubscribed.value)
        return trial.state(System.currentTimeMillis(), isSubscribed.value, trialOriginChecked)
    }

    private fun currentStatus(): PremiumStatus =
        PremiumPolicy.status(subscribedState.value, trialDaysLeft.value, unlockedByLoads.value)

    suspend fun loadOffer(): PremiumOfferQuote? {
        ready.await()
        return billing?.loadOffer()
    }

    /** Открывает подписку в Google Play: отмена, смена карты, дата следующего списания. */
    fun openSubscriptionManagement(activity: Activity) {
        val intent = Intent(
            Intent.ACTION_VIEW,
            Uri.parse(PremiumPolicy.subscriptionManagementUrl(activity.packageName)),
        )
        runCatching { activity.startActivity(intent) }
    }

    fun purchase(activity: Activity, plan: PremiumPlan = PremiumPlan.MONTHLY, onResult: (String?) -> Unit) {
        scope.launch(Dispatchers.IO) {
            ready.await()
            val error = runCatching { billing?.launchBillingFlow(activity, plan) }.getOrElse { it.message }
            withContext(Dispatchers.Main) {
                onResult(error?.takeUnless { it == "already_owned" })
            }
        }
    }

    private fun openStores() {
        if (opening.get() == true) return
        opening.set(true)
        try {
            val opened = runCatching { loadStores() }.onFailure { error ->
                logFailure("PremiumAccess", "Premium stores failed to open", error)
            }.getOrNull()
            if (opened != null) publish(opened)
            if (!ready.isCompleted) ready.complete(Unit)
            if (opened != null) {
                refreshIfStale(PremiumPolicy.BACKGROUND_REFRESH_AGE_MS)
                checkTrialOrigin()
            }
        } finally {
            opening.set(false)
            if (!ready.isCompleted) ready.complete(Unit)
        }
    }

    private fun loadStores(): OpenedStores {
        val billing = BillingManager(appContext)
        val trial = PremiumTrialStore(appContext)
        val days = trial.daysLeft(System.currentTimeMillis(), markSeen = false)
        return OpenedStores(billing, trial, days, billing.isSubscribed.value, billing.autoRenews.value)
    }

    private fun publish(opened: OpenedStores) {
        billing = opened.billing
        trial = opened.trial
        subscribedState.value = opened.subscribed
        autoRenewsState.value = opened.autoRenews
        trialDaysLeft.value = opened.trialDays
        scope.launch { opened.billing.isSubscribed.collect { subscribedState.value = it } }
        scope.launch { opened.billing.autoRenews.collect { autoRenewsState.value = it } }
        scope.launch { opened.billing.purchaseNotice.collect { purchaseNoticeState.value = it } }
    }

    private fun awaitReadyIfOffMain() {
        if (ready.isCompleted || opening.get() == true) return
        if (Looper.myLooper() == Looper.getMainLooper()) return
        runBlocking { ready.await() }
    }

    private data class OpenedStores(
        val billing: BillingManager,
        val trial: PremiumTrialStore,
        val trialDays: Int,
        val subscribed: Boolean,
        val autoRenews: Boolean,
    )

    companion object {
        private const val TRIAL_TICK_SLACK_MS = 1_000L

        @Volatile
        private var instance: PremiumAccess? = null

        fun get(context: Context): PremiumAccess {
            instance?.let { return it }
            return synchronized(this) {
                instance ?: PremiumAccess(context.applicationContext).also { instance = it }
            }
        }
    }
}
