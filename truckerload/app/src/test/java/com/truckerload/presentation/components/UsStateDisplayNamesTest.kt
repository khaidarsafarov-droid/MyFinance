package com.truckerload.presentation.components

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test
import java.util.Locale

class UsStateDisplayNamesTest {

    @Test
    fun englishUsesEndonymsAndIncludesAkHiPr() {
        val en = Locale.US
        assertEquals("California", getStateDisplayName("CA", en))
        assertEquals("Alaska", getStateDisplayName("ak", en))
        assertEquals("Hawaii", getStateDisplayName("HI", en))
        assertEquals("Puerto Rico", getStateDisplayName("PR", en))
        assertEquals("Washington, D.C.", getStateDisplayName("DC", en))
    }

    @Test
    fun russianKeepsExistingNamesAndAddsAkHiPr() {
        val ru = Locale.forLanguageTag("ru")
        assertEquals("Калифорния", getStateDisplayName("CA", ru))
        assertEquals("Аляска", getStateDisplayName("AK", ru))
        assertEquals("Гавайи", getStateDisplayName("HI", ru))
        assertEquals("Пуэрто-Рико", getStateDisplayName("PR", ru))
    }

    @Test
    fun spanishAndFrenchOverrideOnlyWhenTheyDiffer() {
        assertEquals("Nueva York", getStateDisplayName("NY", Locale.forLanguageTag("es")))
        assertEquals("Texas", getStateDisplayName("TX", Locale.forLanguageTag("es")))
        assertEquals("Californie", getStateDisplayName("CA", Locale.FRENCH))
        assertEquals("Texas", getStateDisplayName("TX", Locale.FRENCH))
    }

    @Test
    fun unknownCodeStaysTheCode_notACountryName() {
        val us = Locale.US
        assertEquals("US", getStateDisplayName("US", us))
        assertNotEquals(us.getDisplayCountry(), getStateDisplayName("US", us))
        assertEquals("ZZ", getStateDisplayName("ZZ", us))
    }
}
