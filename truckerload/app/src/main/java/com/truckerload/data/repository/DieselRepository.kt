package com.truckerload.data.repository

import androidx.room.withTransaction
import com.truckerload.data.local.AppDatabase
import com.truckerload.data.local.toDomain
import com.truckerload.data.local.toEntity
import com.truckerload.domain.importing.DieselImportIdentity
import com.truckerload.domain.model.Diesel
import com.truckerload.domain.model.DieselCalendarYear
import com.truckerload.domain.store.DieselStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map

class DieselRepository(
    private val db: AppDatabase,
    private val effects: JournalWriteEffects = JournalWriteEffects.Installed,
) : DieselStore {

    private val dao = db.dieselDao()

    fun getAllDiesel(): Flow<List<Diesel>> =
        dao.getAllDiesel().map { list -> list.map { it.toDomain() } }.flowOn(Dispatchers.IO)

    fun getDieselForWeek(weekNumber: Int, year: Int): Flow<List<Diesel>> =
        dao.getDieselForWeek(weekNumber, year).map { list -> list.map { it.toDomain() } }.flowOn(Dispatchers.IO)

    override suspend fun getDieselForWeekOnce(weekNumber: Int, year: Int): List<Diesel> =
        getDieselForWeek(weekNumber, year).first()

    suspend fun getDieselById(id: Int): Diesel? =
        dao.getById(id)?.toDomain()

    override suspend fun insertDiesel(diesel: Diesel) {
        // addedAt is an immutable stamp: no JournalSyncClock bump, so an edit never moves the fill date.
        dao.insert(diesel.withFillDate().toEntity())
        scheduleAutoBackup()
        notifyWidgetDataChanged()
    }

    /**
     * One transaction for a whole file. Transaction [Diesel.addedAt] is kept so the
     * journal day stays the fuel date and a second import of the same rows is a duplicate.
     */
    override suspend fun insertNewFills(fills: List<Diesel>) {
        if (fills.isEmpty()) return
        val wrote = db.withTransaction { insertMissing(fills) }
        if (wrote) notifyImportWrite()
    }

    override suspend fun replaceImportedWeeks(fills: List<Diesel>) {
        if (fills.isEmpty()) return
        db.withTransaction {
            fills.map { it.weekNumber to it.year }.distinct().forEach { (week, year) ->
                dao.deleteForWeek(week, year)
            }
            dao.insertAll(fills.map { it.withFillDate().toEntity() })
        }
        notifyImportWrite()
    }

    private suspend fun insertMissing(fills: List<Diesel>): Boolean {
        val seen = dao.getAllOnce().map { DieselImportIdentity.key(it.toDomain()) }.toMutableSet()
        val fresh = fills.filter { seen.add(DieselImportIdentity.key(it)) }
        if (fresh.isEmpty()) return false
        dao.insertAll(fresh.map { it.withFillDate().toEntity() })
        return true
    }

    private fun notifyImportWrite() {
        scheduleAutoBackup()
        notifyWidgetDataChanged()
    }

    override suspend fun deleteDiesel(id: Int) {
        dao.deleteById(id)
        scheduleAutoBackup()
        notifyWidgetDataChanged()
    }

    /** Deletes all fills for the trucking week, then inserts [fills], in one transaction. */
    override suspend fun replaceWeekFills(weekNumber: Int, year: Int, fills: List<Diesel>) {
        db.withTransaction {
            dao.deleteForWeek(weekNumber, year)
            if (fills.isNotEmpty()) {
                dao.insertAll(
                    fills.map { fill -> fill.withFillDate().toEntity() },
                )
            }
        }
        scheduleAutoBackup()
        notifyWidgetDataChanged()
    }

    suspend fun deleteAllDiesel() {
        dao.deleteAll()
        notifyWidgetDataChanged()
    }

    suspend fun getDieselForYear(year: Int): List<Diesel> =
        DieselCalendarYear.inYear(getAllDiesel().first(), year)

    override suspend fun getAllDieselOnce(): List<Diesel> = getAllDiesel().first()

    /** Overwrites week fields in place without bumping [Diesel.addedAt] or enqueueing sync. */
    override suspend fun replaceReportingWeeks(updated: List<Diesel>) {
        if (updated.isEmpty()) return
        dao.insertAll(updated.map { it.toEntity() })
    }

    private fun scheduleAutoBackup() = effects.onBackupWorthyWrite()

    private fun notifyWidgetDataChanged() = effects.onDataChanged()

    /** Legacy callers without a fill date get the local date of [Diesel.addedAt] once, at write. */
    private fun Diesel.withFillDate(): Diesel = if (fillDate.isBlank()) copy(fillDate = businessDate) else this
}
