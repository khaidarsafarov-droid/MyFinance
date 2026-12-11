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

/** 46 → 47: visit odometer + category, reminder snoozeMiles, odometer calibration table. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class Migration46To47Test {

    @Test
    fun addsColumnsWithDefaults_andKeepsRows() {
        openV46("migration-46-47-keep").writableDatabase.use { db ->
            MIGRATION_46_47.migrate(db)
            db.query("SELECT description, amount, createdAt, odometer, category FROM maintenance_archive").use { c ->
                assertTrue(c.moveToFirst())
                assertEquals("Oil change", c.getString(0))
                assertEquals(25_050L, c.getLong(1))
                assertEquals(1_700_000_000_000L, c.getLong(2))
                assertTrue(c.isNull(3))
                assertEquals("other", c.getString(4))
                assertFalse(c.moveToNext())
            }
            db.query("SELECT title, intervalMiles, repeatIntervalDays, snoozeMiles FROM maintenance_tasks").use { c ->
                assertTrue(c.moveToFirst())
                assertEquals("Oil change", c.getString(0))
                assertEquals(15_000.0, c.getDouble(1), 0.0)
                assertEquals(180, c.getInt(2))
                assertEquals(0L, c.getLong(3))
            }
            db.execSQL("INSERT INTO odometer_calibration (id, value, at) VALUES (1, 420000, 1765000000000)")
            db.query("SELECT value, at FROM odometer_calibration WHERE id = 1").use { c ->
                assertTrue(c.moveToFirst())
                assertEquals(420_000L, c.getLong(0))
                assertEquals(1_765_000_000_000L, c.getLong(1))
            }
        }
    }

    @Test
    fun runningTwice_isHarmless() {
        openV46("migration-46-47-twice").writableDatabase.use { db ->
            MIGRATION_46_47.migrate(db)
            MIGRATION_46_47.migrate(db)
            db.query("SELECT COUNT(*) FROM maintenance_archive").use { c ->
                assertTrue(c.moveToFirst())
                assertEquals(1, c.getInt(0))
            }
        }
    }

    private fun openV46(name: String): SupportSQLiteOpenHelper {
        val context = RuntimeEnvironment.getApplication()
        context.deleteDatabase(name)
        return FrameworkSQLiteOpenHelperFactory().create(
            SupportSQLiteOpenHelper.Configuration.builder(context)
                .name(name)
                .callback(object : SupportSQLiteOpenHelper.Callback(46) {
                    override fun onCreate(db: SupportSQLiteDatabase) {
                        db.execSQL(ARCHIVE_V46)
                        db.execSQL(TASKS_V46)
                        db.execSQL(
                            "INSERT INTO maintenance_archive " +
                                "(serviceName, serviceDate, description, amount, photoPath, ocrText, createdAt) " +
                                "VALUES ('Shop', '2026-11-01', 'Oil change', 25050, NULL, NULL, 1700000000000)",
                        )
                        db.execSQL(
                            "INSERT INTO maintenance_tasks (title, startDate, reminderType, intervalMiles, " +
                                "odometerAtStart, dueDate, repeatIntervalDays, isCompleted, completedAt, notifiedAt, " +
                                "createdAt, updatedAt) VALUES ('Oil change', '2026-11-01', 'MILES', 15000.0, " +
                                "400000.0, NULL, 180, 0, NULL, NULL, 1, 1)",
                        )
                    }

                    override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
                })
                .build(),
        )
    }

    private companion object {
        const val ARCHIVE_V46 =
            "CREATE TABLE IF NOT EXISTS `maintenance_archive` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                "`serviceName` TEXT NOT NULL, `serviceDate` TEXT NOT NULL, `description` TEXT NOT NULL, " +
                "`amount` INTEGER NOT NULL, `photoPath` TEXT, `ocrText` TEXT, `createdAt` INTEGER NOT NULL)"
        const val TASKS_V46 =
            "CREATE TABLE IF NOT EXISTS `maintenance_tasks` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                "`title` TEXT NOT NULL, `startDate` TEXT NOT NULL, `reminderType` TEXT NOT NULL, " +
                "`intervalMiles` REAL, `odometerAtStart` REAL, `dueDate` TEXT, `repeatIntervalDays` INTEGER, " +
                "`isCompleted` INTEGER NOT NULL, `completedAt` INTEGER, `notifiedAt` INTEGER, " +
                "`createdAt` INTEGER NOT NULL, `updatedAt` INTEGER NOT NULL)"
    }
}
