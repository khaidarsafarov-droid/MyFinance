package com.truckerload.widget

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class WidgetStatsFormatterTest {

    @Test
    fun formatGrossUsd_zeroAndLarge() {
        assertEquals("$0", WidgetStatsFormatter.formatGrossUsd(0.0))
        assertEquals("$1,234", WidgetStatsFormatter.formatGrossUsd(1234.4))
    }

    @Test
    fun formatCpm_twoDecimals() {
        assertEquals("2.46$", WidgetStatsFormatter.formatCpm(2.456))
        assertEquals("0.00$", WidgetStatsFormatter.formatCpm(0.0))
    }

    @Test
    fun formatMilesShort_thousandsSeparator() {
        assertEquals("1,250", WidgetStatsFormatter.formatMilesShort(1250.4))
        assertEquals("0", WidgetStatsFormatter.formatMilesShort(0.0))
    }

    @Test
    fun formatProgressPercent_keepsValuesAbove100() {
        assertEquals("0.0%", WidgetStatsFormatter.formatProgressPercent(-5f))
        assertEquals("0.0%", WidgetStatsFormatter.formatProgressPercent(0f))
        assertEquals("42.5%", WidgetStatsFormatter.formatProgressPercent(42.5f))
        assertEquals("100.0%", WidgetStatsFormatter.formatProgressPercent(100f))
        assertEquals("130.0%", WidgetStatsFormatter.formatProgressPercent(130f))
        assertEquals("245.0%", WidgetStatsFormatter.formatProgressPercent(245f))
    }

    @Test
    fun formatRingPercent_dropsUselessDecimals() {
        assertEquals("0%", WidgetStatsFormatter.formatRingPercent(0f))
        assertEquals("0%", WidgetStatsFormatter.formatRingPercent(-2f))
        assertEquals("72%", WidgetStatsFormatter.formatRingPercent(72f))
        assertEquals("72.4%", WidgetStatsFormatter.formatRingPercent(72.4f))
        assertEquals("100%", WidgetStatsFormatter.formatRingPercent(100f))
        assertEquals("130%", WidgetStatsFormatter.formatRingPercent(130f))
        assertEquals("130.4%", WidgetStatsFormatter.formatRingPercent(130.4f))
        assertEquals("245%", WidgetStatsFormatter.formatRingPercent(245f))
        assertEquals("245.4%", WidgetStatsFormatter.formatRingPercent(245.4f))
    }

    @Test
    fun avgRpm_zeroMilesSafe() {
        assertEquals(0.0, WidgetStatsFormatter.avgRpm(2500.0, 0.0), 0.0)
        assertEquals(2.5, WidgetStatsFormatter.avgRpm(2500.0, 1000.0), 0.001)
    }

    @Test
    fun formatDailyPaceShort_zeroAndFractional() {
        assertEquals("$0/d", WidgetStatsFormatter.formatDailyPaceShort(0.0))
        assertEquals("$0/d", WidgetStatsFormatter.formatDailyPaceShort(-10.0))
        assertEquals("$607/d", WidgetStatsFormatter.formatDailyPaceShort(607.0))
        assertTrue(WidgetStatsFormatter.formatDailyPaceShort(607.5).startsWith("$607.50"))
    }

    @Test
    fun formatRpmPerMile_legacyDollarFormat() {
        assertEquals("$2.46/mi", WidgetStatsFormatter.formatRpmPerMile(2.46))
    }

    @Test
    fun formatWidgetRpm_matchesCabinSketch() {
        assertEquals("RPM 2$", WidgetStatsFormatter.formatWidgetRpm(2.0))
        assertEquals("RPM 2$", WidgetStatsFormatter.formatWidgetRpm(1.96))
        assertEquals("RPM 2.46$", WidgetStatsFormatter.formatWidgetRpm(2.46))
    }

    @Test
    fun formatUsdRpm_alwaysTwoDecimals() {
        assertEquals("$1.74", WidgetStatsFormatter.formatUsdRpm(1.74))
        assertEquals("$2.00", WidgetStatsFormatter.formatUsdRpm(2.0))
    }

    @Test
    fun formatMiles_usesEnglishUnitSuffix() {
        assertEquals("1,250 mi", WidgetStatsFormatter.formatMiles(1250.4))
    }

    @Test
    fun formatDailyPace_usesEnglishDaySuffix() {
        assertEquals("$0/day", WidgetStatsFormatter.formatDailyPace(0.0))
        assertEquals("$607/day", WidgetStatsFormatter.formatDailyPace(607.0))
        assertTrue(WidgetStatsFormatter.formatDailyPace(607.5).endsWith("/day"))
    }

    @Test
    fun amountSp_shrinksLongUsdStrings() {
        assertEquals(22f, WidgetStatsFormatter.amountSp("$7,109", 22f), 0.01f)
        assertTrue(WidgetStatsFormatter.amountSp("$15,000", 22f) < 22f)
        assertTrue(
            WidgetStatsFormatter.amountSp("$100,000", 22f)
                < WidgetStatsFormatter.amountSp("$15,000", 22f),
        )
        assertTrue(WidgetStatsFormatter.amountSp("$100,000", 22f) >= 12f)
    }

    @Test
    fun percentSp_staysInsideRingBounds() {
        assertEquals(13f, WidgetStatsFormatter.percentSp(13f), 0.01f)
        assertEquals(16f, WidgetStatsFormatter.percentSp(20f), 0.01f)
        assertEquals(8f, WidgetStatsFormatter.percentSp(4f), 0.01f)
    }

    @Test
    fun formatShortUsd_compactsForTheHud() {
        assertEquals("$0", WidgetStatsFormatter.formatShortUsd(0.0))
        assertEquals("$950", WidgetStatsFormatter.formatShortUsd(950.0))
        assertEquals("$3.8k", WidgetStatsFormatter.formatShortUsd(3_800.0))
        assertEquals("$11.6k", WidgetStatsFormatter.formatShortUsd(11_606.0))
        assertEquals("$13k", WidgetStatsFormatter.formatShortUsd(13_000.0))
        assertEquals("$116k", WidgetStatsFormatter.formatShortUsd(116_000.0))
        assertEquals("$1.2M", WidgetStatsFormatter.formatShortUsd(1_200_000.0))
    }
}
