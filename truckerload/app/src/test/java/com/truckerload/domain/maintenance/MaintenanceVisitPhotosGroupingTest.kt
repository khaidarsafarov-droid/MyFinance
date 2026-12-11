package com.truckerload.domain.maintenance

import com.truckerload.domain.model.MaintenanceArchiveEntry
import com.truckerload.domain.model.MaintenanceVisitPhoto
import com.truckerload.domain.money.Money
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MaintenanceVisitPhotosGroupingTest {

    @Test
    fun attachedPhotosFollowTheirVisitAndKeepOrder() {
        val entries = listOf(
            row(1, "Oil", 80.0, createdAt = 10L),
            row(2, "Tires", 400.0, createdAt = 20L, date = "2026-08-24"),
        )
        val photos = listOf(
            MaintenanceVisitPhoto(id = 1, visitCreatedAt = 10L, path = "/a.jpg"),
            MaintenanceVisitPhoto(id = 2, visitCreatedAt = 10L, path = "/b.jpg"),
            MaintenanceVisitPhoto(id = 3, visitCreatedAt = 99L, path = "/orphan.jpg"),
        )
        val visits = MaintenanceVisits.group(entries, photos)
        val oil = visits.first { it.createdAt == 10L }
        val tires = visits.first { it.createdAt == 20L }
        assertEquals(listOf("/a.jpg", "/b.jpg"), oil.photos.map { it.path })
        assertEquals("/a.jpg", oil.photoPath)
        assertTrue(tires.photos.isEmpty())
        assertNull(tires.photoPath)
    }

    @Test
    fun legacySinglePhotoShowsFirstAndIsNotDuplicated() {
        val rows = listOf(
            row(1, "Oil", 80.0, 5L).copy(photoPath = "/old.jpg"),
            row(2, "Filter", 20.0, 5L).copy(photoPath = "/old.jpg"),
        )
        val extra = MaintenanceVisitPhoto(id = 7, visitCreatedAt = 5L, path = "/new.jpg")
        val dup = MaintenanceVisitPhoto(id = 8, visitCreatedAt = 5L, path = "/old.jpg")
        val visit = MaintenanceVisits.group(rows, listOf(extra, dup)).single()
        assertEquals(listOf("/old.jpg", "/new.jpg"), visit.photos.map { it.path })
        assertNull(visit.photos.first().id)
        assertEquals(100.0, visit.total, 0.0)
    }

    @Test
    fun totalStaysExactAcrossManyItems() {
        val rows = (1..30).map { row(it.toLong(), "Item $it", 0.1, createdAt = 1L) }
        assertEquals(3.0, MaintenanceVisits.group(rows).single().total, 0.0)
    }

    private fun row(id: Long, desc: String, amount: Double, createdAt: Long, date: String = "2026-08-25") = MaintenanceArchiveEntry(
        id = id,
        serviceName = "Shop",
        serviceDate = date,
        description = desc,
        amount = Money.fromDollars(amount),
        createdAt = createdAt,
    )
}
