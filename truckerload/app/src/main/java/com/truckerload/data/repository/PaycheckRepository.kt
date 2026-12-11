package com.truckerload.data.repository

import com.truckerload.data.local.AppDatabase
import com.truckerload.data.local.entities.PaycheckOffDutyWeekEntity
import com.truckerload.data.local.toDomain
import com.truckerload.data.local.toEntity
import com.truckerload.domain.model.JournalSyncClock
import com.truckerload.domain.model.Paycheck
import com.truckerload.domain.store.PaycheckStore
import com.truckerload.utils.PaycheckSourceFiles
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map

class PaycheckRepository(
    private val db: AppDatabase,
    private val effects: JournalWriteEffects = JournalWriteEffects.Installed,
) : PaycheckStore {

    private val dao = db.paycheckDao()
    private val offDutyDao = db.paycheckOffDutyDao()

    fun getAllPaychecks(): Flow<List<Paycheck>> =
        dao.getAllPaychecks().map { list -> list.map { it.toDomain() } }.flowOn(Dispatchers.IO)

    suspend fun getPaycheckForWeek(weekNumber: Int, year: Int): Paycheck? =
        dao.getPaycheckForWeek(weekNumber, year)?.toDomain()

    suspend fun getPaychecksForWeekOnce(weekNumber: Int, year: Int): List<Paycheck> =
        dao.getPaychecksForWeekOnce(weekNumber, year).map { it.toDomain() }

    fun getPaychecksForWeek(weekNumber: Int, year: Int): Flow<List<Paycheck>> =
        dao.getPaychecksForWeek(weekNumber, year).map { list -> list.map { it.toDomain() } }.flowOn(Dispatchers.IO)

    fun watchOffDutyWeeks(): Flow<List<String>> =
        offDutyDao.watchAll().map { rows -> rows.map { it.weekStartDate } }.flowOn(Dispatchers.IO)

    suspend fun getOffDutyWeeksOnce(): List<String> =
        offDutyDao.getAll().map { it.weekStartDate }

    suspend fun markOffDuty(weekStartDate: String) {
        offDutyDao.upsert(
            PaycheckOffDutyWeekEntity(
                weekStartDate = weekStartDate,
                addedAt = System.currentTimeMillis(),
            ),
        )
        scheduleAutoBackup()
    }

    suspend fun clearOffDuty(weekStartDate: String) {
        offDutyDao.delete(weekStartDate)
        scheduleAutoBackup()
    }

    suspend fun replaceOffDutyWeeks(weekStarts: List<String>) {
        offDutyDao.deleteAll()
        val now = System.currentTimeMillis()
        weekStarts.distinct().forEach { start ->
            offDutyDao.upsert(PaycheckOffDutyWeekEntity(weekStartDate = start, addedAt = now))
        }
    }

    /**
     * Inserts a new paycheck. Callers that want to replace an existing week row must
     * pass that row's [Paycheck.id] so [insert] updates it in place.
     */
    suspend fun insertPaycheck(paycheck: Paycheck) {
        dao.insert(paycheck.withSyncTimestamp().toEntity())
        scheduleAutoBackup()
        notifyWidgetDataChanged()
    }

    suspend fun updatePaycheck(paycheck: Paycheck) {
        dao.update(paycheck.withSyncTimestamp().toEntity())
        scheduleAutoBackup()
        notifyWidgetDataChanged()
    }

    private fun Paycheck.withSyncTimestamp(): Paycheck =
        copy(addedAt = JournalSyncClock.bump(addedAt))

    override suspend fun deletePaycheck(id: Int) {
        val existing = dao.getById(id)
        dao.deleteById(id)
        existing?.sourceFilePath?.let { path ->
            AppDatabase.hostContext()?.let { ctx ->
                PaycheckSourceFiles.delete(ctx, path)
            }
        }
        scheduleAutoBackup()
        notifyWidgetDataChanged()
    }

    /** Deletes only the DB row; the caller owns the file (used for undoable deletes). */
    suspend fun deletePaycheckRowOnly(id: Int) {
        dao.deleteById(id)
        scheduleAutoBackup()
        notifyWidgetDataChanged()
    }

    suspend fun restorePaycheck(paycheck: Paycheck) {
        dao.insert(paycheck.toEntity())
        scheduleAutoBackup()
        notifyWidgetDataChanged()
    }

    suspend fun deleteAllPaychecks() {
        dao.deleteAll()
        notifyWidgetDataChanged()
    }

    suspend fun getPaychecksForYear(year: Int): List<Paycheck> =
        getAllPaychecks().first().filter { it.year == year }

    override suspend fun getAllPaychecksOnce(): List<Paycheck> = getAllPaychecks().first()

    /** Overwrites week fields in place without bumping [Paycheck.addedAt]. */
    override suspend fun replaceReportingWeeks(updated: List<Paycheck>) {
        if (updated.isEmpty()) return
        dao.insertAll(updated.map { it.toEntity() })
    }

    private fun scheduleAutoBackup() = effects.onBackupWorthyWrite()

    private fun notifyWidgetDataChanged() = effects.onDataChanged()
}
