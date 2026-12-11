package com.truckerload.data.local

import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.truckerload.domain.finance.FinanceDates
import java.time.ZoneId

/**
 * Other expenses + My numbers redesign (shared spec with iOS `v12_expenses_reports`):
 * - `diesel.fillDate` (`yyyy-MM-dd`, own business date) + index, backfilled from `addedAt`
 *   as the calendar date in the device zone at upgrade time;
 * - `misc_expenses`: `category` (other), `reimbStatus` (none), `loadId`, `receiptFileName`
 *   (= basename of `receiptPhotoPath`; that column is kept but no longer read).
 */
private const val FROM_VERSION = 48
private const val TO_VERSION = 49

private val NEW_MISC_COLUMNS = listOf(
    "category" to "TEXT NOT NULL DEFAULT 'other'",
    "reimbStatus" to "TEXT NOT NULL DEFAULT 'none'",
    "loadId" to "TEXT",
    "receiptFileName" to "TEXT",
)

val MIGRATION_48_49 = object : Migration(FROM_VERSION, TO_VERSION) {
    override fun migrate(db: SupportSQLiteDatabase) = migrate48To49(db, ZoneId.systemDefault())
}

/** Visible for tests: [zone] pins the device zone used for the `fillDate` backfill. */
internal fun migrate48To49(db: SupportSQLiteDatabase, zone: ZoneId) {
    if ("fillDate" !in columns(db, "diesel")) {
        db.execSQL("ALTER TABLE `diesel` ADD COLUMN `fillDate` TEXT NOT NULL DEFAULT ''")
    }
    db.execSQL("CREATE INDEX IF NOT EXISTS `index_diesel_fillDate` ON `diesel` (`fillDate`)")
    val fills = mutableListOf<Pair<Long, Long>>()
    db.query("SELECT `id`, `addedAt` FROM `diesel` WHERE `fillDate` = ''").use { c ->
        while (c.moveToNext()) fills += c.getLong(0) to c.getLong(1)
    }
    fills.forEach { (id, addedAt) ->
        db.execSQL(
            "UPDATE `diesel` SET `fillDate` = ? WHERE `id` = ?",
            arrayOf<Any>(FinanceDates.localDateOf(addedAt, zone), id),
        )
    }
    val existing = columns(db, "misc_expenses")
    NEW_MISC_COLUMNS.filter { (name, _) -> name !in existing }.forEach { (name, type) ->
        db.execSQL("ALTER TABLE `misc_expenses` ADD COLUMN `$name` $type")
    }
    val receipts = mutableListOf<Pair<Long, String>>()
    db.query(
        "SELECT `id`, `receiptPhotoPath` FROM `misc_expenses` " +
            "WHERE `receiptFileName` IS NULL AND `receiptPhotoPath` IS NOT NULL",
    ).use { c ->
        while (c.moveToNext()) receipts += c.getLong(0) to c.getString(1)
    }
    receipts.forEach { (id, path) ->
        val name = FinanceDates.receiptName(path) ?: return@forEach
        db.execSQL("UPDATE `misc_expenses` SET `receiptFileName` = ? WHERE `id` = ?", arrayOf<Any>(name, id))
    }
}

private fun columns(db: SupportSQLiteDatabase, table: String): Set<String> {
    val names = mutableSetOf<String>()
    db.query("PRAGMA table_info(`$table`)").use { cursor ->
        val nameIndex = cursor.getColumnIndex("name")
        while (cursor.moveToNext()) names += cursor.getString(nameIndex)
    }
    return names
}
