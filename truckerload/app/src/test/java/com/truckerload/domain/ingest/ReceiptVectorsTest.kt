package com.truckerload.domain.ingest

import com.google.gson.GsonBuilder
import com.google.gson.JsonParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.time.LocalDate
import java.time.ZoneId

/**
 * Runs every case of the shared `receipt_vectors.json` (byte-identical to the iOS copy) through
 * [ReceiptParsingEngine]. A field the vector leaves out must stay empty.
 */
class ReceiptVectorsTest {
    @Test
    fun everyVectorReadsTheSameAsIos() {
        val stream = requireNotNull(javaClass.classLoader?.getResourceAsStream("receipt_vectors.json"))
        val doc = stream.reader(Charsets.UTF_8).use { JsonParser.parseReader(it).asJsonObject }
        val zone = ZoneId.of(doc.get("timeZone").asString)
        val reference = LocalDate.parse(doc.get("reference").asString)
            .atTime(12, 0).atZone(zone).toInstant().toEpochMilli()
        val vectors = doc.getAsJsonArray("vectors").map { it.asJsonObject }
        assertTrue(vectors.size >= 60)
        val actual = sortedMapOf<String, Map<String, String>>()
        val failures = mutableListOf<String>()
        for (vector in vectors) {
            val id = vector.get("id").asString
            val kind = ReceiptKind.valueOf(vector.get("kind").asString.uppercase())
            val reading = ReceiptParsingEngine.read(vector.get("text").asString, kind, reference, zone)
            val expect = vector.getAsJsonObject("expect").entrySet().associate { it.key to it.value.asString }
            actual[id] = reading.fields.toSortedMap()
            if (reading.fields != expect) failures += "$id: expected $expect, got ${reading.fields}"
        }
        System.getenv("RECEIPT_VECTORS_DUMP")?.let { path ->
            File(path).writeText(GsonBuilder().setPrettyPrinting().create().toJson(actual))
        }
        assertEquals(failures.joinToString("\n"), 0, failures.size)
    }
}
