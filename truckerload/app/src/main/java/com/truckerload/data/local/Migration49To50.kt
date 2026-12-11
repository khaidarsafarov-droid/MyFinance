package com.truckerload.data.local

import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

/**
 * Taxes stage 2 (shared spec with iOS): `tax_profile` (one row, id = 1) and `tax_payments`
 * (recorded 1040-ES payments). New tables only; no existing row changes. The profile row is
 * seeded later from the old per-user preferences by [com.truckerload.data.repository.TaxRepository].
 */
private const val FROM_VERSION = 49
private const val TO_VERSION = 50

val MIGRATION_49_50 = object : Migration(FROM_VERSION, TO_VERSION) {
    override fun migrate(db: SupportSQLiteDatabase) = migrate49To50(db)
}

internal fun migrate49To50(db: SupportSQLiteDatabase) {
    db.execSQL(
        "CREATE TABLE IF NOT EXISTS `tax_profile` (`id` INTEGER NOT NULL, `driverType` TEXT, " +
            "`filingStatus` TEXT NOT NULL DEFAULT 'single', `allowNetFallback` INTEGER, " +
            "`quarterlyMode` TEXT NOT NULL DEFAULT 'actual_ytd', " +
            "`priorYearTaxCentsByYear` TEXT NOT NULL DEFAULT '{}', " +
            "`priorYearHighAgiByYear` TEXT NOT NULL DEFAULT '{}', PRIMARY KEY(`id`))",
    )
    db.execSQL(
        "CREATE TABLE IF NOT EXISTS `tax_payments` (`id` TEXT NOT NULL, `taxYear` INTEGER NOT NULL, " +
            "`quarter` INTEGER NOT NULL, `amountCents` INTEGER NOT NULL, `paidDate` TEXT NOT NULL, " +
            "`confirmationNote` TEXT NOT NULL DEFAULT '', PRIMARY KEY(`id`))",
    )
    db.execSQL("CREATE INDEX IF NOT EXISTS `index_tax_payments_taxYear` ON `tax_payments` (`taxYear`)")
}
