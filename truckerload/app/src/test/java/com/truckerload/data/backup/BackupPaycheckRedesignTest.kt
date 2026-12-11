package com.truckerload.data.backup

import com.truckerload.data.local.toDomain
import com.truckerload.data.local.toEntity
import com.truckerload.domain.money.Money
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Paycheck backup names coordinated with iOS: company, notes, depositDate (ms), deductions (dollars),
 * miles, settlementDate (ms) and the top-level paycheckOffDutyWeeks ("yyyy-MM-dd").
 */
class BackupPaycheckRedesignTest {

    @Test
    fun roundTrip_keepsEveryPaycheckFieldAndOffDutyWeeks() {
        val paycheck = BackupTestFixtures.samplePaycheck().copy(
            company = "Acme Freight LLC",
            notes = "Fuel advance repaid",
            depositDate = 1_765_400_000_000L,
            deductions = Money.fromDollars(412.5),
            miles = 2_850.0,
            settlementDate = 1_765_368_000_000L,
        )
        val original = BackupTestFixtures.sampleBackup().copy(
            paychecks = listOf(paycheck),
            paycheckOffDutyWeeks = listOf("2026-11-22"),
        )
        val json = BackupDataCodec.toJson(original)
        assertTrue(json.contains("\"company\":\"Acme Freight LLC\""))
        assertTrue(json.contains("\"depositDate\":1765400000000"))
        assertTrue(json.contains("\"settlementDate\":1765368000000"))
        assertTrue(json.contains("\"miles\":2850.0"))
        assertTrue(json.contains("\"deductions\":412.50"))
        assertTrue(json.contains("\"paycheckOffDutyWeeks\":[\"2026-11-22\"]"))
        val restored = BackupDataCodec.decode(json)
        assertEquals(original.paychecks, restored.paychecks)
        assertEquals(listOf("2026-11-22"), restored.paycheckOffDutyWeeks)
    }

    @Test
    fun decode_crossPlatformSample_readsCentsNumbersAndObjects() {
        // netAmount is a plain cents integer, grossAmount is {"cents":N}; deductions is plain dollars (iOS).
        val json = """
            {
              "schemaVersion":2,"version":2,"exportedAt":1,"appVersion":"1",
              "loads":[],"diesel":[],
              "paychecks":[{
                "id":9,"weekNumber":49,"year":2026,"weekLabel":"Week 49",
                "weekStartDate":"2026-11-29","weekEndDate":"2026-12-05",
                "grossAmount":{"cents":350000},"netAmount":210000,
                "deductions":412.5,"miles":2850.5,
                "company":"Acme Freight LLC","notes":"n",
                "depositDate":1765400000000,"settlementDate":1765368000000,
                "rawExtractedText":"","addedAt":1765500000000
              }],
              "paycheckOffDutyWeeks":["2026-11-22","2026-11-15"]
            }
        """.trimIndent()
        val data = BackupDataCodec.decode(json)
        val p = data.paychecks.single()
        assertEquals(Money.fromCents(350_000), p.grossAmount)
        assertEquals(Money.fromCents(41_250), p.deductions)
        assertEquals(2_850.5, p.miles!!, 0.0)
        assertEquals("Acme Freight LLC", p.company)
        assertEquals(1_765_400_000_000L, p.payDateMillis)
        assertEquals(1_765_368_000_000L, p.settlementDate)
        assertEquals(1_765_500_000_000L, p.addedAt)
        assertEquals(listOf("2026-11-22", "2026-11-15"), data.paycheckOffDutyWeeks)
    }

    @Test
    fun deductions_centsObjectStillRead_andUnknownDepositDateOmitted() {
        val json = BackupDataCodec.toJson(
            BackupTestFixtures.sampleBackup().copy(
                paychecks = listOf(BackupTestFixtures.samplePaycheck().copy(depositDate = 0L, deductions = null)),
            ),
        )
        assertTrue(!json.contains("depositDate"))
        assertTrue(!json.contains("deductions"))
        val legacy = json.replace("\"netAmount\":", "\"deductions\":{\"cents\":1999},\"netAmount\":")
        assertEquals(Money.fromCents(1_999), BackupDataCodec.decode(legacy).paychecks.single().deductions)
    }

    @Test
    fun decode_oldBackupWithoutNewFields_fallsBackToAddedAt() {
        val json = """
            {
              "schemaVersion":2,"version":2,"exportedAt":1,"appVersion":"1",
              "loads":[],"diesel":[],
              "paychecks":[{
                "id":9,"weekNumber":49,"year":2026,"weekLabel":"Week 49",
                "weekStartDate":"2026-11-29","weekEndDate":"2026-12-05",
                "netAmount":210000,"rawExtractedText":"","addedAt":1765500000000
              }]
            }
        """.trimIndent()
        val data = BackupDataCodec.decode(json)
        val p = data.paychecks.single()
        assertNull(p.company)
        assertNull(p.deductions)
        assertNull(p.miles)
        assertNull(p.settlementDate)
        assertEquals(1_765_500_000_000L, p.payDateMillis)
        // Restored into Room, the pay date is its own column from now on.
        assertEquals(1_765_500_000_000L, p.toEntity().depositDate)
        assertNull(data.paycheckOffDutyWeeks)
    }

    @Test
    fun mapper_keepsDepositDateApartFromAddedAt() {
        val p = BackupTestFixtures.samplePaycheck().copy(depositDate = 1_000L, addedAt = 9_000L)
        val back = p.toEntity().toDomain()
        assertEquals(1_000L, back.depositDate)
        assertEquals(9_000L, back.addedAt)
        assertEquals(1_000L, back.payDateMillis)
    }
}
