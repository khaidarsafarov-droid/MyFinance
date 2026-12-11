package com.truckerload.domain.maintenance

import com.truckerload.domain.model.MaintenanceArchiveEntry
import com.truckerload.domain.model.MaintenanceVisitPhoto
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import com.truckerload.domain.money.Money

class MaintenanceVisitsTest {

    @Test
    fun group_sameCreatedAtAndDate_isOneVisit() {
        val created = 1_700_000_000_000L
        val entries = listOf(
            line(1, "VALVE ADJUSTMENT", 500.0, created),
            line(2, "OIL FILTER", 43.12, created),
        )
        val visits = MaintenanceVisits.group(entries)
        assertEquals(1, visits.size)
        assertEquals(543.12, visits[0].total, 0.01)
        assertEquals(listOf(1L, 2L), visits[0].ids)
        assertEquals("Shop", visits[0].shopName)
    }

    @Test
    fun group_differentCreatedAt_areSeparateVisits() {
        val a = line(1, "Oil", 80.0, createdAt = 10L)
        val b = line(2, "Tires", 400.0, createdAt = 20L, date = "2026-08-24")
        val visits = MaintenanceVisits.group(listOf(a, b))
        assertEquals(2, visits.size)
        assertEquals("Oil", visits[0].lines.single().description)
        assertEquals("Tires", visits[1].lines.single().description)
    }

    @Test
    fun attachedPhotosFollowTheirVisitAndKeepOrder() {
        val entries = listOf(
            line(1, "Oil", 80.0, createdAt = 10L),
            line(2, "Tires", 400.0, createdAt = 20L, date = "2026-08-24"),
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
        val created = 5L
        val rows = listOf(
            line(1, "Oil", 80.0, created).copy(photoPath = "/old.jpg"),
            line(2, "Filter", 20.0, created).copy(photoPath = "/old.jpg"),
        )
        val extra = MaintenanceVisitPhoto(id = 7, visitCreatedAt = created, path = "/new.jpg")
        val dup = MaintenanceVisitPhoto(id = 8, visitCreatedAt = created, path = "/old.jpg")
        val visit = MaintenanceVisits.group(rows, listOf(extra, dup)).single()
        assertEquals(listOf("/old.jpg", "/new.jpg"), visit.photos.map { it.path })
        assertNull(visit.photos.first().id)
        assertEquals(100.0, visit.total, 0.0)
    }

    @Test
    fun totalStaysExactAcrossManyItems() {
        val rows = (1..30).map { line(it.toLong(), "Item $it", 0.1, createdAt = 1L) }
        assertEquals(3.0, MaintenanceVisits.group(rows).single().total, 0.0)
    }

    private fun line(
        id: Long,
        description: String,
        amount: Double,
        createdAt: Long,
        date: String = "2026-08-25",
    ) = MaintenanceArchiveEntry(
        id = id,
        serviceName = "Shop",
        serviceDate = date,
        description = description,
        amount = Money.fromDollars(amount),
        createdAt = createdAt,
    )
}
