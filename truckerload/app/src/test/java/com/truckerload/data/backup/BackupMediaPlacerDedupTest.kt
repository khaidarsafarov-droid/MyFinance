package com.truckerload.data.backup

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

/** One visit photo listed on two maintenance rows and a visit row comes back as one file (GB-137 area 5 #6). */
class BackupMediaPlacerDedupTest {

    @get:Rule
    val tmp = TemporaryFolder()

    @Test
    fun sharedVisitPhotoIsRestoredOnceAndLinkedFromTheVisitRow() {
        val oldPath = "/old-phone/photos/visit.jpg"
        val staged = tmp.newFile("staged-m1").apply { writeBytes(byteArrayOf(1, 2, 3)) }
        val backup = BackupData(
            maintenanceArchive = listOf(
                BackupMaintenanceArchive(id = 1, photoPath = oldPath, createdAt = 10),
                BackupMaintenanceArchive(id = 2, photoPath = oldPath, createdAt = 10),
            ),
            maintenancePhotos = listOf(BackupMaintenancePhoto(id = 7, visitCreatedAt = 10, path = oldPath)),
        )
        // The archive packs the shared photo once, under the first row's entry.
        val contents = BackupArchive.Contents(
            json = "",
            photos = emptyMap(),
            scans = emptyMap(),
            maintenancePhotos = mapOf(BackupArchive.maintenanceEntryId(1, 0) to staged),
        )
        val photosDir = tmp.newFolder("photos")
        val scansDir = tmp.newFolder("scans")

        val placement = BackupMediaPlacer.place(contents, backup, BackupMediaPlacer.Targets(photosDir, scansDir))

        val files = photosDir.listFiles().orEmpty()
        assertEquals(1, files.size)
        val restored = placement.backup
        assertEquals(files.single().absolutePath, restored.maintenancePhotos.orEmpty().single().path)
        // The visit row owns the photo, so neither maintenance row lists it a second time.
        assertTrue(restored.maintenanceArchive.all { it.photoPath.isNullOrBlank() })
        assertEquals(listOf(files.single()), placement.created)
    }
}
