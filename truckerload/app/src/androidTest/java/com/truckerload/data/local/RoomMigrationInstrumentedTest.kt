package com.truckerload.data.local

import androidx.room.migration.Migration
import androidx.room.testing.MigrationTestHelper
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.IOException

/**
 * MigrationTestHelper coverage for Room forward path.
 * Exported schemas (28–51) are mounted as androidTest assets and used with
 * [MigrationTestHelper.runMigrationsAndValidate].
 * Older start versions have no historical schema JSON, so those tests build a
 * fixture and apply migrations directly. The helper's boolean flag only
 * controls dropped-table checks; it does not skip schema validation.
 */
@RunWith(AndroidJUnit4::class)
class RoomMigrationInstrumentedTest {

    private val testDb = "migration-test"

    @get:Rule
    val helper: MigrationTestHelper = MigrationTestHelper(
        InstrumentationRegistry.getInstrumentation(),
        AppDatabase::class.java,
        emptyList(),
        FrameworkSQLiteOpenHelperFactory(),
    )

    @Test
    @Throws(IOException::class)
    fun migrate6To36_smoke() {
        val db = migrateFixture(6, 36, ALL_MIGRATIONS_FROM_V6) {
            execSQL(V6_LOADS_DDL)
            execSQL(
                """
                INSERT INTO loads (
                  id, tripId, date, totalRate, totalMiles, pointA, pointB,
                  puCount, delCount, weekNumber, year, rawMessage, parsedAt, updatedAt
                ) VALUES (
                  'id-1', 'T-SMOKE', '2026-01-15', 1000.0, 400.0, 'A', 'B',
                  1, 1, 3, 2026, 'raw', 1, 1
                )
                """.trimIndent(),
            )
            // Pre-v6 tables never created by forward migrations — stub for INDEX DDL.
            execSQL(DIESEL_DDL)
            execSQL(PAYCHECKS_DDL)
        }
        db.query("SELECT COUNT(*) FROM loads").use { c ->
            assertTrue(c.moveToFirst())
            assertEquals(1, c.getInt(0))
        }
        assertTrue(db.hasColumn("loads", "firstPuMillis"))
        assertTrue(db.hasColumn("loads", "actualFinishDate"))
        assertTrue(db.hasColumn("loads", "equipmentType"))
        assertTrue(db.hasTable("crowd_rates"))
        assertTrue(db.hasColumn("crowd_rates", "equipmentType"))
        assertTrue(db.hasColumn("diesel", "discountPricePerGallon"))
        assertTrue(db.hasColumn("loads", "disputeAmount"))
        assertTrue(db.hasColumn("loads", "disputeApplyToLoad"))
        assertTrue(db.hasColumn("loads", "disputeAmountApplied"))
        assertTrue(db.hasColumn("scans", "category"))
        assertTrue(db.hasTable("media_sync_queue"))
        assertTrue(db.hasTable("user_accounts"))
        assertTrue(db.hasTable("driver_professional_profiles"))
        assertTrue(!db.hasTable("community_profiles"))
        assertTrue(!db.hasTable("voice_rooms"))
        assertTrue(!db.hasTable("social_chats"))
        db.query("SELECT tripId FROM loads WHERE id = 'id-1'").use { c ->
            assertTrue(c.moveToFirst())
            assertEquals("T-SMOKE", c.getString(0))
        }
        assertTableInfoHas(db, "loads", "firstPuMillis")
    }

    @Test
    @Throws(IOException::class)
    fun migrate22To23() {
        val db = migrateFixture(22, 23, arrayOf(MIGRATION_22_23)) {
            execSQL(DIESEL_DDL)
            execSQL(PAYCHECKS_DDL)
            execSQL(
                "INSERT INTO diesel (id, date, gallons, pricePerGallon, total, location, weekNumber, year, addedAt) " +
                    "VALUES ('d1', '2026-01-01', 10.0, 3.0, 30.0, 'X', 1, 2026, 1)",
            )
        }
        db.query("SELECT COUNT(*) FROM diesel").use { c ->
            assertTrue(c.moveToFirst())
            assertEquals(1, c.getInt(0))
        }
        assertTrue(indexExists(db, "index_diesel_weekNumber_year"))
        assertTrue(indexExists(db, "index_paychecks_weekNumber_year"))
    }

    @Test
    @Throws(IOException::class)
    fun migrate25To26() {
        val db = migrateFixture(25, 26, arrayOf(MIGRATION_25_26)) {
            execSQL(PHOTOS_V25_DDL)
            execSQL(SCANS_V25_DDL)
            execSQL(
                "INSERT INTO photos (id, fileName, filePath, createdAt, loadId, tripId, loadDate) " +
                    "VALUES ('p1', 'a.jpg', '/a', 1, NULL, NULL, NULL)",
            )
        }
        assertTrue(db.hasColumn("photos", "cloudMediaId"))
        assertTrue(db.hasColumn("photos", "cloudSyncStatus"))
        assertTrue(db.hasColumn("scans", "cloudSyncStatus"))
        assertTrue(db.hasTable("media_sync_queue"))
        db.query("SELECT COUNT(*) FROM photos").use { c ->
            assertTrue(c.moveToFirst())
            assertEquals(1, c.getInt(0))
        }
        // Idempotent re-run of column adds must not throw.
        MIGRATION_25_26.migrate(db)
    }

    @Test
    @Throws(IOException::class)
    fun migrate27To28() {
        val db = migrateFixture(27, 28, arrayOf(MIGRATION_27_28)) {
            execSQL(MAINTENANCE_ARCHIVE_V27_DDL)
            execSQL(
                "INSERT INTO maintenance_archive (id, serviceDate, description, amount, createdAt) " +
                    "VALUES (1, '2026-01-01', 'oil', 50.0, 1)",
            )
        }
        assertTrue(db.hasColumn("maintenance_archive", "serviceName"))
        db.query("SELECT serviceName FROM maintenance_archive WHERE id = 1").use { c ->
            assertTrue(c.moveToFirst())
            assertEquals("", c.getString(0))
        }
        MIGRATION_27_28.migrate(db) // idempotent
    }

    @Test
    @Throws(IOException::class)
    fun migrate28To29() {
        // Full exported schema for v28 — create via MigrationTestHelper.
        helper.createDatabase(testDb, 28).apply { close() }
        val db = helper.runMigrationsAndValidate(testDb, 29, true, MIGRATION_28_29)
        assertTrue(db.hasTable("crowd_rates"))
        assertTrue(indexExists(db, "index_crowd_rates_fromState_reportedAtMillis"))
    }

    @Test
    @Throws(IOException::class)
    fun migrate29To30() {
        helper.createDatabase(testDb, 29).apply { close() }
        val db = helper.runMigrationsAndValidate(testDb, 30, true, MIGRATION_29_30)
        assertTrue(db.hasColumn("voice_rooms", "description"))
        assertTrue(db.hasColumn("voice_rooms", "moderatorId"))
    }

    @Test
    @Throws(IOException::class)
    fun migrate30To31() {
        helper.createDatabase(testDb, 30).apply { close() }
        val db = helper.runMigrationsAndValidate(testDb, 31, true, MIGRATION_30_31)
        assertTrue(db.hasTable("user_accounts"))
        assertTrue(db.hasTable("driver_professional_profiles"))
        assertTrue(db.hasTable("community_profiles"))
    }

    @Test
    @Throws(IOException::class)
    fun migrate31To32() {
        helper.createDatabase(testDb, 31).apply { close() }
        val db = helper.runMigrationsAndValidate(testDb, 32, true, MIGRATION_31_32)
        assertTrue(db.hasColumn("loads", "equipmentType"))
        assertTrue(db.hasColumn("crowd_rates", "equipmentType"))
    }

    @Test
    @Throws(IOException::class)
    fun migrate32To33() {
        helper.createDatabase(testDb, 32).apply { close() }
        val db = helper.runMigrationsAndValidate(testDb, 33, true, MIGRATION_32_33)
        assertTrue(!db.hasTable("community_profiles"))
        assertTrue(!db.hasTable("voice_rooms"))
        assertTrue(!db.hasTable("social_chats"))
        assertTrue(db.hasTable("driver_profile"))
        assertTrue(db.hasTable("crowd_rates"))
    }

    @Test
    @Throws(IOException::class)
    fun migrate33To34() {
        helper.createDatabase(testDb, 33).apply { close() }
        val db = helper.runMigrationsAndValidate(testDb, 34, true, MIGRATION_33_34)
        assertTrue(db.hasColumn("diesel", "discountPricePerGallon"))
    }

    @Test
    @Throws(IOException::class)
    fun migrate34To35() {
        helper.createDatabase(testDb, 34).apply { close() }
        val db = helper.runMigrationsAndValidate(testDb, 35, true, MIGRATION_34_35)
        assertTrue(db.hasColumn("scans", "category"))
    }

    @Test
    @Throws(IOException::class)
    fun migrate35To36() {
        helper.createDatabase(testDb, 35).apply { close() }
        val db = helper.runMigrationsAndValidate(testDb, 36, true, MIGRATION_35_36)
        assertTrue(db.hasColumn("loads", "disputeAmount"))
        assertTrue(db.hasColumn("loads", "disputeApplyToLoad"))
        assertTrue(db.hasColumn("loads", "disputeAmountApplied"))
    }

    @Test
    @Throws(IOException::class)
    fun migrate36To37() {
        helper.createDatabase(testDb, 36).apply { close() }
        val db = helper.runMigrationsAndValidate(testDb, 37, true, MIGRATION_36_37)
        assertTrue(db.hasTable("per_diem_day_overrides"))
    }

    @Test
    @Throws(IOException::class)
    fun migrate37To38() {
        helper.createDatabase(testDb, 37).apply { close() }
        val db = helper.runMigrationsAndValidate(testDb, 38, true, MIGRATION_37_38)
        assertTrue(db.hasTable("misc_expenses"))
    }

    @Test
    @Throws(IOException::class)
    fun migrate38To39() {
        helper.createDatabase(testDb, 38).apply { close() }
        val db = helper.runMigrationsAndValidate(testDb, 39, true, MIGRATION_38_39)
        assertTrue(db.hasColumn("paychecks", "sourceFilePath"))
    }

    @Test
    @Throws(IOException::class)
    fun migrate39To40() {
        helper.createDatabase(testDb, 39).apply { close() }
        val db = helper.runMigrationsAndValidate(testDb, 40, true, MIGRATION_39_40)
        assertTrue(db.hasColumn("misc_expenses", "receiptPhotoPath"))
    }

    @Test
    @Throws(IOException::class)
    fun migrate40To41() {
        helper.createDatabase(testDb, 40).apply { close() }
        val db = helper.runMigrationsAndValidate(testDb, 41, true, MIGRATION_40_41)
        db.query(
            "SELECT sql FROM sqlite_master WHERE type = 'index' " +
                "AND name = 'index_paychecks_weekNumber_year'",
        ).use { c ->
            assertTrue(c.moveToFirst())
            assertTrue(c.getString(0).uppercase().contains("UNIQUE"))
        }
    }

    @Test
    @Throws(IOException::class)
    fun migrate43To44_keepsMaintenanceRowsAndAddsRepeatInterval() {
        val db = helper.createDatabase(testDb, 43)
        db.execSQL(
            """
            INSERT INTO maintenance_tasks (
              title, startDate, reminderType, isCompleted, createdAt, updatedAt
            ) VALUES ('Oil change', '2026-01-01', 'DATE', 0, 1, 2)
            """.trimIndent(),
        )
        db.close()
        val migrated = helper.runMigrationsAndValidate(testDb, 44, true, MIGRATION_43_44)
        migrated.query("SELECT title, repeatIntervalDays FROM maintenance_tasks").use { c ->
            assertTrue(c.moveToFirst())
            assertEquals("Oil change", c.getString(0))
            assertTrue(c.isNull(1))
            assertEquals(1, c.count)
        }
    }

    @Test
    @Throws(IOException::class)
    fun migrate44To45_keepsLoadsAndAddsCancellationColumns() {
        val db = helper.createDatabase(testDb, 44)
        db.execSQL(
            """
            INSERT INTO loads (
              id, tripId, date, totalRate, totalMiles, pointA, pointB, puCount, delCount,
              weekNumber, year, rawMessage, parsedAt, updatedAt, route, firstPuCityState,
              lastDelCityState, durationDays, pace, stopCount, isDispute, disputeCompleted,
              disputeApplyToLoad, disputeAmountApplied, deadheadMiles
            ) VALUES (
              'load-1', 'T-1', '2026-01-01', 441893, 900.0, 'A', 'B', 1, 1,
              1, 2026, '', 1, 2, '', '', '', 1.0, 0, 2, 0, 0, 0, 0, 55.0
            )
            """.trimIndent(),
        )
        db.close()
        val migrated = helper.runMigrationsAndValidate(testDb, 45, true, MIGRATION_44_45)
        migrated.query(
            "SELECT totalRate, totalMiles, deadheadMiles, isCancelled, cancelledAt, originalRate, originalMiles FROM loads",
        ).use { c ->
            assertTrue(c.moveToFirst())
            assertEquals(441893L, c.getLong(0))
            assertEquals(900.0, c.getDouble(1), 0.001)
            assertEquals(55.0, c.getDouble(2), 0.001)
            assertEquals(0, c.getInt(3))
            assertTrue(c.isNull(4))
            assertTrue(c.isNull(5))
            assertTrue(c.isNull(6))
            assertEquals(1, c.count)
        }
    }

    @Test
    @Throws(IOException::class)
    fun migrate45To46_addsVisitPhotosAndKeepsVisits() {
        val db = helper.createDatabase(testDb, 45)
        db.execSQL(
            "INSERT INTO maintenance_archive (serviceName, serviceDate, description, amount, photoPath, ocrText, createdAt) " +
                "VALUES ('Shop', '2026-11-01', 'Oil change', 25050, '/files/receipts/r1.jpg', NULL, 1700000000000)",
        )
        db.close()
        val migrated = helper.runMigrationsAndValidate(testDb, 46, true, MIGRATION_45_46)
        migrated.query("SELECT amount, photoPath FROM maintenance_archive").use { c ->
            assertTrue(c.moveToFirst())
            assertEquals(25050L, c.getLong(0))
            assertEquals("/files/receipts/r1.jpg", c.getString(1))
            assertEquals(1, c.count)
        }
        migrated.query("SELECT COUNT(*) FROM maintenance_photos").use { c ->
            assertTrue(c.moveToFirst())
            assertEquals(0, c.getInt(0))
        }
    }

    @Test
    @Throws(IOException::class)
    fun migrate46To47_addsVisitOdometerCategoryAndCalibration() {
        val db = helper.createDatabase(testDb, 46)
        db.execSQL(
            "INSERT INTO maintenance_archive (serviceName, serviceDate, description, amount, photoPath, ocrText, createdAt) " +
                "VALUES ('Shop', '2026-11-01', 'Oil change', 25050, NULL, NULL, 1700000000000)",
        )
        db.close()
        val migrated = helper.runMigrationsAndValidate(testDb, 47, true, MIGRATION_46_47)
        migrated.query("SELECT amount, odometer, category FROM maintenance_archive").use { c ->
            assertTrue(c.moveToFirst())
            assertEquals(25050L, c.getLong(0))
            assertTrue(c.isNull(1))
            assertEquals("other", c.getString(2))
        }
        migrated.query("SELECT COUNT(*) FROM odometer_calibration").use { c ->
            assertTrue(c.moveToFirst())
            assertEquals(0, c.getInt(0))
        }
    }

    @Test
    @Throws(IOException::class)
    fun migrate47To48_paycheckDetailsBackfillDepositDateAndAllowSecondPaycheck() {
        val db = helper.createDatabase(testDb, 47)
        db.execSQL(
            "INSERT INTO paychecks (weekNumber, year, weekLabel, weekStartDate, weekEndDate, driverName, grossAmount, " +
                "netAmount, rawExtractedText, sourceFileName, addedAt, sourceFilePath) " +
                "VALUES (49, 2026, 'W49', '2026-11-29', '2026-12-05', NULL, 350000, 210000, '', NULL, 1765000000000, NULL)",
        )
        db.close()
        val migrated = helper.runMigrationsAndValidate(testDb, 48, true, MIGRATION_47_48)
        migrated.query("SELECT depositDate, company, deductions, miles, settlementDate FROM paychecks").use { c ->
            assertTrue(c.moveToFirst())
            assertEquals(1765000000000L, c.getLong(0))
            assertTrue(c.isNull(1))
            assertTrue(c.isNull(2))
            assertTrue(c.isNull(3))
            assertTrue(c.isNull(4))
        }
        // The week index is no longer unique: a second paycheck for the same week fits.
        migrated.execSQL(
            "INSERT INTO paychecks (weekNumber, year, weekLabel, weekStartDate, weekEndDate, netAmount, rawExtractedText, " +
                "addedAt, depositDate) VALUES (49, 2026, 'W49', '2026-11-29', '2026-12-05', 50000, '', 1765000000001, 1765000000001)",
        )
        migrated.execSQL("INSERT INTO paycheck_off_duty_weeks (weekStartDate, addedAt) VALUES ('2026-11-22', 1)")
        migrated.query("SELECT COUNT(*) FROM paychecks WHERE weekNumber = 49").use { c ->
            assertTrue(c.moveToFirst())
            assertEquals(2, c.getInt(0))
        }
    }

    @Test
    @Throws(IOException::class)
    fun migrate48To49_dieselFillDateAndExpenseFields() {
        val db = helper.createDatabase(testDb, 48)
        db.execSQL(
            "INSERT INTO diesel (weekNumber, year, weekLabel, weekStartDate, weekEndDate, totalAmount, gallons, " +
                "rawExtractedText, addedAt) VALUES (49, 2026, 'W49', '2026-11-29', '2026-12-05', 35000, 80.0, '', 1765000000000)",
        )
        db.execSQL(
            "INSERT INTO misc_expenses (amount, description, date, receiptPhotoPath, createdAt, updatedAt) " +
                "VALUES (4250, 'Scale', '2026-12-01', '/data/receipts/a.jpg', 1, 1)",
        )
        db.close()
        val migrated = helper.runMigrationsAndValidate(testDb, 49, true, MIGRATION_48_49)
        migrated.query("SELECT fillDate FROM diesel").use { c ->
            assertTrue(c.moveToFirst())
            assertEquals(10, c.getString(0).length)
        }
        migrated.query("SELECT category, reimbStatus, loadId, receiptFileName FROM misc_expenses").use { c ->
            assertTrue(c.moveToFirst())
            assertEquals("other", c.getString(0))
            assertEquals("none", c.getString(1))
            assertTrue(c.isNull(2))
            assertEquals("a.jpg", c.getString(3))
        }
    }

    @Test
    @Throws(IOException::class)
    fun migrate49To50_taxProfileAndPayments() {
        val db = helper.createDatabase(testDb, 49)
        db.execSQL(
            "INSERT INTO misc_expenses (amount, description, date, createdAt, updatedAt) VALUES (4250, 'Scale', '2026-12-01', 1, 1)",
        )
        db.close()
        val migrated = helper.runMigrationsAndValidate(testDb, 50, true, MIGRATION_49_50)
        migrated.execSQL("INSERT INTO tax_profile (id) VALUES (1)")
        migrated.query("SELECT filingStatus, quarterlyMode, priorYearTaxCentsByYear, driverType FROM tax_profile").use { c ->
            assertTrue(c.moveToFirst())
            assertEquals("single", c.getString(0))
            assertEquals("actual_ytd", c.getString(1))
            assertEquals("{}", c.getString(2))
            assertTrue(c.isNull(3))
        }
        migrated.execSQL(
            "INSERT INTO tax_payments (id, taxYear, quarter, amountCents, paidDate) VALUES ('p1', 2026, 1, 120000, '2026-04-14')",
        )
        migrated.query("SELECT COUNT(*) FROM misc_expenses").use { c ->
            assertTrue(c.moveToFirst())
            assertEquals(1, c.getInt(0))
        }
    }

    @Test
    @Throws(IOException::class)
    fun migrate50To51_camscanLinkColumns() {
        val db = helper.createDatabase(testDb, 50)
        db.execSQL(
            "INSERT INTO diesel (weekNumber, year, weekLabel, weekStartDate, weekEndDate, totalAmount, gallons, " +
                "rawExtractedText, sourceFileName, addedAt, fillDate) " +
                "VALUES (49, 2026, 'W49', '2026-11-29', '2026-12-05', 35000, 80.0, '', 'receipt.jpg', 1765000000000, '2026-12-01')",
        )
        db.execSQL(
            "INSERT INTO scans (id, fileName, filePath, timestamp, fileSizeBytes, pageCount, ocrText, category, " +
                "cloudSyncStatus, cloudUpdatedAt) VALUES ('s1', 'a.pdf', '/p/a.pdf', 1, 2, 1, '', 'OTHER', 'LOCAL', 0)",
        )
        db.close()
        val migrated = helper.runMigrationsAndValidate(testDb, 51, true, MIGRATION_50_51)
        migrated.query("SELECT totalAmount, receiptFileName, printedTotalCents, printedPricePerGallonMills FROM diesel").use { c ->
            assertTrue(c.moveToFirst())
            assertEquals(35000L, c.getLong(0))
            assertEquals("receipt.jpg", c.getString(1))
            assertTrue(c.isNull(2))
            assertTrue(c.isNull(3))
        }
        migrated.query("SELECT category, linkedEntityType, linkedEntityId FROM scans").use { c ->
            assertTrue(c.moveToFirst())
            assertEquals("OTHER", c.getString(0))
            assertTrue(c.isNull(1))
            assertTrue(c.isNull(2))
        }
    }

    /** Every exported schema from 28 up to the current one is reached by the registered chain. */
    @Test
    @Throws(IOException::class)
    fun migrateChain28ToCurrent_matchesTheExportedSchema() {
        helper.createDatabase(testDb, 28).close()
        helper.runMigrationsAndValidate(
            testDb,
            51,
            true,
            *ALL_ROOM_MIGRATIONS.filter { it.startVersion >= 28 }.toTypedArray(),
        ).close()
    }

    @Test
    @Throws(IOException::class)
    fun migrate42To43_convertsMoneyToCents() {
        val db = helper.createDatabase(testDb, 42)
        db.execSQL(
            """
            INSERT INTO loads (
              id, tripId, date, totalRate, totalMiles, pointA, pointB,
              puCount, delCount, weekNumber, year, rawMessage, parsedAt, updatedAt,
              route, firstPuCityState, lastDelCityState, durationDays, pace, stopCount,
              isDispute, disputeCompleted, disputeAmount, disputeApplyToLoad, disputeAmountApplied,
              deadheadMiles
            ) VALUES (
              'id-1', 'T-MONEY', '2026-10-11', 12.34, 100.0, 'A', 'B',
              1, 1, 41, 2026, 'raw', 1, 1,
              '', '', '', 1.0, 12.34, 0,
              0, 0, 0.10, 0, 0,
              0.0
            )
            """.trimIndent(),
        )
        db.execSQL(
            """
            INSERT INTO diesel (
              weekNumber, year, weekLabel, weekStartDate, weekEndDate,
              totalAmount, gallons, pricePerGallon, discountPricePerGallon,
              rawExtractedText, addedAt
            ) VALUES (
              41, 2026, 'w', '2026-10-11', '2026-10-17',
              3513.73, 100.0, 6.799, 5.907,
              'raw', 1
            )
            """.trimIndent(),
        )
        db.close()
        val migrated = helper.runMigrationsAndValidate(testDb, 43, true, MIGRATION_42_43)
        migrated.query("SELECT totalRate, pace, disputeAmount FROM loads WHERE id = 'id-1'").use { cursor ->
            assertTrue(cursor.moveToFirst())
            assertEquals(1234, cursor.getInt(0))
            assertEquals(1234, cursor.getInt(1))
            assertEquals(10, cursor.getInt(2))
        }
        migrated.query("SELECT totalAmount, pricePerGallon, discountPricePerGallon FROM diesel").use { cursor ->
            assertTrue(cursor.moveToFirst())
            assertEquals(351373, cursor.getInt(0))
            assertEquals(6799, cursor.getInt(1))
            assertEquals(5907, cursor.getInt(2))
        }
    }

    /**
     * Builds a named DB at [startVersion] without an exported schema JSON
     * (historical schemas below 28 are not committed) and applies [migrations]
     * up to [endVersion].
     */
    private fun migrateFixture(
        startVersion: Int,
        endVersion: Int,
        migrations: Array<out Migration>,
        setup: SupportSQLiteDatabase.() -> Unit,
    ): SupportSQLiteDatabase {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        context.deleteDatabase(testDb)
        val config = SupportSQLiteOpenHelper.Configuration.builder(context)
            .name(testDb)
            .callback(
                object : SupportSQLiteOpenHelper.Callback(startVersion) {
                    override fun onCreate(db: SupportSQLiteDatabase) {
                        db.setup()
                    }

                    override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
                },
            )
            .build()
        val db = FrameworkSQLiteOpenHelperFactory().create(config).writableDatabase
        var version = startVersion
        for (migration in migrations.sortedBy { it.startVersion }) {
            if (migration.startVersion == version && migration.endVersion <= endVersion) {
                migration.migrate(db)
                version = migration.endVersion
                db.version = version
            }
        }
        assertEquals(
            "fixture migrations stopped at $version, expected $endVersion",
            endVersion,
            version,
        )
        return db
    }

    private fun indexExists(db: SupportSQLiteDatabase, name: String): Boolean {
        db.query(
            "SELECT 1 FROM sqlite_master WHERE type = 'index' AND name = ? LIMIT 1",
            arrayOf(name),
        ).use { return it.moveToFirst() }
    }

    private fun assertTableInfoHas(db: SupportSQLiteDatabase, table: String, column: String) {
        db.query("PRAGMA table_info(`$table`)").use { cursor ->
            val nameIndex = cursor.getColumnIndex("name")
            var found = false
            while (cursor.moveToNext()) {
                if (cursor.getString(nameIndex) == column) {
                    found = true
                    break
                }
            }
            assertTrue("PRAGMA table_info($table) missing $column", found)
        }
    }

    companion object {
        private val V6_LOADS_DDL = """
            CREATE TABLE IF NOT EXISTS loads (
                id TEXT NOT NULL PRIMARY KEY,
                tripId TEXT NOT NULL,
                date TEXT NOT NULL,
                totalRate REAL NOT NULL,
                totalMiles REAL NOT NULL,
                pointA TEXT NOT NULL,
                pointB TEXT NOT NULL,
                puCount INTEGER NOT NULL,
                delCount INTEGER NOT NULL,
                weekNumber INTEGER NOT NULL,
                year INTEGER NOT NULL,
                rawMessage TEXT NOT NULL,
                parsedAt INTEGER NOT NULL,
                updatedAt INTEGER NOT NULL
            )
        """.trimIndent()

        private val DIESEL_DDL = """
            CREATE TABLE IF NOT EXISTS diesel (
                id TEXT NOT NULL PRIMARY KEY,
                date TEXT NOT NULL,
                gallons REAL NOT NULL,
                pricePerGallon REAL NOT NULL,
                total REAL NOT NULL,
                location TEXT NOT NULL,
                weekNumber INTEGER NOT NULL,
                year INTEGER NOT NULL,
                addedAt INTEGER NOT NULL
            )
        """.trimIndent()

        private val PAYCHECKS_DDL = """
            CREATE TABLE IF NOT EXISTS paychecks (
                id TEXT NOT NULL PRIMARY KEY,
                date TEXT NOT NULL,
                amount REAL NOT NULL,
                note TEXT NOT NULL,
                weekNumber INTEGER NOT NULL,
                year INTEGER NOT NULL,
                addedAt INTEGER NOT NULL
            )
        """.trimIndent()

        private val PHOTOS_V25_DDL = """
            CREATE TABLE IF NOT EXISTS photos (
                id TEXT NOT NULL PRIMARY KEY,
                fileName TEXT NOT NULL,
                filePath TEXT NOT NULL,
                createdAt INTEGER NOT NULL,
                loadId TEXT,
                tripId TEXT,
                loadDate TEXT
            )
        """.trimIndent()

        private val SCANS_V25_DDL = """
            CREATE TABLE IF NOT EXISTS scans (
                id TEXT NOT NULL PRIMARY KEY,
                fileName TEXT NOT NULL,
                filePath TEXT NOT NULL,
                createdAt INTEGER NOT NULL,
                loadId TEXT,
                tripId TEXT,
                loadDate TEXT
            )
        """.trimIndent()

        private val MAINTENANCE_ARCHIVE_V27_DDL = """
            CREATE TABLE IF NOT EXISTS maintenance_archive (
                id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                serviceDate TEXT NOT NULL,
                description TEXT NOT NULL,
                amount REAL NOT NULL,
                photoPath TEXT,
                ocrText TEXT,
                createdAt INTEGER NOT NULL
            )
        """.trimIndent()
    }
}
