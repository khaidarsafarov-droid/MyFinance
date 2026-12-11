package com.truckerload.data.local

import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/** 49 → 50: new `tax_profile` and `tax_payments` tables with their defaults; idempotent. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class Migration49To50Test {

    @Test
    fun createsTablesWithDefaults_andRunsTwice() {
        open("migration-49-50").writableDatabase.use { db ->
            migrate49To50(db)
            migrate49To50(db)
            db.execSQL("INSERT INTO tax_profile (id) VALUES (1)")
            db.query("SELECT filingStatus, quarterlyMode, priorYearTaxCentsByYear, priorYearHighAgiByYear FROM tax_profile").use { c ->
                assertTrue(c.moveToFirst())
                assertEquals("single", c.getString(0))
                assertEquals("actual_ytd", c.getString(1))
                assertEquals("{}", c.getString(2))
                assertEquals("{}", c.getString(3))
            }
            db.execSQL("INSERT INTO tax_payments (id, taxYear, quarter, amountCents, paidDate) VALUES ('a', 2026, 2, 5, '2026-06-15')")
            db.query("SELECT confirmationNote FROM tax_payments").use { c ->
                assertTrue(c.moveToFirst())
                assertEquals("", c.getString(0))
            }
            db.query("SELECT name FROM sqlite_master WHERE type = 'index' AND name = 'index_tax_payments_taxYear'").use { c ->
                assertTrue(c.moveToFirst())
            }
        }
    }

    private fun open(name: String): SupportSQLiteOpenHelper {
        val context = RuntimeEnvironment.getApplication()
        context.deleteDatabase(name)
        val config = SupportSQLiteOpenHelper.Configuration.builder(context)
            .name(name)
            .callback(object : SupportSQLiteOpenHelper.Callback(49) {
                override fun onCreate(db: SupportSQLiteDatabase) = Unit
                override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
            })
            .build()
        return FrameworkSQLiteOpenHelperFactory().create(config)
    }
}
