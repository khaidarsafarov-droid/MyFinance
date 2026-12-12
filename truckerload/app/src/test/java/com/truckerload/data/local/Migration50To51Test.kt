package com.truckerload.data.local

import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/**
 * 50 → 51: Camera/Scan link columns. Existing rows keep every value, new columns start null,
 * receipt-like `sourceFileName`s are copied to `receiptFileName`, and the step can run twice.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class Migration50To51Test {

    @Test
    fun addsNullableColumns_keepsRows_andBackfillsReceipts() {
        open("migration-50-51").writableDatabase.use { db ->
            createV50Tables(db)
            fill(db, 1, "receipt_1.JPG")
            fill(db, 2, "driver_2026-08-17.xlsx")
            fill(db, 3, null)
            fill(db, 4, "scan.pdf")
            db.execSQL("INSERT INTO loads (id, tripId) VALUES ('l1', 'T-1')")
            db.execSQL("INSERT INTO scans (id, fileName) VALUES ('s1', 'a.pdf')")

            migrate50To51(db)
            migrate50To51(db)

            val receipts = mutableMapOf<Int, String?>()
            db.query("SELECT id, receiptFileName, printedTotalCents, printedPricePerGallonMills, totalAmount FROM diesel").use { c ->
                while (c.moveToNext()) {
                    receipts[c.getInt(0)] = c.getString(1)
                    assertTrue(c.isNull(2))
                    assertTrue(c.isNull(3))
                    assertEquals(35_000L, c.getLong(4))
                }
            }
            assertEquals("receipt_1.JPG", receipts[1])
            assertNull(receipts[2])
            assertNull(receipts[3])
            assertEquals("scan.pdf", receipts[4])

            db.query("SELECT tripId, pickupDate, rateConFileName FROM loads").use { c ->
                assertTrue(c.moveToFirst())
                assertEquals("T-1", c.getString(0))
                assertTrue(c.isNull(1))
                assertTrue(c.isNull(2))
            }
            db.query("SELECT fileName, linkedEntityType, linkedEntityId FROM scans").use { c ->
                assertTrue(c.moveToFirst())
                assertEquals("a.pdf", c.getString(0))
                assertTrue(c.isNull(1))
                assertTrue(c.isNull(2))
            }
            db.query("SELECT name FROM sqlite_master WHERE type = 'index' AND name = 'index_scans_linkedEntityType_linkedEntityId'")
                .use { assertTrue(it.moveToFirst()) }
        }
    }

    @Test
    fun existingReceiptFileNameIsNeverOverwritten() {
        open("migration-50-51-keep").writableDatabase.use { db ->
            createV50Tables(db)
            fill(db, 1, "from-source.jpg")
            migrate50To51(db)
            db.execSQL("UPDATE diesel SET receiptFileName = 'kept.jpg' WHERE id = 1")
            migrate50To51(db)
            db.query("SELECT receiptFileName FROM diesel WHERE id = 1").use { c ->
                assertTrue(c.moveToFirst())
                assertEquals("kept.jpg", c.getString(0))
            }
        }
    }

    private fun createV50Tables(db: SupportSQLiteDatabase) {
        db.execSQL(
            "CREATE TABLE diesel (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, totalAmount INTEGER NOT NULL, " +
                "sourceFileName TEXT)",
        )
        db.execSQL("CREATE TABLE loads (id TEXT NOT NULL PRIMARY KEY, tripId TEXT NOT NULL)")
        db.execSQL("CREATE TABLE scans (id TEXT NOT NULL PRIMARY KEY, fileName TEXT NOT NULL)")
    }

    private fun fill(db: SupportSQLiteDatabase, id: Int, source: String?) {
        db.execSQL("INSERT INTO diesel (id, totalAmount, sourceFileName) VALUES (?, 35000, ?)", arrayOf<Any?>(id, source))
    }

    private fun open(name: String): SupportSQLiteOpenHelper {
        val context = RuntimeEnvironment.getApplication()
        context.deleteDatabase(name)
        val config = SupportSQLiteOpenHelper.Configuration.builder(context)
            .name(name)
            .callback(object : SupportSQLiteOpenHelper.Callback(50) {
                override fun onCreate(db: SupportSQLiteDatabase) = Unit
                override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
            })
            .build()
        return FrameworkSQLiteOpenHelperFactory().create(config)
    }
}
