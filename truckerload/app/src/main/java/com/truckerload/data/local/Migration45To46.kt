package com.truckerload.data.local

import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

/**
 * Several photos per service visit. Only a new table is added: existing visits keep their rows,
 * prices and their single legacy photoPath (which is still shown as the visit's first photo).
 */
private const val FROM_VERSION = 45
private const val TO_VERSION = 46

val MIGRATION_45_46 = object : Migration(FROM_VERSION, TO_VERSION) {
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
