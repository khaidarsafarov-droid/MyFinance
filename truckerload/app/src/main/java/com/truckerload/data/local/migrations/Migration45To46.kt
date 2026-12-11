package com.truckerload.data.local

import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

/**
 * Several photos per service visit. Only a new table is added: existing visits keep their rows,
 * prices and their single legacy photoPath (which is still shown as the visit's first photo).
 */
val MIGRATION_45_46 = object : Migration(45, 46) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `maintenance_photos` (" +
                "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                "`visitCreatedAt` INTEGER NOT NULL, " +
                "`path` TEXT NOT NULL, " +
                "`addedAt` INTEGER NOT NULL)",
        )
        db.execSQL(
            "CREATE INDEX IF NOT EXISTS `index_maintenance_photos_visitCreatedAt` " +
                "ON `maintenance_photos` (`visitCreatedAt`)",
        )
    }
}
