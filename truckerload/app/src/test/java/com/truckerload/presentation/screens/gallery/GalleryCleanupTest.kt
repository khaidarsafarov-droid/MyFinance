package com.truckerload.presentation.screens.gallery

import com.truckerload.utils.LastBackup
import java.util.Calendar
import java.util.TimeZone
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class GalleryCleanupTest {
    private val utc = TimeZone.getTimeZone("UTC")

    private fun millis(year: Int, month: Int, day: Int): Long =
        Calendar.getInstance(utc).apply {
            clear()
            set(year, month, day, 12, 0, 0)
        }.timeInMillis

    private fun media(id: String, timestamp: Long) =
        GalleryMediaRef(id = id, loadId = null, timestamp = timestamp, filePath = "/x/$id", fileName = id)

    @Test
    fun cutoff_isTwelveCalendarMonthsBack() {
        val now = millis(2026, Calendar.DECEMBER, 13)
        assertEquals(millis(2025, Calendar.DECEMBER, 13), GalleryCleanup.cutoffMillis(now, zone = utc))
    }

    @Test
    fun cutoff_clampsEndOfMonth() {
        val now = millis(2024, Calendar.FEBRUARY, 29)
        assertEquals(millis(2023, Calendar.FEBRUARY, 28), GalleryCleanup.cutoffMillis(now, zone = utc))
    }

    @Test
    fun olderThan_keepsOnlyFilesBeforeCutoff() {
        val cutoff = millis(2025, Calendar.DECEMBER, 13)
        val items = listOf(
            media("old", cutoff - 1),
            media("same", cutoff),
            media("new", cutoff + 1),
        )
        assertEquals(listOf("old"), GalleryCleanup.olderThan(items, cutoff).map { it.id })
    }

    @Test
    fun needsBackup_whenNoneOrOlderThanSevenDays() {
        val now = millis(2026, Calendar.DECEMBER, 13)
        val day = 86_400_000L
        assertTrue(GalleryCleanup.needsBackup(null, now))
        assertTrue(GalleryCleanup.needsBackup(now - 7 * day - 1, now))
        assertFalse(GalleryCleanup.needsBackup(now - 7 * day, now))
        assertFalse(GalleryCleanup.needsBackup(now - day, now))
    }

    @Test
    fun usage_splitsPhotosAndScans() {
        val photos = listOf(media("p1", 1), media("p2", 2))
        val scans = listOf(media("s1", 3))
        val usage = GalleryCleanup.usage(photos, scans) { if (it.id.startsWith("p")) 100L else 40L }
        assertEquals(200L, usage.photoBytes)
        assertEquals(2, usage.photoCount)
        assertEquals(40L, usage.scanBytes)
        assertEquals(1, usage.scanCount)
        assertEquals(240L, usage.totalBytes)
        assertEquals(3, usage.totalCount)
    }

    @Test
    fun lastBackup_prefersTheNewerCopyAndIgnoresNone() {
        assertNull(LastBackup.newest(0L, 0L))
        assertEquals(500L, LastBackup.newest(500L, 0L))
        assertEquals(900L, LastBackup.newest(500L, 900L))
    }

    @Test
    fun importName_keepsExtensionAndStaysUnique() {
        assertEquals(
            "import_10_0_BOL_scan_1.pdf",
            galleryImportName("BOL scan (1).pdf", "application/pdf", 10L, 0, GalleryKind.SCANS),
        )
        assertEquals("import_10_2_file.jpg", galleryImportName(null, "image/jpeg", 10L, 2, GalleryKind.PHOTOS))
        assertEquals("import_10_1_file.png", galleryImportName("", "image/png", 10L, 1, GalleryKind.PHOTOS))
        assertEquals("import_10_0_file.pdf", galleryImportName(null, "application/pdf", 10L, 0, GalleryKind.SCANS))
    }
}
