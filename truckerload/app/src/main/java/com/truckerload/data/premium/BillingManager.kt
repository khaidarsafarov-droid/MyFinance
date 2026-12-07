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
import com.truckerload.domain.premium.TrialPurchaseObservation
import com.truckerload.utils.logFailure
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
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
import java.util.concurrent.atomic.AtomicBoolean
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

    private val _isSubscribed = MutableStateFlow(cache.readFresh())

    /** true — активная подписка или бесплатный месяц Play; false — нет или истекла. */
    val isSubscribed: StateFlow<Boolean> = _isSubscribed.asStateFlow()

    private var reconnectAttempt = 0
    private var connecting: kotlinx.coroutines.CompletableDeferred<Boolean>? = null
    private val reconnectScheduled = AtomicBoolean(false)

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
        reconnectAttempt = 0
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
        trialReminders.noteOffer(selected, launched = false)
        val plans = PremiumPlan.entries.mapNotNull { plan ->
            PlayOfferSelector.select(offers, plan)?.let { offer ->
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
        val result = withContext(Dispatchers.Main) {
            client.launchBillingFlow(activity, params)
        }
        return when (result.responseCode) {
            BillingClient.BillingResponseCode.OK -> null

            BillingClient.BillingResponseCode.ITEM_ALREADY_OWNED -> {
                refresh()
                "already_owned"
            }

            else -> result.debugMessage.ifBlank { "billing_${result.responseCode}" }
        }
    }

    private fun onPurchasesUpdated(result: BillingResult, purchases: List<Purchase>?) {
        when (result.responseCode) {
            BillingClient.BillingResponseCode.OK -> {
                scope.launch {
                    val active = applyPurchases(purchases.orEmpty())
                    cache.save(active)
                    _isSubscribed.value = active
                }
            }

            BillingClient.BillingResponseCode.ITEM_ALREADY_OWNED -> start()

            BillingClient.BillingResponseCode.USER_CANCELED -> Unit
        }
    }

    /**
     * PURCHASED по нашему product id. Триал Play тоже приходит как PURCHASED.
     * Неподтверждённая покупка не открывает Premium: Google отзывает её через 3 дня.
     */
    private suspend fun applyPurchases(purchases: List<Purchase>): Boolean {
        val ours = purchases.filter { it.products.contains(PremiumPolicy.PLAY_PRODUCT_ID) }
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
        val alreadyAcked = purchased.any { it.isAcknowledged }
        val active = alreadyAcked || (purchased.isNotEmpty() && !ackFailed)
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

    private fun ProductDetails.toPlayOffers(): List<PlaySubscriptionOffer> =
        subscriptionOfferDetails.orEmpty().map { offer ->
        PlaySubscriptionOffer(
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
    }

    private suspend fun connect(): Boolean {
        if (client.isReady) return true
        val pending = connectLock.withLock {
            if (client.isReady) return true
            connecting?.let { return@withLock it }
            val created = kotlinx.coroutines.CompletableDeferred<Boolean>()
            connecting = created
            client.startConnection(object : BillingClientStateListener {
                override fun onBillingSetupFinished(result: BillingResult) {
                    connecting = null
                    created.complete(result.responseCode == BillingClient.BillingResponseCode.OK)
                }

                override fun onBillingServiceDisconnected() {
                    // Не вызывать connect() отсюда: этот callback может прийти, пока connect() ещё ждёт.
                    // A disconnect before setup finished must still release the waiting caller.
                    if (created.complete(false)) clearConnecting(created)
                    scheduleReconnect()
                }
            })
            created
        }
        // Play Store frozen or missing: give up instead of leaving the paywall and refresh hanging.
        val connected = kotlinx.coroutines.withTimeoutOrNull(CONNECT_TIMEOUT_MS) { pending.await() }
        if (connected == null && pending.complete(false)) clearConnecting(pending)
        return connected == true
    }

    private fun clearConnecting(attempt: kotlinx.coroutines.CompletableDeferred<Boolean>) {
        if (connecting === attempt) connecting = null
    }

    private fun scheduleReconnect() {
        if (reconnectAttempt >= MAX_RECONNECT) return
        if (!reconnectScheduled.compareAndSet(false, true)) return
        reconnectAttempt += 1
        scope.launch {
            delay(RECONNECT_DELAY_MS * reconnectAttempt)
            reconnectScheduled.set(false)
            if (connect()) refresh()
        }
    }

    private class SubscriptionCache(context: Context) {
        private val prefs = SecurePreferences.open(context, PREFS)
        private val encrypted = !SecurePreferences.plaintextFallbackUsed

        /** Просроченный или незашифрованный кэш не открывает Premium. */
        fun readFresh(now: Long = System.currentTimeMillis()): Boolean {
            if (!encrypted) return false
            return PremiumPolicy.cachedEntitlement(
                nowMs = now,
                checkedAtMs = prefs.getLong(KEY_CHECKED_AT, 0L),
                cachedSubscribed = prefs.getBoolean(KEY_SUBSCRIBED, false),
            )
        }

        fun checkedAtMs(): Long = if (encrypted) prefs.getLong(KEY_CHECKED_AT, 0L) else 0L

        fun isFresh(now: Long = System.currentTimeMillis()): Boolean {
            val checkedAt = checkedAtMs()
            return checkedAt > 0L &&
                now - checkedAt in -PremiumPolicy.CACHE_CLOCK_SKEW_MS..PremiumPolicy.SUBSCRIPTION_CACHE_TTL_MS
        }

        fun save(subscribed: Boolean) {
            if (!encrypted) return
            prefs.edit()
                .putBoolean(KEY_SUBSCRIBED, subscribed)
                .putLong(KEY_CHECKED_AT, System.currentTimeMillis())
                .apply()
        }

        fun pendingAcks(): Set<String> {
            if (!encrypted) return emptySet()
            return prefs.getStringSet(KEY_PENDING_ACKS, emptySet()).orEmpty()
        }

        fun addPendingAck(token: String) {
            if (!encrypted || token.isBlank()) return
            prefs.edit().putStringSet(KEY_PENDING_ACKS, pendingAcks() + token).apply()
        }

        fun removePendingAck(token: String) {
            if (!encrypted) return
            prefs.edit().putStringSet(KEY_PENDING_ACKS, pendingAcks() - token).apply()
        }

        companion object {
            private const val PREFS = "truckorig_billing"
            private const val KEY_SUBSCRIBED = "is_subscribed"
            private const val KEY_CHECKED_AT = "last_online_check_at"
            private const val KEY_PENDING_ACKS = "pending_ack_tokens"
        }
    }

    companion object {
        private const val MAX_RECONNECT = 3
        private const val RECONNECT_DELAY_MS = 1_500L
        private const val CONNECT_TIMEOUT_MS = 15_000L
    }
}
