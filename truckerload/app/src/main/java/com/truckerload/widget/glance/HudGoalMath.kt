package com.truckerload.widget.glance

import kotlin.math.floor
import kotlin.math.round

/**
 * Arc fill and caption from gross ÷ goal only.
 * 99.6% stays at 99 so the ring never reads 100% before the goal is actually met.
 */
internal object HudGoalMath {
    private const val PERCENT_SCALE = 100.0
    private const val FULL_PERCENT = 100
    private const val MAX_PERCENT_BEFORE_GOAL = 99

    fun goalMet(gross: Double, goal: Double): Boolean = goal > 0.0 && gross >= goal

    /** 0..1. Under the goal this stays strictly below 1. */
    fun fraction(gross: Double, goal: Double): Float {
        if (goal <= 0.0 || gross <= 0.0) return 0f
        return (gross / goal).toFloat().coerceIn(0f, 1f)
    }

    fun percent(gross: Double, goal: Double): Int {
        if (goal <= 0.0 || gross <= 0.0) return 0
        val raw = gross / goal * PERCENT_SCALE
        return if (gross >= goal) {
            round(raw).toInt().coerceAtLeast(FULL_PERCENT)
        } else {
            floor(raw).toInt().coerceIn(0, MAX_PERCENT_BEFORE_GOAL)
        }
    }
}
