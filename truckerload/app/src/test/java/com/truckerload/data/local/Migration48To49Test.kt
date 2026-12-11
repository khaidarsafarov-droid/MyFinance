package com.truckerload.data.local

import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.time.ZoneId

/** 48 → 49: diesel.fillDate backfill (device zone) and expense category / status / load / receipt name. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class Migration48To49Test {

    private val newYork = ZoneId.of("America/New_York")

    @Test
    fun backfillsFillDateFromAddedAt_inDeviceZone() {
        openV48("migration-48-49-fill").writableDatabase.use { db ->
            migrate48To49(db, newYork)
            db.query("SELECT id, fillDate, addedAt FROM diesel ORDER BY id").use { c ->
                assertTrue(c.moveToFirst())
                // 2026-11-30T02:30Z is still Nov 29 in New York.
                assertEquals("2026-11-29", c.getString(1))
                assertEquals(NOV_30_0230_UTC, c.getLong(2))
                assertTrue(c.moveToNext())
                assertEquals("2026-12-01", c.getString(1))
                assertFalse(c.moveToNext())
            }
            db.query("SELECT name FROM sqlite_master WHERE type = 'index' AND name = 'index_diesel_fillDate'").use { c ->
                assertTrue(c.moveToFirst())
            }
        }
    }

    @Test
    fun expenses_getDefaults_andReceiptBasename() {
        openV48("migration-48-49-misc").writableDatabase.use { db ->
            migrate48To49(db, newYork)
            db.query(
                "SELECT category, reimbStatus, loadId, receiptFileName, amount, description FROM misc_expenses ORDER BY id",
            ).use { c ->
                assertTrue(c.moveToFirst())
                assertEquals("other", c.getString(0))
                assertEquals("none", c.getString(1))
                assertTrue(c.isNull(2))
                assertEquals("misc_1.jpg", c.getString(3))
                assertEquals(1_250L, c.getLong(4))
                assertEquals("Scale ticket", c.getString(5))
                assertTrue(c.moveToNext())
                assertTrue(c.isNull(3))
                assertFalse(c.moveToNext())
            }
        }
    }

    @Test
    fun runningTwice_isHarmless_andKeepsEditedFillDate() {
        openV48("migration-48-49-twice").writableDatabase.use { db ->
            migrate48To49(db, newYork)
            db.execSQL("UPDATE diesel SET fillDate = '2026-11-20' WHERE id = 1")
            migrate48To49(db, newYork)
            db.query("SELECT fillDate FROM diesel WHERE id = 1").use { c ->
                assertTrue(c.moveToFirst())
                assertEquals("2026-11-20", c.getString(0))
            }
            db.query("SELECT COUNT(*) FROM misc_expenses").use { c ->
                assertTrue(c.moveToFirst())
                assertEquals(2, c.getInt(0))
            }
        }
    }

    @Test
    fun registeredMigration_runsInDefaultZone() {
        openV48("migration-48-49-registered").writableDatabase.use { db ->
            MIGRATION_48_49.migrate(db)
            db.query("SELECT COUNT(*) FROM diesel WHERE fillDate = ''").use { c ->
                assertTrue(c.moveToFirst())
                assertEquals(0, c.getInt(0))
            }
            db.query("SELECT loadId FROM misc_expenses WHERE id = 1").use { c ->
                assertTrue(c.moveToFirst())
                assertNull(c.getString(0))
            }
        }
    }

    private fun openV48(name: String): SupportSQLiteOpenHelper {
        val context = RuntimeEnvironment.getApplication()
        context.deleteDatabase(name)
        return FrameworkSQLiteOpenHelperFactory().create(
            SupportSQLiteOpenHelper.Configuration.builder(context)
                .name(name)
                .callback(object : SupportSQLiteOpenHelper.Callback(FROM) {
                    override fun onCreate(db: SupportSQLiteDatabase) {
                        db.execSQL(DIESEL_V48)
                        db.execSQL(MISC_V48)
                        db.execSQL(
                            "INSERT INTO diesel (weekNumber, year, weekLabel, weekStartDate, weekEndDate, totalAmount, " +
                                "rawExtractedText, addedAt) VALUES (49, 2026, 'W49', '2026-11-30', '2026-12-06', 45000, '', " +
                                "$NOV_30_0230_UTC)",
                        )
                        db.execSQL(
                            "INSERT INTO diesel (weekNumber, year, weekLabel, weekStartDate, weekEndDate, totalAmount, " +
                                "rawExtractedText, addedAt) VALUES (49, 2026, 'W49', '2026-11-30', '2026-12-06', 30000, '', " +
                                "$DEC_1_1500_UTC)",
                        )
                        db.execSQL(
                            "INSERT INTO misc_expenses (amount, description, date, receiptPhotoPath, createdAt, updatedAt) " +
                                "VALUES (1250, 'Scale ticket', '2026-12-02', '/data/user/0/app/files/misc_receipts/misc_1.jpg', 1, 1)",
                        )
                        db.execSQL(
                            "INSERT INTO misc_expenses (amount, description, date, receiptPhotoPath, createdAt, updatedAt) " +
                                "VALUES (500, 'Wash', '2026-12-03', NULL, 2, 2)",
                        )
                    }

                    override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
                })
                .build(),
        )
    }

    private companion object {
        const val FROM = 48
        const val NOV_30_0230_UTC = 1_796_005_800_000L
        const val DEC_1_1500_UTC = 1_796_137_200_000L
        const val DIESEL_V48 =
            "CREATE TABLE IF NOT EXISTS `diesel` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                "`weekNumber` INTEGER NOT NULL, `year` INTEGER NOT NULL, `weekLabel` TEXT NOT NULL, " +
                "`weekStartDate` TEXT NOT NULL, `weekEndDate` TEXT NOT NULL, `totalAmount` INTEGER NOT NULL, " +
                "`gallons` REAL, `pricePerGallon` INTEGER, `discountPricePerGallon` INTEGER, `location` TEXT, " +
                "`rawExtractedText` TEXT NOT NULL, `sourceFileName` TEXT, `addedAt` INTEGER NOT NULL)"
        const val MISC_V48 =
            "CREATE TABLE IF NOT EXISTS `misc_expenses` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                "`amount` INTEGER NOT NULL, `description` TEXT NOT NULL, `date` TEXT NOT NULL, " +
                "`receiptPhotoPath` TEXT, `createdAt` INTEGER NOT NULL, `updatedAt` INTEGER NOT NULL)"
    }
}
