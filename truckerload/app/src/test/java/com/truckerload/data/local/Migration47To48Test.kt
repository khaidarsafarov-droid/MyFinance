package com.truckerload.data.local

import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/** 47 → 48: paycheck deposit date + statement details, non-unique week index, off-duty weeks. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class Migration47To48Test {

    @Test
    fun backfillsDepositDateFromAddedAt_andKeepsRows() {
        openV47("migration-47-48-keep").writableDatabase.use { db ->
            MIGRATION_47_48.migrate(db)
            db.query(
                "SELECT netAmount, grossAmount, addedAt, depositDate, company, notes, deductions, miles, settlementDate " +
                    "FROM paychecks",
            ).use { c ->
                assertTrue(c.moveToFirst())
                assertEquals(210_000L, c.getLong(0))
                assertEquals(350_000L, c.getLong(1))
                assertEquals(1_765_000_000_000L, c.getLong(2))
                assertEquals(1_765_000_000_000L, c.getLong(3))
                for (i in 4..8) assertTrue("column $i", c.isNull(i))
                assertFalse(c.moveToNext())
            }
        }
    }

    @Test
    fun secondPaycheckForTheSameWeek_isAllowed() {
        openV47("migration-47-48-dup").writableDatabase.use { db ->
            MIGRATION_47_48.migrate(db)
            db.execSQL(
                "INSERT INTO paychecks (weekNumber, year, weekLabel, weekStartDate, weekEndDate, netAmount, " +
                    "rawExtractedText, addedAt, depositDate) VALUES (49, 2026, 'W49', '2026-11-29', '2026-12-05', " +
                    "50000, '', 2, 2)",
            )
            db.query("SELECT COUNT(*) FROM paychecks WHERE weekNumber = 49 AND year = 2026").use { c ->
                assertTrue(c.moveToFirst())
                assertEquals(2, c.getInt(0))
            }
            db.execSQL("INSERT INTO paycheck_off_duty_weeks (weekStartDate, addedAt) VALUES ('2026-11-22', 1)")
            db.query("SELECT weekStartDate FROM paycheck_off_duty_weeks").use { c ->
                assertTrue(c.moveToFirst())
                assertEquals("2026-11-22", c.getString(0))
            }
        }
    }

    @Test
    fun runningTwice_isHarmless() {
        openV47("migration-47-48-twice").writableDatabase.use { db ->
            MIGRATION_47_48.migrate(db)
            MIGRATION_47_48.migrate(db)
            db.query("SELECT COUNT(*) FROM paychecks").use { c ->
                assertTrue(c.moveToFirst())
                assertEquals(1, c.getInt(0))
            }
        }
    }

    private fun openV47(name: String): SupportSQLiteOpenHelper {
        val context = RuntimeEnvironment.getApplication()
        context.deleteDatabase(name)
        return FrameworkSQLiteOpenHelperFactory().create(
            SupportSQLiteOpenHelper.Configuration.builder(context)
                .name(name)
                .callback(object : SupportSQLiteOpenHelper.Callback(47) {
                    override fun onCreate(db: SupportSQLiteDatabase) {
                        db.execSQL(PAYCHECKS_V47)
                        db.execSQL(
                            "CREATE UNIQUE INDEX IF NOT EXISTS `index_paychecks_weekNumber_year` " +
                                "ON `paychecks` (`weekNumber`, `year`)",
                        )
                        db.execSQL("CREATE INDEX IF NOT EXISTS `index_paychecks_addedAt` ON `paychecks` (`addedAt`)")
                        db.execSQL(
                            "INSERT INTO paychecks (weekNumber, year, weekLabel, weekStartDate, weekEndDate, driverName, " +
                                "grossAmount, netAmount, rawExtractedText, sourceFileName, addedAt, sourceFilePath) " +
                                "VALUES (49, 2026, 'W49', '2026-11-29', '2026-12-05', NULL, 350000, 210000, '', NULL, " +
                                "1765000000000, NULL)",
                        )
                    }

                    override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
                })
                .build(),
        )
    }

    private companion object {
        const val PAYCHECKS_V47 =
            "CREATE TABLE IF NOT EXISTS `paychecks` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                "`weekNumber` INTEGER NOT NULL, `year` INTEGER NOT NULL, `weekLabel` TEXT NOT NULL, " +
                "`weekStartDate` TEXT NOT NULL, `weekEndDate` TEXT NOT NULL, `driverName` TEXT, " +
                "`grossAmount` INTEGER, `netAmount` INTEGER NOT NULL, `rawExtractedText` TEXT NOT NULL, " +
                "`sourceFileName` TEXT, `addedAt` INTEGER NOT NULL, `sourceFilePath` TEXT)"
    }
}
