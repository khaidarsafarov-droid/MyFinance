package com.truckerload.domain.premium

import java.util.Locale

/**
 * Derived paywall amounts. Every number starts from Play micros and the currency code
 * on the quote. Nothing here is a catalog price.
 */
object PaywallPlanMath {
    fun currencyCode(quote: PremiumOfferQuote): String? {
        val year = quote.yearly?.priceCurrencyCode?.takeIf { it.isNotBlank() }
        val month = quote.monthly?.priceCurrencyCode?.takeIf { it.isNotBlank() }
        return year ?: month
    }

    /** Yearly price split into 12 months, in Play's currency. Null without a code or a price. */
    fun perMonth(quote: PremiumOfferQuote, locale: Locale): String? {
        val yearly = quote.yearly ?: return null
        val code = yearly.priceCurrencyCode?.takeIf { it.isNotBlank() } ?: currencyCode(quote)
        val micros = PremiumOfferPrice.fractionDigits(code)?.let { digits ->
            PremiumOfferPrice.perMonthMicros(yearly.priceAmountMicros, digits)
        }
        return micros?.let { PremiumOfferPrice.formatMicros(it, code, locale) }
    }

    /** Dollar (or other currency) savings of yearly versus 12 monthly charges. */
    fun savings(quote: PremiumOfferQuote, locale: Locale): String? {
        val micros = quote.yearlySavingsMicros ?: return null
        return PremiumOfferPrice.formatMicros(micros, currencyCode(quote), locale)
    }

    /** Zero in the selected plan's currency, for "cancel for $0". */
    fun zero(plan: PremiumPlanQuote?, locale: Locale): String? =
        PremiumOfferPrice.formatMicros(0L, plan?.priceCurrencyCode, locale)
}
