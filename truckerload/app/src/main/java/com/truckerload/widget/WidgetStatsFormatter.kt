package com.truckerload.widget

import com.truckerload.domain.units.DisplayUnits
import com.truckerload.domain.units.MeasurementUnits
import java.util.Locale

object WidgetStatsFormatter {
    private const val TENTHS = 10.0
    private const val THOUSAND = 1_000.0
    private const val MILLION = 1_000_000.0

    /** Below this a thousand shows one decimal ($99.9k); above, whole k up to the M switch. */
    private const val SHORT_K_DECIMAL_LIMIT = 99_950.0
    private const val SHORT_K_LIMIT = 999_500.0

    fun formatGross(value: Double): String = String.format(Locale.US, "%,.0f$", value)

    /** USD with leading dollar sign for home-screen widget. */
    fun formatGrossUsd(value: Double): String = String.format(Locale.US, "$%,.0f", value)

    fun formatCpm(value: Double): String = String.format(Locale.US, "%.2f$", value)

    fun formatMiles(value: Double): String {
        val shown = MeasurementUnits.displayDistance(value)
        val suffix = if (DisplayUnits.isMetric) " km" else " mi"
        return String.format(Locale.US, "%,.0f", shown) + suffix
    }

    /** Compact value for bento cell (no unit suffix — label carries context). */
    @Suppress("MaxLineLength")
    fun formatMilesShort(value: Double): String = String.format(Locale.US, "%,.0f", MeasurementUnits.displayDistance(value))

    fun formatProgressPercent(progress: Float): String = String.format(Locale.US, "%.1f%%", progress.coerceAtLeast(0f))

    /** Ring hole copy: `0%`, `72%`, `130%`, or `72.4%` — no `0,0%` clutter. */
    fun formatRingPercent(progress: Float): String {
        val p = progress.coerceAtLeast(0f)
        val nearest = kotlin.math.round(p)
        return if (kotlin.math.abs(p - nearest) < 0.05f) {
            String.format(Locale.US, "%.0f%%", nearest)
        } else {
            String.format(Locale.US, "%.1f%%", p)
        }
    }

    fun formatRpmPerMile(context: android.content.Context, rpm: Double): String {
        val shown = MeasurementUnits.displayRatePerDistance(rpm)
        val res = if (DisplayUnits.isMetric) {
            com.truckerload.R.string.rpm_per_km_format
        } else {
            com.truckerload.R.string.rpm_per_mile_format
        }
        return context.getString(res, shown)
    }

    /** Sketch cabin copy: `RPM 2$` (whole dollars) or `RPM 2.46$`. */
    fun formatWidgetRpm(rpm: Double): String {
        val amount = if (kotlin.math.abs(rpm - kotlin.math.round(rpm)) < 0.05) {
            String.format(Locale.US, "%.0f$", kotlin.math.round(rpm))
        } else {
            String.format(Locale.US, "%.2f$", rpm)
        }
        return "RPM $amount"
    }

    /** Mockup metric value: `$1.74`. */
    @Suppress("MaxLineLength")
    fun formatUsdRpm(rpm: Double): String = String.format(Locale.US, "$%.2f", MeasurementUnits.displayRatePerDistance(rpm))

    @Deprecated("Use formatRpmPerMile(context, rpm) for localized unit")
    fun formatRpmPerMile(rpm: Double): String {
        val shown = MeasurementUnits.displayRatePerDistance(rpm)
        val suffix = if (DisplayUnits.isMetric) "/km" else "/mi"
        return String.format(Locale.US, "$%.2f$suffix", shown)
    }

    /**
     * Compact USD for tight widget cells: `$950`, `$3.8k`, `$11.6k`, `$116k`, `$1.2M`.
     * A trailing `.0` is dropped (`$4k`, not `$4.0k`).
     */
    fun formatShortUsd(value: Double): String {
        val v = kotlin.math.abs(value)
        val sign = if (value < 0) "-" else ""
        fun oneDecimal(x: Double, suffix: String): String {
            val rounded = kotlin.math.round(x * TENTHS) / TENTHS
            val body = if (rounded == kotlin.math.floor(rounded)) {
                String.format(Locale.US, "%.0f", rounded)
            } else {
                String.format(Locale.US, "%.1f", rounded)
            }
            return "$sign$$body$suffix"
        }
        return when {
            v < THOUSAND -> String.format(Locale.US, "%s$%.0f", sign, v)
            v < SHORT_K_DECIMAL_LIMIT -> oneDecimal(v / THOUSAND, "k")
            v < SHORT_K_LIMIT -> String.format(Locale.US, "%s$%.0fk", sign, v / THOUSAND)
            else -> oneDecimal(v / MILLION, "M")
        }
    }

    fun avgRpm(totalRate: Double, totalMiles: Double): Double = if (totalMiles > 0) totalRate / totalMiles else 0.0

    /** Compact pace for widget inline row, e.g. $607/d */
    fun formatDailyPaceShort(value: Double): String {
        if (value <= 0.0) return "$0/d"
        val hasFraction = kotlin.math.abs(value - value.toLong()) > 0.009
        return if (hasFraction) {
            String.format(Locale.US, "$%,.2f/d", value)
        } else {
            String.format(Locale.US, "$%,.0f/d", value)
        }
    }

    /** Pace as gross per active day, e.g. $607/day or $607.50/day */
    fun formatDailyPace(value: Double): String {
        if (value <= 0.0) return "$0/day"
        val hasFraction = kotlin.math.abs(value - value.toLong()) > 0.009
        return if (hasFraction) {
            String.format(Locale.US, "$%,.2f/day", value)
        } else {
            String.format(Locale.US, "$%,.0f/day", value)
        }
    }

    /**
     * RemoteViews has no auto-size on API 24–25. Shrink the hero amount so
     * `$50,000` still fits beside the ring without changing widget bounds.
     */
    fun amountSp(formattedUsd: String, defaultSp: Float): Float = when {
        formattedUsd.length >= 10 -> (defaultSp * 0.55f).coerceAtLeast(12f)
        formattedUsd.length >= 8 -> (defaultSp * 0.68f).coerceAtLeast(13f)
        formattedUsd.length >= 7 -> (defaultSp * 0.80f).coerceAtLeast(14f)
        else -> defaultSp
    }

    /** Percent inside the ring (`24.8%` / `100.0%`) — always a short string. */
    fun percentSp(defaultSp: Float): Float = defaultSp.coerceIn(8f, 16f)
}
