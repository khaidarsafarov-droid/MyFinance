package com.truckerload.data.local.entities

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "misc_expenses",
    indices = [Index(value = ["date"])],
)
data class MiscExpenseEntity(
    @PrimaryKey(autoGenerate = true) val id: Int = 0,
    /** Expense amount in cents. */
    val amount: Long,
    val description: String,
    val date: String,
    /** Legacy absolute path (schema <= 48). Kept for old backups, no longer read. */
    val receiptPhotoPath: String? = null,
    val createdAt: Long,
    val updatedAt: Long,
    /** `tolls|scales|parking|lumper|wash|supplies|showers|other`. */
    @ColumnInfo(defaultValue = "other")
    val category: String = "other",
    /** `none|pending|reimbursed`; only `none` is an operating cost. */
    @ColumnInfo(defaultValue = "none")
    val reimbStatus: String = "none",
    /** Linked load id (loads.id), or null. */
    val loadId: String? = null,
    /** Bare receipt file name, resolved by MiscExpenseReceiptStore. */
    val receiptFileName: String? = null,
)
