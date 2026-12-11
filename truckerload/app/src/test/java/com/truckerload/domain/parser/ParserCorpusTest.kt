@file:Suppress("ktlint")

package com.truckerload.domain.parser

import com.google.gson.JsonObject
import com.google.gson.JsonParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

/**
 * Runs the shared golden corpus (`parser-corpus/core.json`).
 * Each case is `input` → `expected` fields. Later parser groups add their own files
 * beside this one and a `@Test` that calls [load] with that file name.
 */
class ParserCorpusTest {

    @Test
    fun coreCorpus() {
        val cases = load("parser-corpus/core.json")
        assertTrue(cases.size >= 30)
        cases.forEach { case ->
            val id = case.get("id").asString
            val kind = case.get("kind").asString
            val input = case.get("input").asString
            val expected = case.getAsJsonObject("expected")
            when (kind) {
                "money" -> assertMoney(id, input, NumberKind.MONEY, expected)
                "unit_price" -> assertMoney(id, input, NumberKind.UNIT_PRICE, expected)
                "gallons" -> assertMoney(id, input, NumberKind.GALLONS, expected)
                "scan" -> assertScan(id, input, expected)
                "date" -> assertEquals(id, expected.get("iso").asString, ParseUtils.normalizeDate(input, 2026))
                "text_date" -> assertEquals(id, expected.get("iso").asString, ParseUtils.normalizeTextMonthDate(input, 2026))
                "text_date_blank" -> assertEquals(id, "", ParseUtils.normalizeTextMonthDate(input, 2026))
                "product" -> assertProduct(id, expected)
                "net" -> {
                    val confidence = AmountCrossCheck.netConfidence(3400.0, 649.75, 2750.25)
                    val decision = ParseConfidence.decide(confidence, hasParsedValue = true)
                    assertEquals(id, expected.get("decision").asString, decision.name)
                }
                "decision" -> {
                    val confidence = input.toDouble()
                    val decision = ParseConfidence.decide(confidence, hasParsedValue = true)
                    assertEquals(id, expected.get("decision").asString, decision.name)
                }
                "decision_empty" -> {
                    val decision = ParseConfidence.decide(0.0, hasParsedValue = false)
                    assertEquals(id, ReviewDecision.REJECT.name, decision.name)
                }
                else -> error("Unknown corpus kind $kind in $id")
            }
        }
    }

    @Test
    fun yearlessJanuaryAfterDecemberMovesForward() {
        val anchor = LocalDate.of(2026, 12, 30)
        val resolved = CalendarDates.resolveStopSequence(
            listOf(
                StopDateParts(null, 12, 31),
                StopDateParts(null, 1, 2),
            ),
            anchor,
        )
        assertEquals(LocalDate.of(2026, 12, 31), resolved[0])
        assertEquals(LocalDate.of(2027, 1, 2), resolved[1])
    }

    @Test
    fun explicitMonthYearIsKept() {
        val today = LocalDate.of(2026, 12, 10)
        assertEquals(LocalDate.of(2025, 12, 23), MultilingualDate.extract("Dec 23, 2025", today))
    }

    @Test
    fun february29RollsToTheNextLeapYear() {
        val today = LocalDate.of(2027, 12, 20)
        assertEquals(LocalDate.of(2028, 2, 29), MultilingualDate.extract("02/29", today))
    }

    @Test
    fun monthPrefixWordsAreNotDates() {
        val today = LocalDate.of(2026, 11, 18)
        assertNull(MultilingualDate.extract("Maybe 2 pallets", today))
        assertNull(MultilingualDate.extract("Mark 5", today))
        assertNull(MultilingualDate.extract("12 decks", today))
    }

    @Test
    fun sanitizerDropsInvisibleCharactersAndIsIdempotent() {
        val raw = "Total \$2,\u200B400"
        val once = ParseInputSanitizer.sanitize(raw) as ParseInputSanitizer.SanitizeResult.Clean
        val twice = ParseInputSanitizer.sanitize(once.text) as ParseInputSanitizer.SanitizeResult.Clean
        assertEquals(once.text, twice.text)
        assertTrue(once.text.contains("2,400"))
        assertTrue(!once.text.contains("\u200B"))
    }

    private fun assertMoney(id: String, input: String, kind: NumberKind, expected: JsonObject) {
        val value = DecimalInput.parse(input, kind)
        if (expected.get("value").isJsonNull) {
            assertNull(id, value)
        } else {
            assertEquals(id, expected.get("value").asDouble, value!!, 1e-9)
        }
    }

    private fun assertScan(id: String, input: String, expected: JsonObject) {
        val found = MoneyScan.amounts(input)
        assertEquals(id, expected.get("count").asInt, found.size)
        assertEquals(id, expected.get("value").asDouble, found.single().value, 1e-9)
    }

    private fun assertProduct(id: String, expected: JsonObject) {
        val confidence = AmountCrossCheck.productConfidence(
            expected.get("gallons").asDouble,
            expected.get("price").asDouble,
            expected.get("total").asDouble,
        )
        val decision = ParseConfidence.decide(confidence, hasParsedValue = true)
        assertEquals(id, expected.get("decision").asString, decision.name)
    }

    companion object {
        fun load(resource: String): List<JsonObject> {
            val text = ParserCorpusTest::class.java.classLoader.getResourceAsStream(resource)?.bufferedReader()?.readText()
                ?: error("Missing corpus resource $resource")
            val root = JsonParser.parseString(text).asJsonObject
            return root.getAsJsonArray("cases").map { it.asJsonObject }
        }
    }
}
