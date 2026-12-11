package com.truckerload.domain.ingest

import com.google.gson.GsonBuilder
import com.google.gson.JsonParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Runs every case of the shared `service_vectors.json` (byte-identical to the iOS copy) through
 * [ServiceReceiptEngine]. A field the vector leaves out must stay empty.
 */
class ServiceVectorsTest {
    @Test
    fun everyServiceVectorReadsTheSameAsIos() {
        val stream = requireNotNull(javaClass.classLoader?.getResourceAsStream("service_vectors.json"))
        val doc = stream.reader(Charsets.UTF_8).use { JsonParser.parseReader(it).asJsonObject }
        val vectors = doc.getAsJsonArray("vectors").map { it.asJsonObject }
        assertTrue(vectors.size >= 15)
        val actual = sortedMapOf<String, Map<String, String>>()
        val failures = mutableListOf<String>()
        for (vector in vectors) {
            val id = vector.get("id").asString
            val kind = ServiceKind.valueOf(vector.get("kind").asString.uppercase())
            val reading = ServiceReceiptEngine.read(vector.get("text").asString, kind)
            val expect = vector.getAsJsonObject("expect").entrySet().associate { it.key to it.value.asString }
            actual[id] = reading.fields.toSortedMap()
            if (reading.fields != expect) failures += "$id: expected $expect, got ${reading.fields}"
        }
        System.getenv("SERVICE_VECTORS_DUMP")?.let { path ->
            File(path).writeText(GsonBuilder().setPrettyPrinting().create().toJson(actual))
        }
        assertEquals(failures.joinToString("\n"), 0, failures.size)
    }
}
