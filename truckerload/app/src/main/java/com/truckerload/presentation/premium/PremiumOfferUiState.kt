package com.truckerload.presentation.premium

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.truckerload.domain.premium.PremiumOfferPrice
import com.truckerload.domain.premium.PremiumOfferQuote
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.coroutines.cancellation.CancellationException

/** The Play offer as one screen sees it: not asked yet, or Play's answer (null when Play was silent). */
@Stable
class PremiumOfferUiState {
    var loaded by mutableStateOf(false)
        internal set
    var quote by mutableStateOf<PremiumOfferQuote?>(null)
        internal set

    /** Bumped by [retry]; the loader restarts on each new value. */
    var attempt by mutableIntStateOf(0)
        private set

    /** Play's formatted price, never a hardcoded catalog number. */
    val price: String? get() = PremiumOfferPrice.fromPlay(quote?.formattedPrice)

    /** Play answered (or timed out) without a price: show "Try again", not a blind Continue (6#8). */
    val failed: Boolean get() = loaded && price == null

    fun retry() {
        loaded = false
        quote = null
        attempt++
    }
}

/** One Play query per screen; the price pill and the button share it. */
@Composable
fun rememberPremiumOffer(): PremiumOfferUiState {
    val access = rememberPremiumAccess()
    val state = remember { PremiumOfferUiState() }
    LaunchedEffect(access, state.attempt) {
        // A connected but stuck BillingClient must not spin forever (6#8).
        val result = runCatching { withTimeoutOrNull(OFFER_TIMEOUT_MS) { access.loadOffer() } }
        (result.exceptionOrNull() as? CancellationException)?.let { throw it }
        state.quote = result.getOrNull()
        state.loaded = true
    }
    return state
}

private const val OFFER_TIMEOUT_MS = 15_000L
