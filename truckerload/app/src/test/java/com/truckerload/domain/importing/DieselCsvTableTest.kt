package com.truckerload.domain.importing

import org.junit.Assert.assertEquals
import org.junit.Test

class DieselCsvTableTest {

    @Test
    fun parse_keepsQuotedCommasAndEscapedQuotes() {
        val text = "Date,Location,Amount\r\n2026-08-18,\"Total Energies, Dallas\",\"40.00\"\n" +
            "2026-08-19,\"Say \"\"Hi\"\"\",44.00\n"
        val rows = DieselCsvTable.parse(text, DieselCsvTable.delimiter(text))
        assertEquals(listOf("Date", "Location", "Amount"), rows[0])
        assertEquals("Total Energies, Dallas", rows[1][1])
        assertEquals("Say \"Hi\"", rows[2][1])
    }

    @Test
    fun parse_usesSemicolonWhenHeaderHasNoComma() {
        val text = "Date;Location;Gallons;Amount\n2026-08-18;Pilot;10;40.00\n"
        assertEquals(';', DieselCsvTable.delimiter(text))
        val result = DieselSpreadsheetParser.parse(text.toByteArray(), "fuel.csv")
        assertEquals(1, result.fills.size)
        assertEquals("Pilot", result.fills[0].location)
        assertEquals(10.0, result.fills[0].gallons!!, 0.01)
    }

    @Test
    fun parse_keepsNewlineInsideQuotesAsOneRow() {
        val text = "Date,Location,Amount\n2026-08-18,\"Pilot\nDallas\",40.00\n"
        val rows = DieselCsvTable.parse(text, ',')
        assertEquals(2, rows.size)
        assertEquals("Pilot\nDallas", rows[1][1])
    }
}
