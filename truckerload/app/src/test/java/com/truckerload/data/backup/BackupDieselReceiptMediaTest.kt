package com.truckerload.data.backup

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.zip.ZipInputStream

/** Diesel receipt photos travel in the media zip (`media/receipts/d<id>`) and land back on the fill. */
class BackupDieselReceiptMediaTest {

    @get:Rule
    val tmp = TemporaryFolder()

    private fun backupWith(receipt: String?) = BackupTestFixtures.sampleBackup().let { base ->
        base.copy(diesel = base.diesel.map { it.copy(receiptFileName = receipt, sourceFileName = receipt) })
    }

    @Test
    fun receiptIsPackedAndRestoredOntoTheFill() {
        val bytes = byteArrayOf(0xFF.toByte(), 0xD8.toByte()) + "pilot receipt".toByteArray()
        val receipts = tmp.newFolder("receipts")
        File(receipts, "rcpt_20260721_143000_d4e5f6.jpg").writeBytes(bytes)
        val backup = backupWith("rcpt_20260721_143000_d4e5f6.jpg")

        val media = BackupArchive.mediaEntries(backup) { File(receipts, it) }
        assertEquals(listOf("media/receipts/d41"), media.map { it.name })
        val out = ByteArrayOutputStream()
        BackupArchive.write(out, BackupDataCodec.toUtf8Bytes(backup), media)

        val contents = BackupArchive.read(ByteArrayInputStream(out.toByteArray()), tmp.newFolder("staging"), 1 shl 20)
        val decoded = BackupDataCodec.decode(contents.json)
        val photos = tmp.newFolder("photos")
        val placement = BackupMediaPlacer.place(
            contents,
            decoded,
            BackupMediaPlacer.Targets(photos, tmp.newFolder("scans")),
        )

        val fill = placement.backup.diesel.single()
        assertEquals("rcpt_20260721_143000_d4e5f6.jpg", fill.receiptFileName)
        assertEquals(fill.receiptFileName, fill.sourceFileName)
        assertArrayEquals(bytes, File(photos, fill.receiptFileName!!).readBytes())
        assertEquals(1, placement.created.size)
    }

    @Test
    fun fillWithoutReceiptOrFileAddsNoEntry() {
        val receipts = tmp.newFolder("receipts")
        assertTrue(BackupArchive.mediaEntries(backupWith(null)) { File(receipts, it) }.isEmpty())
        assertTrue(BackupArchive.mediaEntries(backupWith("gone.jpg")) { File(receipts, it) }.isEmpty())
    }

    @Test
    fun archiveWithoutReceiptsStillRestoresTheRowAsIs() {
        val backup = backupWith("rcpt_old.jpg")
        val out = ByteArrayOutputStream()
        BackupArchive.write(out, BackupDataCodec.toUtf8Bytes(backup), emptyList())
        val contents = BackupArchive.read(ByteArrayInputStream(out.toByteArray()), tmp.newFolder("staging"), 1 shl 20)
        val placement = BackupMediaPlacer.place(
            contents,
            BackupDataCodec.decode(contents.json),
            BackupMediaPlacer.Targets(tmp.newFolder("photos"), tmp.newFolder("scans")),
        )
        assertEquals("rcpt_old.jpg", placement.backup.diesel.single().receiptFileName)
        assertTrue(placement.created.isEmpty())
        ZipInputStream(ByteArrayInputStream(out.toByteArray())).use { assertEquals("backup.json", it.nextEntry?.name) }
    }
}
