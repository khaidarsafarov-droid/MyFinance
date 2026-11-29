package com.truckerload.presentation.screens.home

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Locale

class HomeMonthLabelsTest {

    @Test
    fun russianStandaloneMonth_usesNominativeNotGenitive() {
        val label = formatHomeMonthLabel(9, 2026, Locale.forLanguageTag("ru"))
        assertTrue(label, label.contains("Сентябрь"))
        assertFalse(label, label.contains("Сентября"))
        assertTrue(label, label.endsWith("2026"))
    }

    @Test
    fun englishMonth_titleCaseWithYear() {
        assertEquals("September 2026", formatHomeMonthLabel(9, 2026, Locale.US))
    }
}
