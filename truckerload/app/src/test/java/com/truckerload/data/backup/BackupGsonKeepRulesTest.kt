package com.truckerload.data.backup

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** Gson backup names these value-class fields. R8 must not rename them. */
class BackupGsonKeepRulesTest {

    @Test
    fun proguardKeepsMoneyAndUnitPriceFields() {
        val rules = readProguard()
        assertTrue(rules.contains("-keep class com.truckerload.domain.money.Money { <fields>; }"))
        assertTrue(rules.contains("-keep class com.truckerload.domain.money.UnitPrice { <fields>; }"))
    }

    @Test
    fun backupJsonNamesCentsAndThousandthsWithoutReflection() {
        val backup = BackupTestFixtures.sampleBackup()
        val json = BackupDataCodec.toJson(backup)
        assertTrue(json.contains("\"cents\""))
        assertTrue(json.contains("\"thousandths\""))
        assertEquals(backup.loads, BackupDataCodec.decode(json).loads)
        assertEquals(backup.diesel, BackupDataCodec.decode(json).diesel)
    }

    private fun readProguard(): String {
        val candidates = listOf(
            File("proguard-rules.pro"),
            File("app/proguard-rules.pro"),
        )
        return candidates.firstOrNull(File::isFile)?.readText()
            ?: error("missing proguard-rules.pro")
    }
}
