package com.truckerload.presentation.screens.add

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Locale

class AddLoadDateFormatTest {
    @Test
    fun blankStaysEmpty() {
        assertEquals("", formatAddLoadDate("", Locale.US))
    }

    @Test
    fun isoDateIsLocalized() {
        val us = formatAddLoadDate("2026-11-29", Locale.US)
        assertTrue(us.contains("29"))
        assertTrue(us.contains("Nov") || us.contains("11"))
    }
}
