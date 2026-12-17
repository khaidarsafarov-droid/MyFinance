package com.truckerload.data.premium

import android.app.Activity
import android.content.Context
import com.android.billingclient.api.AcknowledgePurchaseParams
import com.android.billingclient.api.BillingClient
import com.android.billingclient.api.BillingClientStateListener
import com.android.billingclient.api.BillingFlowParams
import com.android.billingclient.api.BillingResult
import com.android.billingclient.api.PendingPurchasesParams
import com.android.billingclient.api.ProductDetails
import com.android.billingclient.api.Purchase
import com.android.billingclient.api.QueryProductDetailsParams
import com.android.billingclient.api.QueryPurchasesParams
import com.truckerload.data.preferences.SecurePreferences
import com.truckerload.domain.premium.PlayOfferSelector
import com.truckerload.domain.premium.PlayPricingPhase
import com.truckerload.domain.premium.PlaySubscriptionOffer
import com.truckerload.domain.premium.PremiumOfferQuote
import com.truckerload.domain.premium.PremiumPlan
import com.truckerload.domain.premium.PremiumPlanQuote
import com.truckerload.domain.premium.PremiumPolicy
import com.truckerload.domain.premium.PremiumPurchaseNotice
import com.truckerload.domain.premium.TrialPurchaseObservation
import com.truckerload.utils.logFailure
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.util.concurrent.atomic.AtomicReference
import kotlin.coroutines.resume

/**
 * Единственная точка работы с Google Play Billing.
 *
 * Бесплатный месяц задаётся оффером подписки [PremiumPolicy.PLAY_PRODUCT_ID]
 * в Play Console. Пока триал или оплаченный период активны, Play отдаёт покупку
 * в состоянии PURCHASED. Доступ к Premium решает только этот статус.
 *
 * Напоминание за 2 дня до конца пробного периода Play — локальная оценка
 * ([com.truckerload.domain.premium.TrialReminderPolicy]): Play не присылает дату
 * окончания, сервера нет. Эта оценка не открывает и не закрывает Premium.
 */
class BillingManager(context: Context) {

    private val app = context.applicationContext
    private val cache = SubscriptionCache(app)
    private val trialReminders = TrialReminderCoordinator(app)

    // Billing callbacks arrive on Play's threads, also in the background. A failure in
    // follow-up work is logged; it must not crash the process.
    private val scope = CoroutineScope(
        SupervisorJob() + Dispatchers.IO + CoroutineExceptionHandler { _, error ->
            logFailure("BillingManager", "Billing task stopped by an unexpected error", error)
        },
    )
    private val connectLock = Mutex()

    @Volatile
    private var ackRetryJob: Job? = null

    private val _isSubscribed = MutableStateFlow(cache.readFresh())

    /** true — активная подписка или бесплатный месяц Play; false — нет или истекла. */
    val isSubscribed: StateFlow<Boolean> = _isSubscribed.asStateFlow()

    private val _autoRenews = MutableStateFlow(cache.readAutoRenews())

    /**
     * True while Play says the active purchase will renew. False after the user cancels
     * but access remains until the period ends. Unknown (no Play answer yet) stays true.
     */
    val autoRenews: StateFlow<Boolean> = _autoRenews.asStateFlow()

    private val _purchaseNotice = MutableStateFlow<PremiumPurchaseNotice?>(null)

    /** Set while Play reports [Purchase.PurchaseState.PENDING]. Cleared once Premium is active. */
    val purchaseNotice: StateFlow<PremiumPurchaseNotice?> = _purchaseNotice.asStateFlow()

    private val connectingRef = AtomicReference<CompletableDeferred<Boolean>?>(null)

    private val client: BillingClient = BillingClient.newBuilder(app)
        .setListener { result, purchases -> onPurchasesUpdated(result, purchases) }
        .enablePendingPurchases(
            PendingPurchasesParams.newBuilder().enableOneTimeProducts().build(),
        )
        .enableAutoServiceReconnection()
        .build()

    /** Подключиться к Play и сразу перечитать подписки. */
    fun start() {
        scope.launch { refresh() }
    }

    /** Last successful Play answer (epoch ms), 0 when none. Used to skip fresh refreshes. */
    fun lastOnlineCheckAtMs(): Long = cache.checkedAtMs()

    /** Play answered recently that there is no subscription (not just an expired cache). */
    fun isKnownUnsubscribed(): Boolean = !_isSubscribed.value && cache.isFresh()

    /**
     * Онлайн-проверка. Если Play недоступен (нет сети, сервисов), остаётся кэш
     * последней успешной проверки.
     */
    suspend fun refresh() {
        val known = refreshKnown()
        if (known == null) {
            _isSubscribed.value = cache.readFresh()
        }
    }

    /**
     * Null when Play did not answer. The caller keeps the cached flag in that case.
     * A false result means Play reported no active subscription, not a failed request.
     */
    suspend fun refreshKnown(): Boolean? {
        if (!connect()) return null
        retryPendingAcks()
        val purchases = queryPurchases() ?: return null
        val active = applyPurchases(purchases)
        cache.save(active)
        _isSubscribed.value = active
        return active
    }

    /**
     * Цена и наличие бесплатного месяца из оффера Play.
     * Сумму на кнопке и карточках берём только отсюда. Каталожную цену экраны не печатают.
     */
    suspend fun loadOffer(): PremiumOfferQuote? {
        if (!connect()) return null
        val offers = (queryProduct() ?: return null).toPlayOffers()
        val selected = PlayOfferSelector.select(offers, PremiumPlan.MONTHLY) ?: return null
        val plans = PremiumPlan.entries.mapNotNull { plan ->
            PlayOfferSelector.select(offers, plan)?.let { offer ->
                // Each plan keeps its own trial period and price. Noting monthly here used to
                // overwrite a yearly P14D / $49.99 the driver had already launched.
                trialReminders.noteOffer(offer, launched = false)
                PremiumPlanQuote(
                    plan = plan,
                    formattedPrice = offer.recurringFormattedPrice,
                    priceAmountMicros = offer.recurringPriceMicros,
                    freeTrialPeriod = offer.freeTrialPeriod,
                    priceCurrencyCode = offer.priceCurrencyCode,
                )
            }
        }
        return PremiumOfferQuote(
            formattedPrice = selected.recurringFormattedPrice,
            includesFreeMonth = selected.includesFreeMonth,
            plans = plans,
        )
    }

    /**
     * Открывает платёжный лист Google Play для [plan]. Вызывать с Activity.
     * Годовой план покупается, только если Play вернул base plan "yearly".
     */
    suspend fun launchBillingFlow(activity: Activity, plan: PremiumPlan = PremiumPlan.MONTHLY): String? {
        if (!activityCanBill(activity)) return null
        if (!connect()) return "billing_unavailable"
        val details = queryProduct() ?: return "product_missing"
        val selected = PlayOfferSelector.select(details.toPlayOffers(), plan) ?: return "offer_missing"
        trialReminders.noteOffer(selected, launched = true)
        val offerToken = selected.offerToken
        val params = BillingFlowParams.newBuilder()
            .setProductDetailsParamsList(
                listOf(
                    BillingFlowParams.ProductDetailsParams.newBuilder()
                        .setProductDetails(details)
                        .setOfferToken(offerToken)
                        .build(),
                ),
            )
            .build()
        // Null means the activity died before the sheet opened. That is not a successful purchase.
        val result = withContext(Dispatchers.Main) {
            if (!activityCanBill(activity)) null else client.launchBillingFlow(activity, params)
        } ?: return null
        return when (result.responseCode) {
            BillingClient.BillingResponseCode.OK -> null

            BillingClient.BillingResponseCode.ITEM_ALREADY_OWNED -> {
                refresh()
                "already_owned"
            }

            else -> result.debugMessage.ifBlank { "billing_${result.responseCode}" }
        }
    }

    @Suppress("UNUSED_PARAMETER") // Callback list is not the entitlement. refresh() re-queries Play.
    private fun onPurchasesUpdated(result: BillingResult, purchases: List<Purchase>?) {
        when (result.responseCode) {
            BillingClient.BillingResponseCode.OK -> {
                // The callback list is not the full entitlement. An empty OK must not
                // mark the driver unsubscribed. Re-query Play instead.
                scope.launch { refresh() }
            }

            BillingClient.BillingResponseCode.ITEM_ALREADY_OWNED -> start()

            BillingClient.BillingResponseCode.USER_CANCELED -> Unit
        }
    }

    /**
     * PURCHASED по нашему product id. Триал Play тоже приходит как PURCHASED.
     * PURCHASED открывает Premium сразу, даже если подтверждение не прошло (нет сети):
     * Google даёт 3 дня на acknowledge, поэтому неудачное подтверждение повторяется в фоне.
     */
    private suspend fun applyPurchases(purchases: List<Purchase>): Boolean {
        val ours = purchases.filter { it.productsList.any { it.productId == PremiumPolicy.PLAY_PRODUCT_ID } }
        val purchased = ours.filter { it.purchaseState == Purchase.PurchaseState.PURCHASED }
        val justAcked = mutableSetOf<String>()
        var ackFailed = false
        for (purchase in purchased.filter { !it.isAcknowledged }) {
            if (acknowledge(purchase.purchaseToken)) {
                cache.removePendingAck(purchase.purchaseToken)
                justAcked.add(purchase.purchaseToken)
            } else {
                cache.addPendingAck(purchase.purchaseToken)
                ackFailed = true
            }
        }
        if (ackFailed) scheduleAckRetry()
        val active = PlayPurchaseEntitlement.isActive(purchased.map { it.purchaseState })
        if (active) {
            val renews = purchased.any { it.isAutoRenewing }
            cache.saveAutoRenews(renews)
            _autoRenews.value = renews
        }
        notePending(ours, active)
        trialReminders.onAcknowledgedSubscriptions(
            premiumActive = active,
            purchases = purchased.mapNotNull { purchase ->
                val acked = purchase.isAcknowledged || purchase.purchaseToken in justAcked
                if (!acked) {
                    null
                } else {
                    TrialPurchaseObservation(
                        purchaseToken = purchase.purchaseToken,
                        purchaseTimeMillis = purchase.purchaseTime,
                        originalJson = purchase.originalJson,
                    )
                }
            },
        )
        return active
    }

    private fun notePending(ours: List<Purchase>, active: Boolean) {
        _purchaseNotice.value = when {
            active -> null
            ours.any { it.purchaseState == Purchase.PurchaseState.PENDING } -> PremiumPurchaseNotice.PENDING
            else -> null
        }
    }

    private fun activityCanBill(activity: Activity): Boolean = !activity.isFinishing && !activity.isDestroyed

    /** Background retries for acks that failed (e.g. no network). Play revokes unacked buys after 3 days. */
    private fun scheduleAckRetry() {
        if (ackRetryJob?.isActive == true) return
        ackRetryJob = scope.launch {
            for (waitMs in PlayPurchaseEntitlement.ACK_RETRY_DELAYS_MS) {
                delay(waitMs)
                if (cache.pendingAcks().isEmpty()) return@launch
                if (connect()) retryPendingAcks()
                if (cache.pendingAcks().isEmpty()) return@launch
            }
        }
    }

    private suspend fun retryPendingAcks() {
        for (token in cache.pendingAcks()) {
            if (acknowledge(token)) cache.removePendingAck(token)
        }
    }

    private suspend fun acknowledge(token: String): Boolean = suspendCancellableCoroutine { cont ->
        client.acknowledgePurchase(
            AcknowledgePurchaseParams.newBuilder().setPurchaseToken(token).build(),
        ) { result ->
            if (cont.isActive) {
                cont.resume(result.responseCode == BillingClient.BillingResponseCode.OK)
            }
        }
    }

    private suspend fun queryPurchases(): List<Purchase>? = suspendCancellableCoroutine { cont ->
        client.queryPurchasesAsync(
            QueryPurchasesParams.newBuilder()
                .setProductType(BillingClient.ProductType.SUBS)
                .build(),
        ) { result, purchases ->
            if (!cont.isActive) return@queryPurchasesAsync
            cont.resume(
                if (result.responseCode == BillingClient.BillingResponseCode.OK) purchases else null,
            )
        }
    }

    private suspend fun queryProduct(): ProductDetails? = suspendCancellableCoroutine { cont ->
        val product = QueryProductDetailsParams.Product.newBuilder()
            .setProductId(PremiumPolicy.PLAY_PRODUCT_ID)
            .setProductType(BillingClient.ProductType.SUBS)
            .build()
        client.queryProductDetailsAsync(
            QueryProductDetailsParams.newBuilder().setProductList(listOf(product)).build(),
        ) { result, details ->
            if (!cont.isActive) return@queryProductDetailsAsync
            cont.resume(
                if (result.responseCode == BillingClient.BillingResponseCode.OK) {
                    details.productDetailsList.firstOrNull()
                } else {
                    null
                },
            )
        }
    }

    private fun ProductDetails.toPlayOffers() = subscriptionOfferDetails.orEmpty().map(::toPlayOffer)

    private suspend fun connect(): Boolean {
        if (client.isReady) return true
        val pending = connectLock.withLock {
            if (client.isReady) return true
            connectingRef.get()?.let { return@withLock it }
            val created = CompletableDeferred<Boolean>()
            connectingRef.set(created)
            client.startConnection(connectionListener(created))
            created
        }
        // Play Store frozen or missing: give up instead of leaving the paywall and refresh hanging.
        val connected = withTimeoutOrNull(CONNECT_TIMEOUT_MS) { pending.await() }
        if (connected == null && pending.complete(false)) connectingRef.compareAndSet(pending, null)
        return connected == true
    }

    private fun toPlayOffer(offer: ProductDetails.SubscriptionOfferDetails) = PlaySubscriptionOffer(
        offerToken = offer.offerToken,
        offerId = offer.offerId,
        basePlanId = offer.basePlanId,
        offerTags = offer.offerTags.toSet(),
        phases = offer.pricingPhases.pricingPhaseList.map { phase ->
            PlayPricingPhase(
                priceAmountMicros = phase.priceAmountMicros,
                billingPeriod = phase.billingPeriod,
                billingCycleCount = phase.billingCycleCount,
                formattedPrice = phase.formattedPrice,
                priceCurrencyCode = phase.priceCurrencyCode,
            )
        },
    )

    private fun connectionListener(created: CompletableDeferred<Boolean>) = object : BillingClientStateListener {
        override fun onBillingSetupFinished(result: BillingResult) {
            connectingRef.compareAndSet(created, null)
            created.complete(result.responseCode == BillingClient.BillingResponseCode.OK)
        }

        override fun onBillingServiceDisconnected() {
            // Do not call connect() here: this callback can arrive while connect() is still waiting.
            // enableAutoServiceReconnection() retries the service. A second scheduler raced this flag.
            if (created.complete(false)) connectingRef.compareAndSet(created, null)
        }
    }

    /**
     * Encrypted prefs trust the values. A Keystore fallback still stores the flag and pending
     * acks, but only a matching HMAC (or keystore seal) may unlock Premium offline.
     */
    private class SubscriptionCache(context: Context) {
        private val prefs = SecurePreferences.open(context, PREFS)
        private val plaintext = SecurePreferences.plaintextFallbackUsed
        private val delegate = SubscriptionEntitlementCache(
            sink = SharedPrefsSubscriptionCache(prefs),
            signer = if (plaintext) BillingCacheMac.signer(context) else null,
        )

        fun readFresh(now: Long = System.currentTimeMillis()): Boolean = delegate.readFresh(now)

        fun checkedAtMs(): Long = delegate.checkedAtMs()

        fun isFresh(now: Long = System.currentTimeMillis()): Boolean = delegate.isFresh(now)

        fun save(subscribed: Boolean) = delegate.save(subscribed, System.currentTimeMillis())

        fun pendingAcks(): Set<String> = delegate.pendingAcks()

        fun addPendingAck(token: String) = delegate.addPendingAck(token)

        fun removePendingAck(token: String) = delegate.removePendingAck(token)

        /** UI-only. Not part of the entitlement HMAC, so a flipped flag cannot grant Pro. */
        fun readAutoRenews(): Boolean = prefs.getBoolean(KEY_AUTO_RENEWS, true)

        fun saveAutoRenews(renews: Boolean) {
            prefs.edit().putBoolean(KEY_AUTO_RENEWS, renews).apply()
        }

        companion object {
            private const val PREFS = "truckorig_billing"
            private const val KEY_AUTO_RENEWS = "auto_renews"
        }
    }

    companion object {
        private const val CONNECT_TIMEOUT_MS = 15_000L
    }
}
