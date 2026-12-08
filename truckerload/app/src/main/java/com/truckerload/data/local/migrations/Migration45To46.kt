package com.truckerload.data.local.migrations

import com.truckerload.data.local.addColumnIfMissing

import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

/**
 * Truck odometer (one row) and the odometer reading stored on each service line.
 * Existing visits stay; their odometer is unknown until the driver edits them.
 */
private const val FROM_VERSION = 45
private const val TO_VERSION = 46

val MIGRATION_45_46 = object : Migration(FROM_VERSION, TO_VERSION) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.addColumnIfMissing(
            table = "maintenance_archive",
            column = "odometerMiles",
            definitionSql = "REAL",
            requireTable = true,
        )
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS `truck_odometer` (
                `id` INTEGER NOT NULL,
                `miles` REAL NOT NULL,
                `calibratedAt` INTEGER NOT NULL,
                PRIMARY KEY(`id`)
            )
            """.trimIndent(),
        )
    }
}
