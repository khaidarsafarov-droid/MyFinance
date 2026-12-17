package com.truckerload.data.local

import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

/**
 * Booking details (GB-137 area 1 #12, shared spec with iOS). Nullable text columns only, so no
 * existing row changes meaning:
 * - loads.broker: broker or shipper name as the driver typed it or the parser found it;
 * - loads.pickupWindow / loads.deliveryWindow: appointment time "HH:mm" or window "HH:mm-HH:mm".
 */
private const val FROM_VERSION = 51
private const val TO_VERSION = 52

val MIGRATION_51_52 = object : Migration(FROM_VERSION, TO_VERSION) {
    override fun migrate(db: SupportSQLiteDatabase) = migrate51To52(db)
}

internal fun migrate51To52(db: SupportSQLiteDatabase) {
    db.addColumnIfMissing("loads", "broker", "TEXT", requireTable = true)
    db.addColumnIfMissing("loads", "pickupWindow", "TEXT", requireTable = true)
    db.addColumnIfMissing("loads", "deliveryWindow", "TEXT", requireTable = true)
}
