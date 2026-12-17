package com.truckerload.data.backup

import com.google.gson.JsonNull
import com.google.gson.JsonParser
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * Load has no no-arg constructor, so Gson skips Kotlin defaults (debug and R8 release alike).
 * Older or iOS files without these keys must still decode to "" instead of a hidden null.
 */
class BackupLoadDefaultsDecodeTest {

    @Test
    fun missingOrNullLoadStringsDecodeToEmpty() {
        val root = JsonParser.parseString(BackupDataCodec.toJson(BackupTestFixtures.sampleBackup())).asJsonObject
        val load = root.getAsJsonArray("loads")[0].asJsonObject
        load.remove("route")
        load.remove("firstPuCityState")
        load.add("lastDelCityState", JsonNull.INSTANCE)

        val decoded = BackupDataCodec.decode(root.toString()).loads.first()

        assertEquals("", decoded.route)
        assertEquals("", decoded.firstPuCityState)
        assertEquals("", decoded.lastDelCityState)
    }
}
