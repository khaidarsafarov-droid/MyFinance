package com.truckerload.data.repository

import android.content.Context
import com.truckerload.data.local.AppDatabase
import com.truckerload.data.local.toDomain
import com.truckerload.data.local.toEntity
import com.truckerload.domain.model.MiscExpense
import com.truckerload.utils.MiscExpenseReceiptStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext

class MiscExpenseRepository(
    private val db: AppDatabase,
    private val appContext: Context,
    private val effects: JournalWriteEffects = JournalWriteEffects.Installed,
) {
    private val dao = db.miscExpenseDao()

    @Suppress("MaxLineLength")
    fun observeAll(): Flow<List<MiscExpense>> = dao.observeAll().map { rows -> rows.map { it.toDomain() } }.flowOn(Dispatchers.IO)

    suspend fun getAllOnce(): List<MiscExpense> = withContext(Dispatchers.IO) {
        dao.getAll().map { it.toDomain() }
    }

    /** Saves [expense] and returns its row id (the new id for an insert). */
    suspend fun upsert(expense: MiscExpense): Int = withContext(Dispatchers.IO) {
        if (expense.id > 0) {
            val previous = dao.getById(expense.id)?.toDomain()?.receiptFileName
            if (!previous.isNullOrBlank() && previous != expense.receiptFileName) {
                MiscExpenseReceiptStore.deleteByName(appContext, previous)
            }
        }
        val rowId = dao.upsert(expense.toEntity())
        effects.onBackupWorthyWrite()
        effects.onDataChanged()
        if (expense.id > 0) expense.id else rowId.toInt()
    }

    suspend fun delete(id: Int) = withContext(Dispatchers.IO) {
        val previous = dao.getById(id)?.toDomain()?.receiptFileName
        dao.deleteById(id)
        MiscExpenseReceiptStore.deleteByName(appContext, previous)
        effects.onBackupWorthyWrite()
        effects.onDataChanged()
    }

    /** Drop a camera/gallery file that was never saved to Room. */
    suspend fun discardUnsavedReceipt(currentPath: String?, initialPath: String?) = withContext(Dispatchers.IO) {
        if (!currentPath.isNullOrBlank() && currentPath != initialPath) {
            MiscExpenseReceiptStore.deleteIfManaged(appContext, currentPath)
        }
    }
}
