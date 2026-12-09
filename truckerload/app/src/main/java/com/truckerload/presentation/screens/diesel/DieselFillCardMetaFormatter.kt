package com.truckerload.presentation.screens.diesel

import com.truckerload.domain.model.Diesel
import com.truckerload.domain.money.UnitPrice
import com.truckerload.domain.units.DisplayUnits
import com.truckerload.domain.units.MeasurementUnits
import java.math.RoundingMode
import java.text.NumberFormat
import java.util.Locale

/** One-line diesel fill summary for journal cards (volume, list/discount unit price, savings). */
internal object DieselFillCardMetaFormatter {

    @Suppress("LongParameterList")
    fun format(
        diesel: Diesel,
        withDiscountFormat: String,
        listOnlyFormat: String,
        savedSuffixFormat: String,
        formatSavedAmount: (Double) -> String,
        locale: Locale = Locale.getDefault(),
        gallonsUnit: String = "gal",
        litersUnit: String = "L",
    ): String {
        val gallons = diesel.gallons?.takeIf { it > 0.0 } ?: return ""
        val metric = DisplayUnits.isMetric
        val volume = if (metric) MeasurementUnits.displayVolume(gallons, true) else gallons
        val unit = if (metric) litersUnit else gallonsUnit
        val gallonsLabel = String.format(locale, "%.2f %s", volume, unit)

        val list = diesel.pricePerGallon?.takeIf { it.isPositive() }
        val discount = diesel.discountPricePerGallon?.takeIf { it.isPositive() }
        val listLabel = list?.let { formatPumpPrice(it, metric, unit) }
        val discountLabel = discount?.let { formatPumpPrice(it, metric, unit) }
        val cheaper = list != null && discount != null && discount < list
        val line = priceLine(
            gallonsLabel,
            listLabel to discountLabel,
            cheaper,
            withDiscountFormat to listOnlyFormat,
            locale,
        )

        val savedSuffix = diesel.savingsAmount
            ?.takeIf { it.isPositive() }
            ?.let { String.format(locale, savedSuffixFormat, formatSavedAmount(it.cents / 100.0)) }

        return line + (savedSuffix ?: "")
    }

    private fun priceLine(
        gallonsLabel: String,
        prices: Pair<String?, String?>,
        cheaper: Boolean,
        formats: Pair<String, String>,
        locale: Locale,
    ): String {
        val (listLabel, discountLabel) = prices
        val (withDiscountFormat, listOnlyFormat) = formats
        return if (cheaper && listLabel != null && discountLabel != null) {
            String.format(locale, withDiscountFormat, gallonsLabel, listLabel, discountLabel)
        } else if (listLabel != null) {
            String.format(locale, listOnlyFormat, gallonsLabel, listLabel)
        } else if (discountLabel != null) {
            String.format(locale, listOnlyFormat, gallonsLabel, discountLabel)
        } else {
            gallonsLabel
        }
    }

    private fun formatPumpPrice(price: UnitPrice, metric: Boolean, unit: String): String {
        val perGallon = price.thousandths / THOUSANDTHS_PER_DOLLAR
        val shown = if (metric) MeasurementUnits.displayPricePerVolume(perGallon, true) else perGallon
        // Pump prices are dollars. A ru/es phone locale must not print ₽ or another currency.
        val currency = NumberFormat.getCurrencyInstance(Locale.US)
        currency.minimumFractionDigits = PUMP_PRICE_DECIMALS
        currency.maximumFractionDigits = PUMP_PRICE_DECIMALS
        currency.roundingMode = RoundingMode.HALF_UP
        return currency.format(shown) + "/" + unit
    }

    private const val THOUSANDTHS_PER_DOLLAR = 1000.0
    private const val PUMP_PRICE_DECIMALS = 3
}
