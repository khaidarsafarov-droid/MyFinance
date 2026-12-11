package com.truckerload.presentation.screens.diesel

import com.truckerload.domain.model.Diesel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import com.truckerload.domain.money.Money
import com.truckerload.domain.money.UnitPrice

class DieselFillCardMetaFormatterTest {

    private fun diesel(
        gallons: Double? = 500.0,
        pricePerGallon: Double? = 5.20,
        discountPricePerGallon: Double? = 4.60,
    ) = Diesel(
        id = 1,
        weekNumber = 35,
        year = 2026,
        weekLabel = "W35",
        weekStartDate = "2026-08-23",
        weekEndDate = "2026-08-29",
        totalAmount = Money.fromDollars(2300.0),
        gallons = gallons,
        pricePerGallon = pricePerGallon?.let(UnitPrice::fromDollars),
        discountPricePerGallon = discountPricePerGallon?.let(UnitPrice::fromDollars),
        location = "Pilot",
        rawExtractedText = "",
        sourceFileName = null,
        addedAt = 0L,
    )

    @Test
    fun format_showsListAndDiscountPricePerGallon() {
        val line = DieselFillCardMetaFormatter.format(
            diesel = diesel(),
            withDiscountFormat = "%1\$s · %2\$s → %3\$s",
            listOnlyFormat = "%1\$s · %2\$s",
            savedSuffixFormat = " · −%1\$s",
            formatSavedAmount = { String.format(java.util.Locale.US, "%.2f", it) },
            locale = java.util.Locale.US,
        )
        assertTrue(line.contains("500.00 gal"))
        assertTrue(line.contains("5.20"))
        assertTrue(line.contains("4.60"))
        assertTrue(line.contains("→"))
        assertTrue(line.contains("300.00"))
    }

    @Test
    fun format_withoutDiscount_showsListPriceOnly() {
        val line = DieselFillCardMetaFormatter.format(
            diesel = diesel(discountPricePerGallon = null),
            withDiscountFormat = "%1\$s · %2\$s → %3\$s",
            listOnlyFormat = "%1\$s · %2\$s",
            savedSuffixFormat = " · −%1\$s",
            formatSavedAmount = { it.toString() },
            locale = java.util.Locale.US,
        )
        assertEquals("500.00 gal · \$5.200/gal", line)
    }

    @Test
    fun format_gallonsOnly_whenNoPrices() {
        val line = DieselFillCardMetaFormatter.format(
            diesel = diesel(pricePerGallon = null, discountPricePerGallon = null),
            withDiscountFormat = "",
            listOnlyFormat = "",
            savedSuffixFormat = "",
            formatSavedAmount = { it.toString() },
            locale = java.util.Locale.US,
        )
        assertEquals("500.00 gal", line)
    }

    @Test
    fun format_keepsThreeDecimalPumpPrice() {
        val line = DieselFillCardMetaFormatter.format(
            diesel = diesel(gallons = 86.4, pricePerGallon = 3.899, discountPricePerGallon = 3.649),
            withDiscountFormat = "%1\$s · %2\$s → %3\$s",
            listOnlyFormat = "%1\$s · %2\$s",
            savedSuffixFormat = "",
            formatSavedAmount = { it.toString() },
            locale = java.util.Locale.US,
        )
        assertTrue(line, line.contains("\$3.899/gal"))
        assertTrue(line, line.contains("\$3.649/gal"))
        assertTrue(!line.contains("\$3.90"))
        assertTrue(!line.contains("\$3.65/"))
    }

    @Test
    fun format_russianLocale_keepsDollarPumpPrice() {
        val line = DieselFillCardMetaFormatter.format(
            diesel = diesel(gallons = 86.4, pricePerGallon = 3.899, discountPricePerGallon = 3.649),
            withDiscountFormat = "%1\$s · %2\$s → %3\$s",
            listOnlyFormat = "%1\$s · %2\$s",
            savedSuffixFormat = "",
            formatSavedAmount = { it.toString() },
            locale = java.util.Locale("ru", "RU"),
        )
        assertTrue(line, line.contains("\$3.899"))
        assertTrue(line, line.contains("\$3.649"))
        assertTrue(!line.contains("₽"))
        assertTrue(!line.contains("руб"))
    }
}
