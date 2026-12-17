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

/** 52 → 53: docTag on photos and scans. Rows keep every value, new column starts null, the step can run twice. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class Migration52To53Test {

    @Test
    fun addsNullableDocTag_keepsRows() {
        open().writableDatabase.use { db ->
            db.execSQL("CREATE TABLE photos (id TEXT NOT NULL PRIMARY KEY, fileName TEXT NOT NULL, loadId TEXT)")
            db.execSQL("INSERT INTO photos (id, fileName, loadId) VALUES ('p1', 'bol.jpg', 'l1')")
            db.execSQL("CREATE TABLE scans (id TEXT NOT NULL PRIMARY KEY, fileName TEXT NOT NULL, category TEXT NOT NULL)")
            db.execSQL("INSERT INTO scans (id, fileName, category) VALUES ('s1', 'rate.pdf', 'LOAD')")

            migrate52To53(db)
            migrate52To53(db)

            db.query("SELECT fileName, loadId, docTag FROM photos").use { c ->
                assertTrue(c.moveToFirst())
                assertEquals("bol.jpg", c.getString(0))
                assertEquals("l1", c.getString(1))
                assertTrue(c.isNull(2))
            }
            db.query("SELECT fileName, category, docTag FROM scans").use { c ->
                assertTrue(c.moveToFirst())
                assertEquals("rate.pdf", c.getString(0))
                assertEquals("LOAD", c.getString(1))
                assertTrue(c.isNull(2))
            }
            db.execSQL("UPDATE photos SET docTag = 'BOL' WHERE id = 'p1'")
            db.query("SELECT docTag FROM photos").use { c ->
                assertTrue(c.moveToFirst())
                assertEquals("BOL", c.getString(0))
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
        const val NAME = "migration-52-53"
    }
}
