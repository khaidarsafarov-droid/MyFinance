package com.truckerload.data.premium

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.net.Uri
import com.truckerload.data.local.AppDatabase
import com.truckerload.domain.premium.PremiumOfferQuote
import com.truckerload.domain.premium.PremiumPlan
import com.truckerload.domain.premium.PremiumPolicy
import com.truckerload.domain.premium.PremiumStatus
import com.truckerload.domain.premium.PremiumTrialPolicy
import com.truckerload.domain.premium.TrialState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Фасад для экранов. Статус подписки — это [BillingManager.isSubscribed]:
 * true, если Google Play видит активную подписку или её бесплатный месяц.
 */
class PremiumAccess private constructor(context: Context) {
    private val billing = BillingManager(context)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    val isSubscribed: StateFlow<Boolean> = billing.isSubscribed

    private val appContext = context.applicationContext
    private val trial = PremiumTrialStore(context)

    @Volatile
    private var trialOriginChecked = false
    private val trialDaysLeft = MutableStateFlow(trial.daysLeft(System.currentTimeMillis(), markSeen = false))
    private val unlockedByLoads = MutableStateFlow(false)
    private var trialTimer: Job? = null

    val status: StateFlow<PremiumStatus> = combine(billing.isSubscribed, trialDaysLeft, unlockedByLoads) { s, d, l ->
        PremiumPolicy.status(s, d, l)
    }.stateIn(scope, SharingStarted.Eagerly, currentStatus())

    @Volatile
    private var lastAttemptAtMs = 0L

    init {
        // Any process start (also a background worker) asks Play only when the cached answer
        // is old, so a paid user whose app stays closed keeps Premium before the cache expires.
        refreshIfStale(PremiumPolicy.BACKGROUND_REFRESH_AGE_MS)
        checkTrialOrigin()
    }

    /**
     * Recount the in-app trial (and the optional load rule). Runs on every resume, after a
     * backup restore and when the day count changes, so gates close on time.
     */
    fun reevaluateTrial() {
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
        lastAttemptAtMs = System.currentTimeMillis()
        scope.launch(Dispatchers.IO) { billing.refresh() }
    }

    /**
     * Ask Play only when the last answer is older than [minAgeMs] and no request started in
     * the last few minutes. Opening the app uses [PremiumPolicy.FOREGROUND_REFRESH_AGE_MS].
     */
    fun refreshIfStale(minAgeMs: Long = PremiumPolicy.FOREGROUND_REFRESH_AGE_MS) {
        val now = System.currentTimeMillis()
        if (minAgeMs == PremiumPolicy.FOREGROUND_REFRESH_AGE_MS) reevaluateTrial()
        if (!PremiumPolicy.shouldRefresh(now, billing.lastOnlineCheckAtMs(), lastAttemptAtMs, minAgeMs)) return
        refresh()
    }

    /** True only when Play itself said there is no subscription; an old cache is not an answer. */
    fun isKnownLocked(): Boolean = billing.isKnownUnsubscribed()

    /**
     * Play's answer after a fresh query. Null when Play did not answer, so a reminder
     * does not treat an offline phone as a canceled subscription.
     */
    suspend fun refreshKnown(): Boolean? = withContext(Dispatchers.IO) { billing.refreshKnown() }

    /** Subscribed, or inside the in-app trial. Workers (Telegram) use this too. */
    fun isUnlocked(): Boolean = currentStatus().unlocked

    /** Trial state for the in-app touches. */
    fun trialState(): TrialState = trial.state(System.currentTimeMillis(), isSubscribed.value, trialOriginChecked)

    private fun currentStatus(): PremiumStatus =
        PremiumPolicy.status(billing.isSubscribed.value, trialDaysLeft.value, unlockedByLoads.value)

    suspend fun loadOffer(): PremiumOfferQuote? = billing.loadOffer()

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
            val error = runCatching { billing.launchBillingFlow(activity, plan) }.getOrElse { it.message }
            withContext(Dispatchers.Main) {
                onResult(error?.takeUnless { it == "already_owned" })
            }
        }
    }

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
