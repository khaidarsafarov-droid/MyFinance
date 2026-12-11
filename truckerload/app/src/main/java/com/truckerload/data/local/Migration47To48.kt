package com.truckerload.data.local

import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

/**
 * Paycheck redesign:
 * - own deposit (pay) date, backfilled from the old `addedAt` (which used to double as the pay date);
 * - statement fields: company, notes, deductions (cents), miles, settlement date;
 * - the unique week index becomes a plain index (duplicates are a soft warning now);
 * - weeks marked "Off duty" for the missing-paycheck banner.
 * Every existing row and value is kept.
 */
private const val FROM_VERSION = 47
private const val TO_VERSION = 48

private val NEW_PAYCHECK_COLUMNS = listOf(
    "company" to "TEXT",
    "notes" to "TEXT",
    "depositDate" to "INTEGER NOT NULL DEFAULT 0",
    "deductions" to "INTEGER",
    "miles" to "REAL",
    "settlementDate" to "INTEGER",
)

val MIGRATION_47_48 = object : Migration(FROM_VERSION, TO_VERSION) {
    override fun migrate(db: SupportSQLiteDatabase) {
        val existing = paycheckColumns(db)
        NEW_PAYCHECK_COLUMNS.filter { (name, _) -> name !in existing }.forEach { (name, type) ->
            db.execSQL("ALTER TABLE `paychecks` ADD COLUMN `$name` $type")
        }
        db.execSQL("UPDATE `paychecks` SET `depositDate` = `addedAt` WHERE `depositDate` = 0")
        db.execSQL("DROP INDEX IF EXISTS `index_paychecks_weekNumber_year`")
        db.execSQL(
            "CREATE INDEX IF NOT EXISTS `index_paychecks_weekNumber_year` ON `paychecks` (`weekNumber`, `year`)",
        )
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `paycheck_off_duty_weeks` (" +
                "`weekStartDate` TEXT NOT NULL, `addedAt` INTEGER NOT NULL, PRIMARY KEY(`weekStartDate`))",
        )
    }
}

private fun paycheckColumns(db: SupportSQLiteDatabase): Set<String> {
    val names = mutableSetOf<String>()
    db.query("PRAGMA table_info(`paychecks`)").use { cursor ->
        val nameIndex = cursor.getColumnIndex("name")
        while (cursor.moveToNext()) names += cursor.getString(nameIndex)
    }
    return names
}
