package com.truckerload.domain.parser

import com.truckerload.domain.ingest.DocumentBytesDecoder
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.charset.Charset

/** iOS parity: `mi` only after a number on the same line (never an MI-59 highway), and whole-word Cyrillic for 1251. */
class MilesAndEncodingParityTest {

    @Test
    fun miOnTheNextLineIsMichiganNotMiles() {
        val text = "Suite 100\nMI 48126"
        assertNull(FlexibleLoadParser.firstMiles(text))
        assertNull(ChatLoadParser.findMiles(text))
        assertNull(LoadMessageParser.inlineMilesPattern.find(text))
    }

    @Test
    fun miHighwayAfterANumberIsNotMiles() {
        for (text in listOf("Exit 120 MI-59", "Exit 120 MI - 59", "Exit 120 MI\u201359")) {
            assertNull(text, FlexibleLoadParser.firstMiles(text))
            assertNull(text, ChatLoadParser.findMiles(text))
            assertNull(text, LoadMessageParser.inlineMilesPattern.find(text))
        }
    }

    @Test
    fun miOnTheSameLineIsStillMiles() {
        assertEquals(850.0, FlexibleLoadParser.firstMiles("Detroit to Chicago 850 mi")!!, 0.01)
        assertEquals(850.0, ChatLoadParser.findMiles("Detroit to Chicago 850 mi")!!, 0.01)
        assertEquals("850", LoadMessageParser.inlineMilesPattern.find("850mi")!!.groupValues[1])
        assertEquals(850.0, ChatLoadParser.findMiles("850 miles - 2 stops")!!, 0.01)
    }

    @Test
    fun russianWindows1251TextDecodesAsCyrillic() {
        val bytes = "Погрузка: Чикаго, ставка 2500".toByteArray(Charset.forName("windows-1251"))
        assertEquals("Погрузка: Чикаго, ставка 2500", DocumentBytesDecoder.decodeText(bytes))
    }

    @Test
    fun windows1252AccentsAndSymbolsAreNotReadAsCyrillic() {
        for (text in listOf("Montr\u00e9al, QC", "\u20ac100 fuel", "Pallet 48\u00d740", "\u00e9t\u00e9 load")) {
            val bytes = text.toByteArray(Charset.forName("windows-1252"))
            assertEquals(text, DocumentBytesDecoder.decodeText(bytes))
        }
    }

    @Test
    fun looksCyrillicNeedsWholeWords() {
        assertTrue(DocumentBytesDecoder.looksCyrillic("Погрузка Чикаго"))
        assertFalse(DocumentBytesDecoder.looksCyrillic("48Ч40"))
        assertFalse(DocumentBytesDecoder.looksCyrillic("Montrйal"))
        assertFalse(DocumentBytesDecoder.looksCyrillic("Ђ100"))
    }

    @Test
    fun validUtf8IsUnchanged() {
        val text = "Montr\u00e9al \u2192 Погрузка"
        assertEquals(text, DocumentBytesDecoder.decodeText(text.toByteArray(Charsets.UTF_8)))
    }
}
