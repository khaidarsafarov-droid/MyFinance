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

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class Migration45To46MaintenancePhotosTest {

    @Test
    fun addsPhotoTable_andKeepsEveryExistingVisitWithItsCostAndPhoto() {
        openV45("migration-45-46-keep").writableDatabase.use { db ->
            MIGRATION_45_46.migrate(db)
            db.query("SELECT description, amount, photoPath, createdAt FROM maintenance_archive ORDER BY id").use { c ->
                assertTrue(c.moveToFirst())
                assertEquals("Oil change", c.getString(0))
                assertEquals(25_050L, c.getLong(1))
                assertEquals("/files/receipts/r1.jpg", c.getString(2))
                assertEquals(1_700_000_000_000L, c.getLong(3))
                assertTrue(c.moveToNext())
                assertEquals(4_312L, c.getLong(1))
                assertFalse(c.moveToNext())
            }
            db.query("SELECT COUNT(*) FROM maintenance_photos").use { c ->
                assertTrue(c.moveToFirst())
                assertEquals(0, c.getInt(0))
            }
            db.execSQL(
                "INSERT INTO maintenance_photos (visitCreatedAt, path, addedAt) " +
                    "VALUES (1700000000000, '/p.jpg', 1)",
            )
            db.query("SELECT id, visitCreatedAt, path FROM maintenance_photos").use { c ->
                assertTrue(c.moveToFirst())
                assertEquals(1L, c.getLong(0))
                assertEquals("/p.jpg", c.getString(2))
            }
        }
    }

    @Test
    fun runningTwice_isHarmless() {
        openV45("migration-45-46-twice").writableDatabase.use { db ->
            MIGRATION_45_46.migrate(db)
            MIGRATION_45_46.migrate(db)
            db.query("SELECT COUNT(*) FROM maintenance_archive").use { c ->
                assertTrue(c.moveToFirst())
                assertEquals(2, c.getInt(0))
            }
        }
    }

    private fun openV45(name: String): SupportSQLiteOpenHelper {
        val context = RuntimeEnvironment.getApplication()
        context.deleteDatabase(name)
        return FrameworkSQLiteOpenHelperFactory().create(
            SupportSQLiteOpenHelper.Configuration.builder(context)
                .name(name)
                .callback(object : SupportSQLiteOpenHelper.Callback(45) {
                    override fun onCreate(db: SupportSQLiteDatabase) {
                        db.execSQL(ARCHIVE_V45)
                        db.execSQL(
                            "INSERT INTO maintenance_archive " +
                                "(serviceName, serviceDate, description, amount, photoPath, ocrText, createdAt) " +
                                "VALUES ('Shop', '2026-11-01', 'Oil change', 25050, '/files/receipts/r1.jpg', NULL, 1700000000000)",
                        )
                        db.execSQL(
                            "INSERT INTO maintenance_archive " +
                                "(serviceName, serviceDate, description, amount, photoPath, ocrText, createdAt) " +
                                "VALUES ('Shop', '2026-11-01', 'Filter', 4312, '/files/receipts/r1.jpg', NULL, 1700000000000)",
                        )
                    }

                    override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
                })
                .build(),
        )
    }

    private companion object {
        const val ARCHIVE_V45 =
            "CREATE TABLE IF NOT EXISTS `maintenance_archive` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                "`serviceName` TEXT NOT NULL, `serviceDate` TEXT NOT NULL, `description` TEXT NOT NULL, " +
                "`amount` INTEGER NOT NULL, `photoPath` TEXT, `ocrText` TEXT, `createdAt` INTEGER NOT NULL)"
    }
}
