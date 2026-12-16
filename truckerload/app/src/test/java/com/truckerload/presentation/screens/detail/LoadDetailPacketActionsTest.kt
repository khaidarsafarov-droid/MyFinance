package com.truckerload.presentation.screens.detail

import com.truckerload.data.local.entities.PhotoEntity
import com.truckerload.data.local.entities.ScanEntity
import org.junit.Assert.assertEquals
import org.junit.Test

class LoadDetailPacketActionsTest {
    private fun photo(path: String) = PhotoEntity(path, "p.jpg", path, 0.0, 0.0, "", "", "", 0L)
    private fun scan(path: String) = ScanEntity(path, "s.pdf", path, 0L, 1L, 1)

    @Test
    fun packetListsPhotosThenScansWithoutDuplicatesOrBlanks() {
        val paths = sharePacketPaths(listOf(photo("/a.jpg"), photo("")), listOf(scan("/b.pdf"), scan("/a.jpg")))
        assertEquals(listOf("/a.jpg", "/b.pdf"), paths)
    }

    @Test
    fun pickerOffersPdfAndImages() {
        assertEquals(listOf("application/pdf", "image/*"), LOAD_DOCUMENT_MIME_TYPES.toList())
    }
}
