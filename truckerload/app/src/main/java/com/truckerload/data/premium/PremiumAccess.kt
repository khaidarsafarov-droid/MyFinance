package com.truckerload.data.premium

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Looper
import com.truckerload.domain.premium.PremiumOfferQuote
import com.truckerload.domain.premium.PremiumPlan
import com.truckerload.domain.premium.PremiumPolicy
import com.truckerload.domain.premium.PremiumPurchaseNotice
import com.truckerload.domain.premium.PremiumStatus
import com.truckerload.utils.logFailure
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext

/**
 * Фасад для экранов. Premium даёт только [BillingManager.isSubscribed]:
 * true, когда Google Play видит активную подписку, включая её пробный период.
 * Старые ключи локального trial на устройстве не читаются и ничего не открывают.
 *
 * SecurePreferences open on [Dispatchers.IO]. Compose calls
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

    @Volatile
    private var billing: BillingManager? = null

    private val ready = CompletableDeferred<Unit>()
    private val readyFlow = MutableStateFlow(false)

    /** True once the cached Play answer is loaded, so a paying driver never sees a paywall flash. */
    val readyState: StateFlow<Boolean> = readyFlow
    private val opening = ThreadLocal<Boolean>()

    val status: StateFlow<PremiumStatus> = subscribedState
        .map { subscribed -> PremiumPolicy.status(subscribed) }
        .stateIn(scope, SharingStarted.Eagerly, PremiumPolicy.status(subscribed = false))

    @Volatile
    private var lastAttemptAtMs = 0L

    init {
        if (Looper.myLooper() == Looper.getMainLooper()) {
            scope.launch(Dispatchers.IO) { openStores() }
        } else {
            openStores()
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

    /**
     * Restore purchases with an answer for the driver (GB-137 area 6 #3): a fresh Play query,
     * then active, not found, or offline when Play did not answer.
     */
    suspend fun restore(): PremiumRestoreResult = PremiumRestoreResult.from(refreshKnown())

    /** Active store subscription, including the store's free trial. Workers (Telegram) use this too. */
    fun isUnlocked(): Boolean {
        awaitReadyIfOffMain()
        return currentStatus().unlocked
    }

    fun isReady(): Boolean = ready.isCompleted

    /** Runs [block] after the billing store has opened. */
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

    private fun currentStatus(): PremiumStatus = PremiumPolicy.status(subscribedState.value)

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
            if (opened != null) refreshIfStale(PremiumPolicy.BACKGROUND_REFRESH_AGE_MS)
        } finally {
            opening.set(false)
            if (!ready.isCompleted) ready.complete(Unit)
            readyFlow.value = true
        }
    }

    private fun loadStores(): OpenedStores {
        val billing = BillingManager(appContext)
        return OpenedStores(billing, billing.isSubscribed.value, billing.autoRenews.value)
    }

    private fun publish(opened: OpenedStores) {
        billing = opened.billing
        subscribedState.value = opened.subscribed
        autoRenewsState.value = opened.autoRenews
        scope.launch { opened.billing.isSubscribed.collect { subscribedState.value = it } }
        scope.launch { opened.billing.autoRenews.collect { autoRenewsState.value = it } }
        scope.launch { opened.billing.purchaseNotice.collect { purchaseNoticeState.value = it } }
    }

    private fun awaitReadyIfOffMain() {
        if (ready.isCompleted || opening.get() == true) return
        if (Looper.myLooper() == Looper.getMainLooper()) return
        runBlocking { ready.await() }
    }

    private data class OpenedStores(val billing: BillingManager, val subscribed: Boolean, val autoRenews: Boolean)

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

enum class PremiumRestoreResult {
    ACTIVE,
    NOT_FOUND,
    OFFLINE,
    ;

    companion object {
        fun from(playAnswer: Boolean?): PremiumRestoreResult = when (playAnswer) {
            true -> ACTIVE
            false -> NOT_FOUND
            null -> OFFLINE
        }
    }
}
