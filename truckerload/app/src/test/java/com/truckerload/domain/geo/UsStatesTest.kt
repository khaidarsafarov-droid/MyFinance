package com.truckerload.domain.geo

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class UsStatesTest {
    @Test
    fun fiftyStatesPlusDc() {
        assertEquals(51, UsStates.all.size)
        assertEquals(51, UsStates.all.map { it.code }.toSet().size)
        assertTrue(UsStates.all.all { it.code.length == 2 && it.code == it.code.uppercase() })
    }

    @Test
    fun validCodesAreTrimmedAndUppercased() {
        assertEquals("PA", UsStates.normalize(" pa "))
        assertEquals("DC", UsStates.normalize("dc"))
    }

    @Test
    fun countryCodesAndJunkAreCleared() {
        assertEquals("", UsStates.normalize("RU"))
        assertEquals("", UsStates.normalize("US"))
        assertEquals("", UsStates.normalize("Pennsylvania"))
        assertEquals("", UsStates.normalize(null))
    }

    @Test
    fun labelShowsNameAndCode() {
        assertEquals("Texas (TX)", UsStates.label("tx"))
        assertEquals("", UsStates.label("UA"))
    }
}
