package com.truckerload.share

import androidx.test.core.app.ApplicationProvider
import com.truckerload.domain.share.ShareImportDestination
import com.truckerload.domain.share.SharedFileFormat
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
class ShareOnceStoreTest {

    @Test
    fun aFinishedDeliveryIsNotImportedAgainAndTheHandoffIsTakenOnce() {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        val store = ShareOnceStore(context)
        val file = ShareKeptFile(
            path = "/cache/fuel.xlsx",
            displayName = "fuel.xlsx",
            mime = "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
            format = SharedFileFormat.XLSX,
            text = "diesel",
        )
        assertFalse(store.isDone("share-1"))
        store.saveHandoff(ShareImportDestination.DIESEL_SPREADSHEET, listOf(file))
        val taken = store.takeHandoff(ShareImportDestination.DIESEL_SPREADSHEET)
        assertEquals("fuel.xlsx", taken?.single()?.displayName)
        assertNull(store.takeHandoff(ShareImportDestination.DIESEL_SPREADSHEET))
        store.markDone("share-1")
        assertTrue(store.isDone("share-1"))
        store.savePicker("share-2", listOf(file), null)
        assertEquals("fuel.xlsx", store.picker("share-2")?.first?.single()?.displayName)
        store.markDone("share-2")
        assertNull(store.picker("share-2"))
        store.savePicker("share-3", listOf(file), null)
        store.clearPicker()
        assertNull(store.picker("share-3"))
        assertFalse(store.isDone("share-3"))
    }
}
