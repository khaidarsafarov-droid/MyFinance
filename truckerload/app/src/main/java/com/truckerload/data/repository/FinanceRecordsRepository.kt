package com.truckerload.data.repository

import com.truckerload.data.local.AppDatabase
import com.truckerload.data.local.toDomain
import com.truckerload.domain.finance.FinanceRecordMappers
import com.truckerload.domain.finance.FinanceRecords
import com.truckerload.domain.model.Diesel
import com.truckerload.domain.model.Load
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map

/**
 * Every record [com.truckerload.domain.finance.FinanceMetrics] needs, mapped once.
 * Home, widget, My numbers, Period report, Goal and Tax all read the same snapshot rules.
 */
class FinanceRecordsRepository(
    private val db: AppDatabase,
    private val loads: LoadRepository = LoadRepository(db),
    private val paychecks: PaycheckRepository = PaycheckRepository(db),
    private val diesel: DieselRepository = DieselRepository(db),
) {
    fun observe(): Flow<FinanceRecords> = observeWithLoads().map { it.records }

    /** Records plus the hydrated loads (for drill-in lists and routes). */
    fun observeWithLoads(): Flow<FinanceSnapshot> = combine(
        loads.getAllLoads(),
        diesel.getAllDiesel(),
        db.miscExpenseDao().observeAll().map { rows -> rows.map { it.toDomain() } },
        db.maintenanceDao().watchArchive().map { rows -> rows.map { it.toDomain() } },
        paychecks.getAllPaychecks(),
    ) { l, d, e, m, p -> FinanceSnapshot(FinanceRecordMappers.records(l, d, e, m, p), l) }.flowOn(Dispatchers.IO)

    suspend fun once(): FinanceRecords = observe().first()

    /** Fill-ups whose own fill date (not the paycheck week-year) falls in [year]. */
    suspend fun dieselForBusinessYear(year: Int): List<Diesel> {
        val prefix = "%04d-".format(year)
        return diesel.getAllDiesel().first().filter { it.businessDate.startsWith(prefix) }
    }
}

data class FinanceSnapshot(val records: FinanceRecords, val loads: List<Load>)
