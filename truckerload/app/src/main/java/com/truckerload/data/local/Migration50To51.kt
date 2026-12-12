package com.truckerload.data.local

import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

/**
 * Camera/Scan links (shared spec with iOS `v14_camscan_links`). Columns only, all nullable, so no
 * existing row changes meaning:
 * - `diesel.receiptFileName` (receipt image or PDF), `printedTotalCents` and `printedPricePerGallonMills`
 *   (what the receipt printed, kept next to the saved total so a mismatch can be shown);
 * - `loads.pickupDate` (`yyyy-MM-dd`) and `rateConFileName`;
 * - `scans.linkedEntityType` / `linkedEntityId` (load, diesel, paycheck, maintenance or expense).
 * Diesel rows whose `sourceFileName` is an image or PDF get it copied into `receiptFileName`.
 */
private const val FROM_VERSION = 50
private const val TO_VERSION = 51

val MIGRATION_50_51 = object : Migration(FROM_VERSION, TO_VERSION) {
    override fun migrate(db: SupportSQLiteDatabase) = migrate50To51(db)
}

internal fun migrate50To51(db: SupportSQLiteDatabase) {
    db.addColumnIfMissing("diesel", "receiptFileName", "TEXT", requireTable = true)
    db.addColumnIfMissing("diesel", "printedTotalCents", "INTEGER", requireTable = true)
    db.addColumnIfMissing("diesel", "printedPricePerGallonMills", "INTEGER", requireTable = true)
    db.addColumnIfMissing("loads", "pickupDate", "TEXT", requireTable = true)
    db.addColumnIfMissing("loads", "rateConFileName", "TEXT", requireTable = true)
    db.addColumnIfMissing("scans", "linkedEntityType", "TEXT", requireTable = true)
    db.addColumnIfMissing("scans", "linkedEntityId", "TEXT", requireTable = true)
    db.execSQL(
        "CREATE INDEX IF NOT EXISTS `index_scans_linkedEntityType_linkedEntityId` " +
            "ON `scans` (`linkedEntityType`, `linkedEntityId`)",
    )
    val receiptExtensions = listOf(".jpg", ".jpeg", ".png", ".webp", ".heic", ".pdf")
    val isReceipt = receiptExtensions.joinToString(" OR ") { "LOWER(`sourceFileName`) LIKE '%$it'" }
    db.execSQL(
        "UPDATE `diesel` SET `receiptFileName` = `sourceFileName` " +
            "WHERE `receiptFileName` IS NULL AND `sourceFileName` IS NOT NULL AND ($isReceipt)",
    )
}
