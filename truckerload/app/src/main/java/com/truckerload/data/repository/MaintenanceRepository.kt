package com.truckerload.data.repository

import com.truckerload.data.local.AppDatabase
import com.truckerload.data.local.toDomain
import com.truckerload.data.local.toEntity
import com.truckerload.data.local.entities.TruckOdometerEntity
import com.truckerload.domain.maintenance.MaintenanceMileageUseCase
import com.truckerload.domain.maintenance.MaintenanceProgressCalculator
import com.truckerload.domain.model.MaintenanceArchiveEntry
import com.truckerload.domain.model.MaintenanceProgress
import com.truckerload.domain.model.MaintenanceTask
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.mapLatest
import java.time.LocalDate

@OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
class MaintenanceRepository(
    private val db: AppDatabase,
    private val effects: JournalWriteEffects = JournalWriteEffects.Installed,
) {
    private val dao = db.maintenanceDao()
    private val loadDao = db.loadDao()

    fun watchTasks(): Flow<List<MaintenanceTask>> =
        dao.watchTasks().map { list -> list.map { it.toDomain() } }.flowOn(Dispatchers.IO)

    fun watchArchive(): Flow<List<MaintenanceArchiveEntry>> =
        dao.watchArchive().map { list -> list.map { it.toDomain() } }.flowOn(Dispatchers.IO)

    fun watchActiveProgress(): Flow<List<MaintenanceProgress>> =
        // The load count is only a change trigger. Miles are summed per task in SQL.
        combine(dao.watchTasks(), loadDao.watchLoadCount()) { taskEntities, _ -> taskEntities }
            .mapLatest { taskEntities ->
                val today = LocalDate.now()
                taskEntities.map { it.toDomain() }
                    .filter { !it.isCompleted }
                    .map { task -> MaintenanceMileageQuery.progress(loadDao, task, today) }
            }
            .flowOn(Dispatchers.IO)

    suspend fun insertTask(task: MaintenanceTask): Long {
        val id = dao.insertTask(task.copy(id = 0).toEntity())
        scheduleAutoBackup()
        return id
    }

    suspend fun getTask(id: Long): MaintenanceTask? = dao.getTaskById(id)?.toDomain()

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
        val photoPaths = ids.mapNotNull { id ->
            dao.getArchiveById(id)?.photoPath?.takeIf { it.isNotBlank() }
        }.distinct()
        dao.deleteArchivesByIds(ids)
        photoPaths.forEach { path -> deletePhotoIfUnused(path) }
        scheduleAutoBackup()
    }

    /** Replaces the lines of one visit. A receipt file is removed only when no row still points at it. */
    suspend fun replaceVisit(oldIds: List<Long>, entries: List<MaintenanceArchiveEntry>) {
        if (oldIds.isEmpty() || entries.isEmpty()) return
        val oldPhotos = oldIds.mapNotNull { id ->
            dao.getArchiveById(id)?.photoPath?.takeIf { it.isNotBlank() }
        }.toSet()
        dao.replaceVisit(oldIds, entries.map { it.copy(id = 0).toEntity() })
        val kept = entries.mapNotNull { it.photoPath?.takeIf { path -> path.isNotBlank() } }.toSet()
        (oldPhotos - kept).forEach { path -> deletePhotoIfUnused(path) }
        scheduleAutoBackup()
    }

    private suspend fun deletePhotoIfUnused(path: String) {
        if (dao.countByPhotoPath(path) > 0) return
        runCatching { java.io.File(path).delete() }
    }

    /** Completed ТО expenses for a calendar year (by serviceDate YYYY-MM-DD). */
    suspend fun getArchiveForYear(year: Int): List<MaintenanceArchiveEntry> {
        val prefix = "%04d-%%".format(year)
        return dao.archiveWithDatePrefix(prefix).map { it.toDomain() }
    }

    /** SQL filter for the history tab and its PDF. Blank fields match everything. */
    suspend fun searchArchive(year: Int?, category: String, query: String): List<MaintenanceArchiveEntry> {
        val prefix = year?.let { "%04d-%%".format(it) }.orEmpty()
        return dao.searchArchive(prefix, category.trim(), query.trim()).map { it.toDomain() }
    }

    fun watchTruckOdometer(): Flow<Pair<Double, Long>?> =
        dao.watchTruckOdometer().map { row -> row?.let { it.miles to it.calibratedAt } }.flowOn(Dispatchers.IO)

    fun watchYearMiles(): Flow<Double> =
        loadDao.watchLoadCount().mapLatest {
            val year = LocalDate.now().year.toString()
            loadDao.sumYearMiles(year, MaintenanceMileageUseCase.MAX_PLAUSIBLE_LOAD_MILES.toDouble())
        }.flowOn(Dispatchers.IO)

    suspend fun saveTruckOdometer(miles: Double) {
        dao.upsertTruckOdometer(
            TruckOdometerEntity(
                miles = miles,
                calibratedAt = System.currentTimeMillis(),
            ),
        )
        scheduleAutoBackup()
    }

    suspend fun getDueProgressForNotifications(today: LocalDate = LocalDate.now()): List<MaintenanceProgress> {
        val active = dao.getActiveTasksOnce().map { it.toDomain() }
        return active.map { task ->
            MaintenanceMileageQuery.progress(loadDao, task, today)
        }.filter { MaintenanceProgressCalculator.shouldNotify(it) }
    }

    private fun scheduleAutoBackup() {
        effects.onBackupWorthyWrite()
        effects.onMileageInputsChanged()
    }
}
