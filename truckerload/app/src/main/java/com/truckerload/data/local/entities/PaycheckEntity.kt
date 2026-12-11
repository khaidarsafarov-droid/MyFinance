package com.truckerload.data.local.entities

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * One settlement / paycheck. Several rows may share a week (v47 dropped the unique week index:
 * the app warns about a duplicate instead of refusing it).
 */
@Entity(
    tableName = "paychecks",
    indices = [
        Index(value = ["weekNumber", "year"]),
        Index(value = ["addedAt"]),
    ],
)
data class PaycheckEntity(
    @PrimaryKey(autoGenerate = true) val id: Int = 0,
    val weekNumber: Int,
    val year: Int,
    val weekLabel: String,
    val weekStartDate: String,
    val weekEndDate: String,
    val driverName: String?,
    /** Gross pay in cents; null when the statement omitted it. */
    val grossAmount: Long?,
    /** Net pay in cents. */
    val netAmount: Long,
    val rawExtractedText: String,
    val sourceFileName: String?,
    /** Sync timestamp (bumped on every write). */
    val addedAt: Long,
    val sourceFilePath: String? = null,
    val company: String? = null,
    val notes: String? = null,
    /** Deposit / pay date (epoch ms); never bumped by saves. 0 only for rows that predate it. */
    @ColumnInfo(defaultValue = "0") val depositDate: Long = 0L,
    /** Total deductions in cents. */
    val deductions: Long? = null,
    val miles: Double? = null,
    /** Statement date, epoch ms (12:00 UTC of the day). */
    val settlementDate: Long? = null,
)
