package com.truckerload.presentation.screens.home

import java.text.NumberFormat
import java.util.Locale

/** Locale-aware "0 %" / "0%" so French typography is not broken by a "0%" string strip. */
private const val PERCENT_SCALE = 100.0

internal fun formatGoalPercent(percent: Float, locale: Locale): String {
    val formatter = NumberFormat.getPercentInstance(locale)
    formatter.maximumFractionDigits = 0
    formatter.minimumFractionDigits = 0
    val ratio = percent.toInt().coerceAtLeast(0) / PERCENT_SCALE
    return formatter.format(ratio)
}
