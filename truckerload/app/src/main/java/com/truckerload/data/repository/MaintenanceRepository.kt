package com.truckerload.data.repository

import androidx.room.withTransaction
import com.truckerload.data.local.AppDatabase
import com.truckerload.data.local.entities.MaintenancePhotoEntity
import com.truckerload.data.local.toDomain
import com.truckerload.data.local.toEntity
import com.truckerload.domain.maintenance.MaintenancePhotoPaths
import com.truckerload.domain.maintenance.MaintenanceProgressCalculator
import com.truckerload.domain.model.MaintenanceArchiveEntry
import com.truckerload.domain.model.MaintenanceProgress
import com.truckerload.domain.model.MaintenanceTask
import com.truckerload.domain.model.MaintenanceVisitPhoto
import com.truckerload.domain.model.OdometerCalibration
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.mapLatest

@OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
@Suppress("MaxLineLength")
class MaintenanceRepository(private val db: AppDatabase, private val effects: JournalWriteEffects = JournalWriteEffects.Installed) {
    private val dao = db.maintenanceDao()
    private val loadDao = db.loadDao()

    @Suppress("MaxLineLength")
    fun watchTasks(): Flow<List<MaintenanceTask>> = dao.watchTasks().map { list -> list.map { it.toDomain() } }.flowOn(Dispatchers.IO)

    fun watchArchive(): Flow<List<MaintenanceArchiveEntry>> =
        dao.watchArchive().map { list -> list.map { it.toDomain() } }.flowOn(Dispatchers.IO)

    fun watchActiveProgress(): Flow<List<MaintenanceProgress>> = // The other flows are only change triggers. Miles are summed in SQL.
        combine(dao.watchTasks(), loadDao.watchLoadCount(), dao.watchArchive(), dao.watchCalibration()) { taskEntities, _, _, _ ->
            taskEntities
        }
            .mapLatest { taskEntities ->
                val now = System.currentTimeMillis()
                val active = taskEntities.map { it.toDomain() }.filter { !it.isCompleted }
                MaintenanceMileageQuery.progressAll(db, active, now)
            }
            .flowOn(Dispatchers.IO)

    /** The truck's estimated odometer now (null until any real reading exists). */
    internal fun watchOdometerEstimate(): Flow<MaintenanceMileageQuery.OdometerEstimate?> =
        combine(dao.watchTasks(), loadDao.watchLoadCount(), dao.watchArchive(), dao.watchCalibration()) { _, _, _, _ -> Unit }
            .mapLatest { MaintenanceMileageQuery.odometerEstimate(db) }
            .flowOn(Dispatchers.IO)

    fun watchCalibration(): Flow<OdometerCalibration?> = dao.watchCalibration().map { it?.toDomain() }.flowOn(Dispatchers.IO)

    /** "Update odometer": stores the real reading; later estimates start from it. */
    suspend fun setCalibration(value: Long, at: Long = System.currentTimeMillis()) {
        dao.upsertCalibration(OdometerCalibration(value, at).toEntity())
        scheduleAutoBackup()
    }

    /**
     * "Done": saves the service visit and rolls the reminder over (or completes it) in one
     * transaction, so history and the next cycle never disagree.
     */
    suspend fun completeWithService(updatedTask: MaintenanceTask, entries: List<MaintenanceArchiveEntry>, photoPaths: List<String>) {
        val now = System.currentTimeMillis()
        db.withTransaction {
            dao.updateTask(updatedTask.copy(updatedAt = now).toEntity())
            if (entries.isNotEmpty()) {
                val createdAt = entries.first().createdAt
                dao.insertArchives(entries.map { it.copy(id = 0).toEntity() })
                if (photoPaths.isNotEmpty()) {
                    dao.insertPhotos(
                        photoPaths.map { MaintenancePhotoEntity(visitCreatedAt = createdAt, path = it, addedAt = now) },
                    )
                }
            }
        }
        scheduleAutoBackup()
    }

    suspend fun getTask(id: Long): MaintenanceTask? = dao.getTaskById(id)?.toDomain()

    suspend fun insertTask(task: MaintenanceTask): Long {
        val id = dao.insertTask(task.copy(id = 0).toEntity())
        scheduleAutoBackup()
        return id
    }

    suspend fun updateTask(task: MaintenanceTask) {
        dao.updateTask(task.copy(updatedAt = System.currentTimeMillis()).toEntity())
        scheduleAutoBackup()
    }

    suspend fun markCompleted(id: Long) {
        val existing = dao.getTaskById(id)?.toDomain() ?: return
        updateTask(
            existing.copy(
                isCompleted = true,
                completedAt = System.currentTimeMillis(),
            ),
        )
    }

    suspend fun markNotified(id: Long) {
        val existing = dao.getTaskById(id)?.toDomain() ?: return
        updateTask(existing.copy(notifiedAt = System.currentTimeMillis()))
    }

    suspend fun deleteTask(id: Long) {
        dao.deleteTask(id)
        scheduleAutoBackup()
    }

    suspend fun insertArchive(entry: MaintenanceArchiveEntry): Long {
        val id = dao.insertArchive(entry.copy(id = 0).toEntity())
        scheduleAutoBackup()
        return id
    }

    suspend fun insertArchives(entries: List<MaintenanceArchiveEntry>) {
        if (entries.isEmpty()) return
        dao.insertArchives(entries.map { it.copy(id = 0).toEntity() })
        scheduleAutoBackup()
    }

    suspend fun deleteArchive(id: Long) {
        deleteArchives(listOf(id))
    }

    suspend fun deleteArchives(ids: List<Long>) {
        if (ids.isEmpty()) return
        val rows = ids.mapNotNull { id -> dao.getArchiveById(id) }
        val legacyPaths = rows.flatMap { MaintenancePhotoPaths.split(it.photoPath) }.distinct()
        val visitKeys = rows.map { it.createdAt }.distinct()
        val photoPaths = mutableListOf<String>()
        db.withTransaction {
            ids.forEach { dao.deleteArchive(it) }
            // A visit's attached photos go with its last item.
            visitKeys.filter { dao.countArchiveByCreatedAt(it) == 0 }.forEach { createdAt ->
                photoPaths += dao.getPhotosForVisit(createdAt).map { it.path }
                dao.deletePhotosForVisit(createdAt)
            }
        }
        (legacyPaths + photoPaths).distinct().forEach { path ->
            runCatching { java.io.File(path).delete() }
        }
        scheduleAutoBackup()
    }

    /**
     * Saves an edited visit: its old item rows are replaced by [entries] in one transaction.
     * Photos stay untouched because they are keyed by the visit's createdAt, which [entries] keep.
     */
    suspend fun replaceVisit(oldIds: List<Long>, entries: List<MaintenanceArchiveEntry>) {
        if (entries.isEmpty()) return
        db.withTransaction {
            oldIds.forEach { dao.deleteArchive(it) }
            dao.insertArchives(entries.map { it.copy(id = 0).toEntity() })
        }
        scheduleAutoBackup()
    }

    /** Saves a new visit with its items and already-copied photos in one transaction. */
    suspend fun addVisit(entries: List<MaintenanceArchiveEntry>, photoPaths: List<String>) {
        if (entries.isEmpty()) return
        val createdAt = entries.first().createdAt
        val now = System.currentTimeMillis()
        db.withTransaction {
            dao.insertArchives(entries.map { it.copy(id = 0).toEntity() })
            if (photoPaths.isNotEmpty()) {
                dao.insertPhotos(
                    photoPaths.map { MaintenancePhotoEntity(visitCreatedAt = createdAt, path = it, addedAt = now) },
                )
            }
        }
        scheduleAutoBackup()
    }

    fun watchVisitPhotos(): Flow<List<MaintenanceVisitPhoto>> =
        dao.watchPhotos().map { list -> list.map { it.toDomain() } }.flowOn(Dispatchers.IO)

    /** Attaches an already-copied [path] to the visit identified by [visitCreatedAt]. */
    suspend fun addVisitPhoto(visitCreatedAt: Long, path: String): Long {
        val id = dao.insertPhoto(
            MaintenancePhotoEntity(
                visitCreatedAt = visitCreatedAt,
                path = path,
                addedAt = System.currentTimeMillis(),
            ),
        )
        scheduleAutoBackup()
        return id
    }

    /** Removes one photo from its visit and deletes the file. The visit and its items stay. */
    suspend fun deleteVisitPhoto(photo: MaintenanceVisitPhoto) {
        db.withTransaction {
            val id = photo.id
            if (id != null) {
                dao.deletePhoto(id)
            } else {
                // Legacy storage: the row's photoPath lists one or more paths, one per line.
                dao.getArchiveByCreatedAt(photo.visitCreatedAt).forEach { row ->
                    val paths = MaintenancePhotoPaths.split(row.photoPath)
                    if (photo.path in paths) {
                        dao.updateArchivePhotoPath(row.id, MaintenancePhotoPaths.join(paths - photo.path))
                    }
                }
            }
        }
        runCatching { java.io.File(photo.path).delete() }
        scheduleAutoBackup()
    }

    /** Completed ТО expenses for a calendar year (by serviceDate YYYY-MM-DD). */
    suspend fun getArchiveForYear(year: Int): List<MaintenanceArchiveEntry> {
        val prefix = "%04d-".format(year)
        return dao.getAllArchiveOnce()
            .map { it.toDomain() }
            .filter { it.serviceDate.startsWith(prefix) }
            .sortedBy { it.serviceDate }
    }

    @Suppress("MaxLineLength")
    suspend fun getDueProgressForNotifications(nowMillis: Long = System.currentTimeMillis()): List<MaintenanceProgress> {
        val active = dao.getActiveTasksOnce().map { it.toDomain() }
        return MaintenanceMileageQuery.progressAll(db, active, nowMillis)
            .filter { MaintenanceProgressCalculator.shouldNotify(it) }
    }

    private fun scheduleAutoBackup() {
        effects.onBackupWorthyWrite()
        effects.onMileageInputsChanged()
    }
}
