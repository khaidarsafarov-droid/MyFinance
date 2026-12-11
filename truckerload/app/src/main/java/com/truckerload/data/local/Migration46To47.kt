package com.truckerload.data.local

import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

/**
 * Maintenance redesign: a visit gets the truck odometer and a category, a reminder gets the
 * miles snoozed in the current cycle, and a single-row table keeps the last "Update odometer"
 * reading. Only additions: every existing reminder, visit, price and photo stays as it was.
 */
private const val FROM_VERSION = 46
private const val TO_VERSION = 47

val MIGRATION_46_47 = object : Migration(FROM_VERSION, TO_VERSION) {
    override fun migrate(db: SupportSQLiteDatabase) {
        addColumnIfMissing(db, "maintenance_archive", "odometer", "INTEGER")
        addColumnIfMissing(db, "maintenance_archive", "category", "TEXT NOT NULL DEFAULT 'other'")
        addColumnIfMissing(db, "maintenance_tasks", "snoozeMiles", "INTEGER NOT NULL DEFAULT 0")
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `odometer_calibration` (" +
                "`id` INTEGER NOT NULL, " +
                "`value` INTEGER NOT NULL, " +
                "`at` INTEGER NOT NULL, " +
                "PRIMARY KEY(`id`))",
        )
    }

    private fun addColumnIfMissing(db: SupportSQLiteDatabase, table: String, column: String, type: String) {
        val exists = db.query("PRAGMA table_info(`$table`)").use { cursor ->
            val nameIndex = cursor.getColumnIndex("name")
            var found = false
            while (cursor.moveToNext()) {
                if (cursor.getString(nameIndex) == column) found = true
            }
            found
        }
        if (!exists) db.execSQL("ALTER TABLE `$table` ADD COLUMN `$column` $type")
    }
}
