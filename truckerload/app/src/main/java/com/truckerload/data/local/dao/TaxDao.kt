package com.truckerload.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.truckerload.data.local.entities.TaxPaymentEntity
import com.truckerload.data.local.entities.TaxProfileEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface TaxDao {

    @Query("SELECT * FROM tax_profile WHERE id = 1")
    fun observeProfile(): Flow<TaxProfileEntity?>

    @Query("SELECT * FROM tax_profile WHERE id = 1")
    suspend fun getProfile(): TaxProfileEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertProfile(row: TaxProfileEntity)

    @Query("SELECT * FROM tax_payments ORDER BY taxYear, quarter, paidDate")
    fun observePayments(): Flow<List<TaxPaymentEntity>>

    @Query("SELECT * FROM tax_payments ORDER BY taxYear, quarter, paidDate")
    suspend fun getAllPayments(): List<TaxPaymentEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertPayment(row: TaxPaymentEntity)

    @Query("DELETE FROM tax_payments WHERE id = :id")
    suspend fun deletePayment(id: String)

    @Query("DELETE FROM tax_payments")
    suspend fun deleteAllPayments()
}
