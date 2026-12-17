package com.truckerload.domain.geo

import java.util.Locale

data class UsState(val code: String, val name: String)

/**
 * Home state picker values (GB-137 area 4 #3): the 50 US states plus DC, ordered by name and stored as the
 * 2-letter uppercase code ("PA"). Blank means not set. iOS uses the same list, storage and migration.
 */
object UsStates {
    val all: List<UsState> = listOf(
        UsState("AL", "Alabama"),
        UsState("AK", "Alaska"),
        UsState("AZ", "Arizona"),
        UsState("AR", "Arkansas"),
        UsState("CA", "California"),
        UsState("CO", "Colorado"),
        UsState("CT", "Connecticut"),
        UsState("DE", "Delaware"),
        UsState("DC", "District of Columbia"),
        UsState("FL", "Florida"),
        UsState("GA", "Georgia"),
        UsState("HI", "Hawaii"),
        UsState("ID", "Idaho"),
        UsState("IL", "Illinois"),
        UsState("IN", "Indiana"),
        UsState("IA", "Iowa"),
        UsState("KS", "Kansas"),
        UsState("KY", "Kentucky"),
        UsState("LA", "Louisiana"),
        UsState("ME", "Maine"),
        UsState("MD", "Maryland"),
        UsState("MA", "Massachusetts"),
        UsState("MI", "Michigan"),
        UsState("MN", "Minnesota"),
        UsState("MS", "Mississippi"),
        UsState("MO", "Missouri"),
        UsState("MT", "Montana"),
        UsState("NE", "Nebraska"),
        UsState("NV", "Nevada"),
        UsState("NH", "New Hampshire"),
        UsState("NJ", "New Jersey"),
        UsState("NM", "New Mexico"),
        UsState("NY", "New York"),
        UsState("NC", "North Carolina"),
        UsState("ND", "North Dakota"),
        UsState("OH", "Ohio"),
        UsState("OK", "Oklahoma"),
        UsState("OR", "Oregon"),
        UsState("PA", "Pennsylvania"),
        UsState("RI", "Rhode Island"),
        UsState("SC", "South Carolina"),
        UsState("SD", "South Dakota"),
        UsState("TN", "Tennessee"),
        UsState("TX", "Texas"),
        UsState("UT", "Utah"),
        UsState("VT", "Vermont"),
        UsState("VA", "Virginia"),
        UsState("WA", "Washington"),
        UsState("WV", "West Virginia"),
        UsState("WI", "Wisconsin"),
        UsState("WY", "Wyoming"),
    )

    private val byCode: Map<String, UsState> = all.associateBy { it.code }

    /** Trimmed uppercase code when it is a US state or DC; blank for anything else (old country codes too). */
    fun normalize(raw: String?): String {
        val code = raw?.trim()?.uppercase(Locale.US).orEmpty()
        return if (code in byCode) code else ""
    }

    fun isValid(raw: String?): Boolean = normalize(raw).isNotEmpty()

    /** "Pennsylvania (PA)", or blank when not set or not a US state. */
    fun label(raw: String?): String = byCode[normalize(raw)]?.let { it.name + " (" + it.code + ")" }.orEmpty()
}
