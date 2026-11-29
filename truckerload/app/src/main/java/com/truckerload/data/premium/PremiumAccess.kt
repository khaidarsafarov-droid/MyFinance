package com.truckerload.data.premium

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.net.Uri
import com.truckerload.domain.premium.PremiumOfferQuote
import com.truckerload.domain.premium.PremiumPlan
import com.truckerload.domain.premium.PremiumPolicy
import com.truckerload.domain.premium.PremiumStatus
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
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

    val status: StateFlow<PremiumStatus> = billing.isSubscribed
        .map { PremiumPolicy.status(it) }
        .stateIn(scope, SharingStarted.Eagerly, PremiumPolicy.status(billing.isSubscribed.value))

    @Volatile
    private var lastAttemptAtMs = 0L

    init {
        // Any process start (also a background worker) asks Play only when the cached answer
        // is old, so a paid user whose app stays closed keeps Premium before the cache expires.
        refreshIfStale(PremiumPolicy.BACKGROUND_REFRESH_AGE_MS)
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

    fun isUnlocked(): Boolean = isSubscribed.value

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
