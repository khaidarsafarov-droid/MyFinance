package com.truckerload.data.local.entities

import androidx.room.Entity
import androidx.room.PrimaryKey

/** One row: the last odometer the driver confirmed from the dash. */
@Entity(tableName = "truck_odometer")
data class TruckOdometerEntity(
    @PrimaryKey val id: Int = SINGLE_ROW,
    val miles: Double,
    val calibratedAt: Long,
) {
    companion object {
        const val SINGLE_ROW = 1
    }
}
