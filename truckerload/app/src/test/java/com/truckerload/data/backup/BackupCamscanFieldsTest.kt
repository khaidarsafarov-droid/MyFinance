package com.truckerload.data.backup

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** Camera/Scan fields in the backup JSON (same keys on iOS): diesel receipt and printed values, load pickup, scan links. */
class BackupCamscanFieldsTest {

    @Test
    fun oldBackupWithoutCamscanFields_readsNulls() {
        val json = BackupDataCodec.toJson(BackupTestFixtures.sampleBackup())
        val restored = BackupDataCodec.decode(json)
        val diesel = restored.diesel.first()
        assertNull(diesel.receiptFileName)
        assertNull(diesel.printedTotalCents)
        assertNull(diesel.printedPricePerGallonMills)
        val load = restored.loads.first()
        assertNull(load.pickupDate)
        assertNull(load.rateConFileName)
    }

    @Test
    fun roundTrip_keepsCamscanFields() {
        val base = BackupTestFixtures.sampleBackup()
        val original = base.copy(
            diesel = base.diesel.map {
                it.copy(receiptFileName = "r1.jpg", printedTotalCents = 43_802L, printedPricePerGallonMills = 3_899L)
            },
            loads = base.loads.map { it.copy(pickupDate = "2026-12-09", rateConFileName = "rc.pdf") },
            scans = listOf(
                BackupScan(id = "s1", fileName = "a.pdf", category = "DIESEL", linkedEntityType = "diesel", linkedEntityId = "7"),
            ),
        )
        val json = BackupDataCodec.toJson(original)
        val restored = BackupDataCodec.decode(json)
        val diesel = restored.diesel.first()
        assertEquals("r1.jpg", diesel.receiptFileName)
        assertEquals(43_802L, diesel.printedTotalCents)
        assertEquals(3_899L, diesel.printedPricePerGallonMills)
        val load = restored.loads.first()
        assertEquals("2026-12-09", load.pickupDate)
        assertEquals("rc.pdf", load.rateConFileName)
        val entity = restored.scans!!.first().toEntity()
        assertEquals("diesel", entity.linkedEntityType)
        assertEquals("7", entity.linkedEntityId)
    }

    @Test
    fun oldScanJsonWithoutLinks_hasNullLinks() {
        val entity = BackupScan(id = "s1", fileName = "a.pdf").toEntity()
        assertNull(entity.linkedEntityType)
        assertNull(entity.linkedEntityId)
    }
}
