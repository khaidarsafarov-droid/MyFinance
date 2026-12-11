package com.truckerload.domain.maintenance

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class MaintenancePhotoPathsTest {

    @Test
    fun singleOldPathIsOnePhoto() {
        assertEquals(listOf("/files/receipts/r1.jpg"), MaintenancePhotoPaths.split("/files/receipts/r1.jpg"))
    }

    @Test
    fun newlineListKeepsOrderAndDropsBlanksAndRepeats() {
        assertEquals(
            listOf("receipts/a.jpg", "receipts/b.jpg"),
            MaintenancePhotoPaths.split("receipts/a.jpg\n\n receipts/b.jpg \r\nreceipts/a.jpg"),
        )
    }

    @Test
    fun emptyOrNullGivesNoPhotos() {
        assertEquals(emptyList<String>(), MaintenancePhotoPaths.split(null))
        assertEquals(emptyList<String>(), MaintenancePhotoPaths.split("  "))
        assertNull(MaintenancePhotoPaths.join(emptyList()))
    }

    @Test
    fun joinRoundTrips() {
        val paths = listOf("receipts/a.jpg", "receipts/b.jpg", "receipts/c.jpg")
        assertEquals(paths, MaintenancePhotoPaths.split(MaintenancePhotoPaths.join(paths)))
        assertEquals("receipts/a.jpg", MaintenancePhotoPaths.join(listOf("receipts/a.jpg")))
    }
}
