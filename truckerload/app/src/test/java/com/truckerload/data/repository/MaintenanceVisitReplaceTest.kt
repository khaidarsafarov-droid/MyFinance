package com.truckerload.data.repository

import androidx.room.Room
import com.truckerload.data.local.AppDatabase
import com.truckerload.domain.model.MaintenanceArchiveEntry
import com.truckerload.domain.money.Money
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28])
class MaintenanceVisitReplaceTest {

    private lateinit var db: AppDatabase
    private lateinit var repository: MaintenanceRepository

    @Before
    fun setUp() {
        val context = RuntimeEnvironment.getApplication()
        AppDatabase.closeCurrent()
        db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        repository = MaintenanceRepository(db)
    }

    @After
    fun tearDown() {
        db.close()
        AppDatabase.closeCurrent()
    }

    @Test
    fun replaceVisit_updatesLines_andKeepsAPhotoAnotherRowStillUses() = runBlocking {
        val shared = tempPhoto("shared")
        val replaced = tempPhoto("replaced")
        val createdAt = 80L
        repository.insertArchives(
            listOf(
                entry("Oil", shared, createdAt),
                entry("Filter", shared, createdAt),
                entry("Tires", replaced, 90L),
            ),
        )
        val rows = db.maintenanceDao().getAllArchiveOnce()
        val visitIds = rows.filter { it.createdAt == createdAt }.map { it.id }
        repository.replaceVisit(
            visitIds,
            listOf(entry("Oil and filter", shared, createdAt)),
        )
        val left = db.maintenanceDao().getAllArchiveOnce()
        assertEquals(setOf("Oil and filter", "Tires"), left.map { it.description }.toSet())
        assertTrue(shared.exists())
        repository.deleteArchives(left.filter { it.description == "Tires" }.map { it.id })
        assertFalse(replaced.exists())
        assertTrue(shared.exists())
        val remaining = db.maintenanceDao().getAllArchiveOnce().single()
        repository.deleteArchives(listOf(remaining.id))
        assertFalse(shared.exists())
    }

    private fun entry(description: String, photo: File, createdAt: Long) = MaintenanceArchiveEntry(
        serviceName = "Highway Truck Stop",
        serviceDate = "2026-08-01",
        description = description,
        amount = Money.fromDollars(40.0),
        photoPath = photo.absolutePath,
        createdAt = createdAt,
    )

    private fun tempPhoto(name: String): File = File.createTempFile(name, ".jpg").apply {
        writeText("photo")
        deleteOnExit()
    }
}
