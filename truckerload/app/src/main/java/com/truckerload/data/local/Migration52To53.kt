package com.truckerload.data.local

import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

/**
 * Document tags (GB-137 area 2 #7, shared spec with iOS). Nullable text columns only, so no
 * existing row changes meaning:
 * - photos.docTag / scans.docTag: BOL, RATE_CON, LUMPER, SCALE, RECEIPT or OTHER; null = not tagged.
 */
private const val FROM_VERSION = 52
private const val TO_VERSION = 53

val MIGRATION_52_53 = object : Migration(FROM_VERSION, TO_VERSION) {
    override fun migrate(db: SupportSQLiteDatabase) = migrate52To53(db)
}

internal fun migrate52To53(db: SupportSQLiteDatabase) {
    db.addColumnIfMissing("photos", "docTag", "TEXT", requireTable = true)
    db.addColumnIfMissing("scans", "docTag", "TEXT", requireTable = true)
}
