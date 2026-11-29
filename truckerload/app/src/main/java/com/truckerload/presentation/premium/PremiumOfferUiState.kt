package com.truckerload.presentation.premium

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.stringResource
import com.truckerload.R
import com.truckerload.domain.premium.PremiumOfferPrice
import com.truckerload.domain.premium.PremiumOfferQuote
import com.truckerload.domain.premium.PremiumPlan

/** The Play offer as one screen sees it: not asked yet, or Play's answer (null when Play was silent). */
@Stable
class PremiumOfferUiState {
    var loaded by mutableStateOf(false)
        internal set
    var quote by mutableStateOf<PremiumOfferQuote?>(null)
        internal set

    /** Play's formatted price, never a hardcoded catalog number. */
    val price: String? get() = PremiumOfferPrice.fromPlay(quote?.formattedPrice)
}

/** One Play query per screen; the price pill and the button share it. */
@Composable
fun rememberPremiumOffer(): PremiumOfferUiState {
    val access = rememberPremiumAccess()
    val state = remember { PremiumOfferUiState() }
    LaunchedEffect(access) {
        state.quote = runCatching { access.loadOffer() }.getOrNull()
        state.loaded = true
    }
    return state
}

/** Pill copy: trial + Play price, paid Play price, or neutral Play wording with no number. */
@Composable
internal fun pricePillText(offer: PremiumOfferUiState): String {
    val price = offer.price
    return when {
        price == null -> stringResource(R.string.premium_price_pill_no_price)

        offer.quote?.includesFreeMonth == true -> stringResource(R.string.premium_price_pill, price)

        else -> {
            // Any other free trial Play returns (e.g. the planned 7 days) is named from the offer.
            val trial = trialLabel(offer.quote?.plan(PremiumPlan.MONTHLY)?.freeTrialPeriod)
            if (trial != null) {
                stringResource(R.string.premium_price_pill_trial, trial, price)
            } else {
                stringResource(R.string.premium_price_pill_paid, price)
            }
        }
    }
}
