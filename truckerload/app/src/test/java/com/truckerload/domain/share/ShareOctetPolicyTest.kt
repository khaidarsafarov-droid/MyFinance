package com.truckerload.domain.share

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.charset.Charset

class ShareOctetPolicyTest {

    @Test
    fun octetStreamAcceptsSpreadsheetCsvAndPdfExtensionsOnly() {
        listOf("fuel.xlsx", "fuel.xls", "fuel.csv", "rate.pdf").forEach { name ->
            assertTrue(name, ShareOctetNames.allows(name, null))
        }
        assertTrue(ShareOctetNames.allows(null, "content://telegram/cache/Fuel.XLSX"))
        assertTrue(ShareOctetNames.allows("download", "content://telegram/cache/week.csv?token=1"))
        assertFalse(ShareOctetNames.allows("archive.zip", "content://files/archive.zip"))
        assertFalse(ShareOctetNames.allows("setup.exe", "content://files/setup.exe"))
        assertFalse(ShareOctetNames.allows("photo.jpg", null))
        assertFalse(ShareOctetNames.allows(null, null))
    }

    @Test
    fun octetStreamMapsToAConcreteMimeOrAPoliteReject() {
        assertEquals(
            ShareOctetNames.MIME_XLSX,
            used("application/octet-stream", "week.xlsx", "content://a/week.xlsx"),
        )
        assertEquals(
            ShareOctetNames.MIME_XLS,
            used("application/octet-stream", "week.xls", "content://a/week.xls"),
        )
        assertEquals(
            ShareOctetNames.MIME_CSV,
            used("application/octet-stream", null, "content://a/week.csv"),
        )
        assertEquals(
            ShareOctetNames.MIME_PDF,
            used("application/octet-stream", "rate.pdf", null),
        )
        assertTrue(
            SharePayloadPolicy.chooseDeclaredMime(
                "application/octet-stream",
                "application/octet-stream",
                "archive.zip",
                "content://a/archive.zip",
            ) is DeclaredMime.OctetRejected,
        )
        assertTrue(
            SharePayloadPolicy.chooseDeclaredMime(
                "application/octet-stream",
                null,
                "setup.exe",
                "content://a/setup.exe",
            ) is DeclaredMime.OctetRejected,
        )
    }

    @Test
    fun spreadsheetAndCsvMagicBytesMustAgree() {
        val zip = byteArrayOf(0x50, 0x4B, 0x03, 0x04, 0, 0)
        val ole = byteArrayOf(0xD0.toByte(), 0xCF.toByte(), 0x11, 0xE0.toByte(), 0, 0)
        assertEquals(SharePayloadPolicy.Sniffed.ZIP, SharePayloadPolicy.sniff(zip))
        assertEquals(SharePayloadPolicy.Sniffed.OLE, SharePayloadPolicy.sniff(ole))
        assertTrue(SharePayloadPolicy.mimeAgrees(ShareOctetNames.MIME_XLSX, SharePayloadPolicy.Sniffed.ZIP))
        assertTrue(SharePayloadPolicy.mimeAgrees(ShareOctetNames.MIME_XLS, SharePayloadPolicy.Sniffed.ZIP))
        assertTrue(SharePayloadPolicy.mimeAgrees(ShareOctetNames.MIME_XLS, SharePayloadPolicy.Sniffed.OLE))
        assertTrue(SharePayloadPolicy.mimeAgrees("text/csv", SharePayloadPolicy.Sniffed.TEXT))
        assertTrue(
            SharePayloadPolicy.mimeAgrees("text/comma-separated-values", SharePayloadPolicy.sniff("a,b\n".toByteArray())),
        )
        assertFalse(SharePayloadPolicy.mimeAgrees(ShareOctetNames.MIME_XLSX, SharePayloadPolicy.Sniffed.OLE))
        assertFalse(SharePayloadPolicy.isAllowedMime("application/octet-stream"))
        assertEquals(SharedFileFormat.XLSX, ShareFileFormats.detect(ShareOctetNames.MIME_XLS, "fuel.xlsx", null, zip))
        assertEquals(SharedFileFormat.XLS, ShareFileFormats.detect(ShareOctetNames.MIME_XLS, "fuel.xls", null, ole))
        assertEquals(SharedFileFormat.CSV, ShareFileFormats.detect("text/csv", "fuel.csv", null, "a,b".toByteArray()))
        assertEquals(SharedFileFormat.PDF, ShareFileFormats.detect("application/pdf", "rate.pdf", null, "%PDF-1".toByteArray()))
        val exe = "MZ".toByteArray(Charset.forName("US-ASCII"))
        assertEquals(SharedFileFormat.OTHER, ShareFileFormats.detect("application/zip", "archive.zip", null, zip))
        assertEquals(SharedFileFormat.OTHER, ShareFileFormats.detect("application/octet-stream", "setup.exe", null, exe))
        assertEquals(SharedFileFormat.XLSX, ShareFileFormats.detect("application/zip", "fuel.xlsx", null, zip))
    }

    @Test
    fun imageStarStillPassesThrough() {
        val chosen = SharePayloadPolicy.chooseDeclaredMime("image/*", null, "photo.jpg", null)
        assertEquals("image/*", (chosen as DeclaredMime.Use).mime)
    }

    private fun used(intent: String, name: String?, uri: String?): String {
        val chosen = SharePayloadPolicy.chooseDeclaredMime(intent, intent, name, uri)
        return (chosen as DeclaredMime.Use).mime
    }
}
