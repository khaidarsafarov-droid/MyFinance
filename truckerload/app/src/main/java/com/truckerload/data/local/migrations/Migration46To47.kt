package com.truckerload.data.local.migrations

import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.truckerload.data.local.addColumnIfMissing

/**
 * Notes and a category id on each service line. Existing visits stay, with both null.
 */
private const val FROM_VERSION = 46
private const val TO_VERSION = 47

val MIGRATION_46_47 = object : Migration(FROM_VERSION, TO_VERSION) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.addColumnIfMissing(
            table = "maintenance_archive",
            column = "notes",
            definitionSql = "TEXT",
            requireTable = true,
        )
        db.addColumnIfMissing(
            table = "maintenance_archive",
            column = "category",
            definitionSql = "TEXT",
            requireTable = true,
        )
    }
}
