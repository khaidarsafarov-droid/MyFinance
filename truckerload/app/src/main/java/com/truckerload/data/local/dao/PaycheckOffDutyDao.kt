package com.truckerload.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.truckerload.data.local.entities.PaycheckOffDutyWeekEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface PaycheckOffDutyDao {

    @Query("SELECT * FROM paycheck_off_duty_weeks ORDER BY weekStartDate DESC")
    fun watchAll(): Flow<List<PaycheckOffDutyWeekEntity>>

    @Query("SELECT * FROM paycheck_off_duty_weeks ORDER BY weekStartDate ASC")
    suspend fun getAll(): List<PaycheckOffDutyWeekEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(week: PaycheckOffDutyWeekEntity)

    @Query("DELETE FROM paycheck_off_duty_weeks WHERE weekStartDate = :weekStartDate")
    suspend fun delete(weekStartDate: String)

    @Query("DELETE FROM paycheck_off_duty_weeks")
    suspend fun deleteAll()
}
