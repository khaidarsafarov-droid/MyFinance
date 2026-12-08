package com.truckerload.data.local

import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import com.truckerload.data.local.migrations.MIGRATION_45_46
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class Migration45To46OdometerTest {

    @Test
    fun addsOdometerColumn_andKeepsTheVisit() {
        openV45("migration-45-46").writableDatabase.use { db ->
            MIGRATION_45_46.migrate(db)
            db.query("SELECT description, amount, odometerMiles FROM maintenance_archive").use { cursor ->
                assertTrue(cursor.moveToFirst())
                assertEquals("Oil", cursor.getString(0))
                assertEquals(8000L, cursor.getLong(1))
                assertTrue(cursor.isNull(2))
            }
            db.query("SELECT name FROM sqlite_master WHERE type = 'table' AND name = 'truck_odometer'").use { cursor ->
                assertTrue(cursor.moveToFirst())
            }
        }
    }

    @Test
    fun runningTwice_isHarmless() {
        openV45("migration-45-46-twice").writableDatabase.use { db ->
            MIGRATION_45_46.migrate(db)
            MIGRATION_45_46.migrate(db)
            db.query("SELECT COUNT(*) FROM maintenance_archive").use { cursor ->
                assertTrue(cursor.moveToFirst())
                assertEquals(1, cursor.getInt(0))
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
                            "INSERT INTO maintenance_archive (serviceName, serviceDate, description, amount, " +
                                "photoPath, ocrText, createdAt) VALUES ('Shop', '2026-08-01', 'Oil', 8000, NULL, NULL, 1)",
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
