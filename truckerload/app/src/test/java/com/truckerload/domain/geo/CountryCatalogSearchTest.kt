package com.truckerload.domain.geo

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Locale

class CountryCatalogSearchTest {

    private val us = CountryCatalog.byIso2("US")!!
    private val fr = CountryCatalog.byIso2("FR")!!

    @Test
    fun letterQuery_doesNotMatchEveryCountryViaEmptyDialFilter() {
        val locale = Locale.ENGLISH
        assertTrue(CountryCatalog.matchesSearch(fr, "France", locale))
        assertFalse(CountryCatalog.matchesSearch(us, "France", locale))
        assertTrue(CountryCatalog.filterCountries("Spain", locale).all { it.iso2 == "ES" || it.nameEn.contains("Spain") })
    }

    @Test
    fun digitQuery_matchesDialCodeOnly() {
        val hits = CountryCatalog.filterCountries("33", Locale.ENGLISH)
        assertTrue(hits.any { it.iso2 == "FR" })
        assertFalse(hits.any { it.iso2 == "US" })
    }

    @Test
    fun spanishAndFrenchDisplayNames_areSearchable() {
        val esHits = CountryCatalog.filterCountries("Estados", Locale("es"))
        assertTrue(esHits.any { it.iso2 == "US" })
        val frHits = CountryCatalog.filterCountries("États", Locale.FRENCH)
        assertTrue(frHits.any { it.iso2 == "US" } || CountryCatalog.filterCountries("Unis", Locale.FRENCH).any { it.iso2 == "US" })
    }

    @Test
    fun emptyQuery_returnsFullList() {
        assertTrue(CountryCatalog.filterCountries("  ", Locale.ENGLISH).size == CountryCatalog.countries.size)
    }
}
