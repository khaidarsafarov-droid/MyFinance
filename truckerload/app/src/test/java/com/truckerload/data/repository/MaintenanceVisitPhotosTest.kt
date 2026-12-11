package com.truckerload.data.repository

import androidx.room.Room
import com.truckerload.data.backup.BackupArchive
import com.truckerload.data.backup.BackupData
import com.truckerload.data.backup.BackupDataCodec
import com.truckerload.data.backup.BackupMaintenanceArchive
import com.truckerload.data.backup.BackupMediaPlacer
import com.truckerload.data.backup.BackupRoomApplier
import com.truckerload.data.backup.BackupSchema
import com.truckerload.data.local.AppDatabase
import com.truckerload.domain.maintenance.MaintenancePhotoPaths
import com.truckerload.domain.maintenance.MaintenanceVisits
import com.truckerload.domain.model.MaintenanceArchiveEntry
import com.truckerload.domain.money.Money
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28])
class MaintenanceVisitPhotosTest {

    @get:Rule
    val tmp = TemporaryFolder()

    private lateinit var db: AppDatabase
    private lateinit var repo: MaintenanceRepository

    @Before
    fun setUp() {
        db = Room.inMemoryDatabaseBuilder(RuntimeEnvironment.getApplication(), AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        repo = MaintenanceRepository(db)
    }

    @After
    fun tearDown() {
        db.close()
    }

    private fun photoFile(name: String): File = tmp.newFile(name).apply { writeBytes(byteArrayOf(1, 2, 3, 4)) }

    private fun entry(desc: String, cents: Long, created: Long, photo: String? = null) = MaintenanceArchiveEntry(
        serviceName = "Shop",
        serviceDate = "2026-12-01",
        description = desc,
        amount = Money.fromCents(cents),
        photoPath = photo,
        createdAt = created,
    )

    private suspend fun visits() = MaintenanceVisits.group(repo.watchArchive().first(), repo.watchVisitPhotos().first())

    @Test
    fun newVisitKeepsItemsTotalAndUnlimitedPhotos() = runBlocking {
        val files = (1..12).map { photoFile("p$it.jpg").absolutePath }
        repo.addVisit(listOf(entry("Oil", 8_000, 100), entry("Filter", 2_025, 100)), files)
        val visit = visits().single()
        assertEquals(100.25, visit.total, 0.0)
        assertEquals(12, visit.photos.size)
        assertEquals(files, visit.photos.map { it.path })
    }

    @Test
    fun editingItemsKeepsThePhotos() = runBlocking {
        val file = photoFile("a.jpg").absolutePath
        repo.addVisit(listOf(entry("Oil", 8_000, 100)), listOf(file))
        val before = visits().single()
        repo.replaceVisit(before.ids, listOf(entry("Oil", 9_000, 100), entry("Wipers", 1_500, 100)))
        val after = visits().single()
        assertEquals(105.0, after.total, 0.0)
        assertEquals(listOf(file), after.photos.map { it.path })
    }

    @Test
    fun deletingOnePhotoRemovesRowAndFileOnly() = runBlocking {
        val a = photoFile("a.jpg")
        val b = photoFile("b.jpg")
        repo.addVisit(listOf(entry("Oil", 8_000, 100)), listOf(a.absolutePath, b.absolutePath))
        val photo = visits().single().photos.first()
        repo.deleteVisitPhoto(photo)
        val visit = visits().single()
        assertEquals(listOf(b.absolutePath), visit.photos.map { it.path })
        assertFalse(a.exists())
        assertTrue(b.exists())
        assertEquals(80.0, visit.total, 0.0)
    }

    @Test
    fun legacySinglePhotoCanBeDeletedToo() = runBlocking {
        val legacy = photoFile("legacy.jpg")
        repo.insertArchives(listOf(entry("Oil", 8_000, 7, legacy.absolutePath), entry("Filter", 100, 7, legacy.absolutePath)))
        val photo = visits().single().photos.single()
        assertEquals(null, photo.id)
        repo.deleteVisitPhoto(photo)
        assertTrue(visits().single().photos.isEmpty())
        assertFalse(legacy.exists())
    }

    @Test
    fun deletingTheVisitDeletesAllItsPhotoFilesButNotOtherVisits() = runBlocking {
        val mine = listOf(photoFile("m1.jpg"), photoFile("m2.jpg"))
        val other = photoFile("o1.jpg")
        repo.addVisit(listOf(entry("Oil", 8_000, 100)), mine.map { it.absolutePath })
        repo.addVisit(listOf(entry("Tires", 40_000, 200)), listOf(other.absolutePath))
        val target = visits().first { it.createdAt == 100L }
        repo.deleteArchives(target.ids)
        assertTrue(mine.none { it.exists() })
        assertTrue(other.exists())
        val left = visits().single()
        assertEquals(200L, left.createdAt)
        assertEquals(1, left.photos.size)
    }

    private suspend fun exportedBackup(): BackupData {
        val stored = db.maintenanceDao().getAllPhotosOnce().groupBy { it.visitCreatedAt }
        return BackupData(
            schemaVersion = BackupSchema.CURRENT,
            maintenanceArchive = db.maintenanceDao().getAllArchiveOnce().map {
                val paths = MaintenancePhotoPaths.split(it.photoPath) + stored[it.createdAt].orEmpty().map { p -> p.path }
                BackupMaintenanceArchive(
                    id = it.id,
                    serviceName = it.serviceName,
                    serviceDate = it.serviceDate,
                    description = it.description,
                    amount = it.amount / 100.0,
                    photoPath = MaintenancePhotoPaths.join(paths),
                    createdAt = it.createdAt,
                )
            },
        )
    }

    @Test
    fun backupListsVisitPhotosInPhotoPathOnePerLineLikeIos() = runBlocking {
        val a = photoFile("a.jpg").absolutePath
        val b = photoFile("b.jpg").absolutePath
        repo.addVisit(listOf(entry("Oil", 8_000, 100), entry("Filter", 2_000, 100)), listOf(a, b))
        val backup = exportedBackup()
        assertTrue(backup.maintenanceArchive.all { it.photoPath == "$a\n$b" })
        val decoded = BackupDataCodec.decode(BackupDataCodec.toJson(backup))
        assertEquals(listOf(a, b), MaintenancePhotoPaths.split(decoded.maintenanceArchive.first().photoPath))
    }

    @Test
    fun backupCarriesEveryVisitPhotoThroughZipAndRestore() = runBlocking {
        val a = photoFile("a.jpg")
        val b = photoFile("b.jpg")
        repo.addVisit(listOf(entry("Oil", 8_000, 100)), listOf(a.absolutePath, b.absolutePath))
        val backup = exportedBackup()
        val rowId = backup.maintenanceArchive.single().id

        val media = BackupArchive.mediaEntries(backup)
        assertEquals(listOf("media/maintenance/m$rowId", "media/maintenance/m${rowId}_1"), media.map { it.name })
        val zip = ByteArrayOutputStream().also {
            BackupArchive.write(it, BackupDataCodec.toJson(backup).toByteArray(), media)
        }.toByteArray()
        val contents = BackupArchive.read(ByteArrayInputStream(zip), tmp.newFolder("stage"), 1 shl 20)
        assertEquals(2, contents.maintenancePhotos.size)

        val photosDir = tmp.newFolder("photos")
        val placed = BackupMediaPlacer.place(
            contents,
            backup,
            BackupMediaPlacer.Targets(photosDir = photosDir, scansDir = tmp.newFolder("scans")),
        )
        val restored = MaintenancePhotoPaths.split(placed.backup.maintenanceArchive.single().photoPath)
        assertEquals(2, restored.size)
        assertTrue(restored.all { File(it).isFile && File(it).parentFile!!.canonicalPath == photosDir.canonicalPath })
        assertArrayEquals(a.readBytes(), File(restored[0]).readBytes())
        assertArrayEquals(b.readBytes(), File(restored[1]).readBytes())

        db.maintenanceDao().deleteAllArchive()
        db.maintenanceDao().deleteAllPhotos()
        BackupRoomApplier.applyMaintenanceReplace(db, placed.backup)
        val visit = visits().single()
        assertEquals(80.0, visit.total, 0.0)
        assertEquals(restored, visit.photos.map { it.path })
    }

    @Test
    fun backupFromIosWithRelativePathsSplitByNewlineShowsEveryPhoto() = runBlocking {
        val json = """{"schemaVersion":2,"loads":[],"paychecks":[],"diesel":[],"maintenanceTasks":[],"maintenanceArchive":[
            {"id":1,"serviceName":"Shop","serviceDate":"2026-01-02","description":"Oil","amount":50.0,
             "photoPath":"receipts/one.jpg\nreceipts/two.jpg","createdAt":5}]}"""
        BackupRoomApplier.applyMaintenanceReplace(db, BackupDataCodec.decode(json))
        assertEquals(listOf("receipts/one.jpg", "receipts/two.jpg"), visits().single().photos.map { it.path })
    }

    @Test
    fun deletingOneLegacyListedPhotoKeepsTheOthers() = runBlocking {
        val a = photoFile("l1.jpg")
        val b = photoFile("l2.jpg")
        repo.insertArchives(listOf(entry("Oil", 8_000, 7, "${a.absolutePath}\n${b.absolutePath}")))
        val first = visits().single().photos.first()
        repo.deleteVisitPhoto(first)
        assertEquals(listOf(b.absolutePath), visits().single().photos.map { it.path })
        assertFalse(a.exists())
        assertTrue(b.exists())
    }

    @Test
    fun olderBackupWithoutPhotoListStillRestores() = runBlocking {
        val json = """{"schemaVersion":2,"loads":[],"paychecks":[],"diesel":[],"maintenanceTasks":[],"maintenanceArchive":[
            {"id":1,"serviceName":"Shop","serviceDate":"2026-01-02","description":"Oil","amount":50.0,"createdAt":5}]}"""
        val decoded = BackupDataCodec.decode(json)
        assertEquals(null, decoded.maintenancePhotos)
        BackupRoomApplier.applyMaintenanceReplace(db, decoded)
        assertEquals(50.0, visits().single().total, 0.0)
    }
}
