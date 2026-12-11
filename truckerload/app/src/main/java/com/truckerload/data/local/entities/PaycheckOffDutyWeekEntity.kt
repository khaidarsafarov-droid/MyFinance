package com.truckerload.data.local.entities

import androidx.room.Entity
import androidx.room.PrimaryKey

/** A reporting week the driver marked "Off duty", so the missing-paycheck banner skips it. */
@Entity(tableName = "paycheck_off_duty_weeks")
data class PaycheckOffDutyWeekEntity(
    /** Week start, `yyyy-MM-dd`. */
    @PrimaryKey val weekStartDate: String,
    val addedAt: Long,
)
