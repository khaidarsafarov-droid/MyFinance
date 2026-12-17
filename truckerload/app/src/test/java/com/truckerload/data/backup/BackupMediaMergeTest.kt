package com.truckerload.data.backup

import com.truckerload.data.local.entities.PhotoEntity
import com.truckerload.data.local.entities.ScanEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Test

class BackupMediaMergeTest {

    private val photo = PhotoEntity(
        id = "p1",
        fileName = "a.jpg",
        filePath = "/local/a.jpg",
        latitude = 1.0,
        longitude = 2.0,
        city = "Garner",
        state = "NC",
        zipCode = "27529",
        timestamp = 10L,
    )
    private val scan = ScanEntity(
        id = "s1",
        fileName = "s.pdf",
        filePath = "/local/s.pdf",
        timestamp = 10L,
        fileSizeBytes = 5L,
        pageCount = 1,
    )

    @Test
    fun photo_restoresDocTagAndClearedLoadLink() {
        val backup = BackupPhoto.from(photo).copy(loadId = "L1", docTag = "BOL")
        val merged = BackupMediaMerge.photo(photo, backup, setOf("L1"), repairPath = false)
        assertEquals("L1", merged.loadId)
        assertEquals("BOL", merged.docTag)
        assertEquals("/local/a.jpg", merged.filePath)
    }

    @Test
    fun photo_keepsLocalValuesAndSkipsLoadsNotRestored() {
        val local = photo.copy(loadId = "L-local", docTag = "RECEIPT")
        val backup = BackupPhoto.from(photo).copy(loadId = "L1", docTag = "BOL")
        assertSame(local, BackupMediaMerge.photo(local, backup, setOf("L1"), repairPath = false))
        val unlinked = BackupMediaMerge.photo(photo, backup.copy(docTag = null), setOf("other"), repairPath = false)
        assertEquals(null, unlinked.loadId)
        assertSame(photo, unlinked)
    }

    @Test
    fun photo_repairsDeadPath() {
        val backup = BackupPhoto.from(photo).copy(fileName = "b.jpg", filePath = "/restored/b.jpg")
        val merged = BackupMediaMerge.photo(photo, backup, emptySet(), repairPath = true)
        assertEquals("b.jpg", merged.fileName)
        assertEquals("/restored/b.jpg", merged.filePath)
    }

    @Test
    fun scan_restoresDocTagLoadAndEntityLink() {
        val backup = BackupScan.from(scan).copy(
            loadId = "L1",
            docTag = "RATE_CON",
            linkedEntityType = "PAYCHECK",
            linkedEntityId = "pc-1",
        )
        val merged = BackupMediaMerge.scan(scan, backup, setOf("L1"), repairPath = false)
        assertEquals("L1", merged.loadId)
        assertEquals("RATE_CON", merged.docTag)
        assertEquals("PAYCHECK", merged.linkedEntityType)
        assertEquals("pc-1", merged.linkedEntityId)
    }

    @Test
    fun scan_keepsLocalTagLinkAndLoad() {
        val local = scan.copy(loadId = "L-local", docTag = "LUMPER", linkedEntityType = "DIESEL", linkedEntityId = "d1")
        val backup = BackupScan.from(scan).copy(
            loadId = "L1",
            docTag = "BOL",
            linkedEntityType = "PAYCHECK",
            linkedEntityId = "pc-1",
        )
        assertSame(local, BackupMediaMerge.scan(local, backup, setOf("L1"), repairPath = false))
    }
}
