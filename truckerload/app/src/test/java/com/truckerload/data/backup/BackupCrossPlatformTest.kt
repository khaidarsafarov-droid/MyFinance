package com.truckerload.data.backup

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * `backup_cross_platform_v1.json` is shared byte-for-byte with iOS `BackupCrossPlatformTests`. Both phones must
 * read the same Camera/Scan fields from it and keep them on a round trip.
 */
class BackupCrossPlatformTest {

    private fun fixture(): BackupData {
        val stream = requireNotNull(javaClass.classLoader?.getResourceAsStream("backup_cross_platform_v1.json")) {
            "backup_cross_platform_v1.json missing from test resources"
        }
        return BackupDataCodec.decode(stream.bufferedReader().use { it.readText() })
    }

    @Test
    fun readsCamscanFields() {
        val backup = fixture()
        val load = backup.loads.single()
        assertEquals("2026-07-20", load.pickupDate)
        assertEquals("scan_20260720_081500_a1b2c3.pdf", load.rateConFileName)
        val fill = backup.diesel.single()
        assertEquals("rcpt_20260721_143000_d4e5f6.jpg", fill.receiptFileName)
        assertEquals(54_025L, fill.printedTotalCents)
        assertEquals(4_502L, fill.printedPricePerGallonMills)
        val expense = backup.miscExpenses!!.single()
        assertEquals("rcpt_20260721_160000_0a0b0c.jpg", expense.receiptFileName)
        assertEquals("L-ROUNDTRIP", expense.loadId)
    }

    @Test
    fun readsScansWithLinks() {
        val scans = fixture().scans!!
        assertEquals(4, scans.size)
        assertEquals("L-ROUNDTRIP", scans[0].loadId)
        assertEquals("LOAD", scans[0].category)
        assertEquals(2, scans[0].pageCount)
        assertEquals("load", scans[0].linkedEntityType)
        assertEquals("expense", scans[1].linkedEntityType)
        assertEquals("5", scans[1].linkedEntityId)
        assertEquals("maintenance", scans[2].linkedEntityType)
        assertEquals("1721653200000", scans[2].linkedEntityId)
        assertNull(scans[3].linkedEntityType)
        assertNull(scans[3].linkedEntityId)
        assertNull(scans[3].loadId)
    }

    @Test
    fun roundTripKeepsEverything() {
        val backup = fixture()
        val again = BackupDataCodec.decode(BackupDataCodec.toJson(backup))
        assertEquals(backup.scans, again.scans)
        assertEquals(backup.loads, again.loads)
        assertEquals(backup.diesel, again.diesel)
        assertEquals(backup.miscExpenses, again.miscExpenses)
    }
}
