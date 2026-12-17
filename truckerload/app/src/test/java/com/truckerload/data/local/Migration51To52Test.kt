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

/** 51 → 52: booking columns on loads. Rows keep every value, new columns start null, the step can run twice. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class Migration51To52Test {

    @Test
    fun addsNullableBookingColumns_keepsRows() {
        open().writableDatabase.use { db ->
            db.execSQL("CREATE TABLE loads (id TEXT NOT NULL PRIMARY KEY, tripId TEXT NOT NULL)")
            db.execSQL("INSERT INTO loads (id, tripId) VALUES ('l1', 'T-1')")

            migrate51To52(db)
            migrate51To52(db)

            db.query("SELECT tripId, broker, pickupWindow, deliveryWindow FROM loads").use { c ->
                assertTrue(c.moveToFirst())
                assertEquals("T-1", c.getString(0))
                assertTrue(c.isNull(1))
                assertTrue(c.isNull(2))
                assertTrue(c.isNull(3))
            }
        }
    }

    private fun open(): SupportSQLiteOpenHelper {
        val context = RuntimeEnvironment.getApplication()
        context.deleteDatabase(NAME)
        val callback = object : SupportSQLiteOpenHelper.Callback(1) {
            override fun onCreate(db: SupportSQLiteDatabase) = Unit

            override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
        }
        val config = SupportSQLiteOpenHelper.Configuration.builder(context).name(NAME).callback(callback).build()
        return FrameworkSQLiteOpenHelperFactory().create(config)
    }

    private companion object {
        const val NAME = "migration-51-52"
    }
}
