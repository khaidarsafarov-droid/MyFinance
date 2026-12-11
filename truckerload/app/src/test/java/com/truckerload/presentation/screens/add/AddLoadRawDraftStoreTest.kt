package com.truckerload.presentation.screens.add

import androidx.lifecycle.SavedStateHandle
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.file.Files

class AddLoadRawDraftStoreTest {

    @Test
    fun fileKeepsTheDraftAndTheHandleKeepsTwelveKilobytes() {
        val full = "я".repeat(20_000)
        val preview = AddLoadRawDraftStore.preview(full)
        assertTrue(preview.encodeToByteArray().size <= AddLoadRawDraftStore.PREVIEW_MAX_BYTES)
        assertTrue(preview.length < full.length)
        val dir = Files.createTempDirectory("add-load-draft").toFile()
        val handle = SavedStateHandle()
        val store = AddLoadRawDraftStore(dir, handle)
        val generation = store.stage(full)
        store.writeIfCurrent(generation, full)
        assertEquals(preview, handle.get<String>(AddLoadRawDraftStore.KEY_RAW))
        assertEquals(full, store.restore())
    }

    @Test
    fun previewDoesNotSplitAMultibyteCharacter() {
        val full = "ab€".repeat(10_000)
        val preview = AddLoadRawDraftStore.preview(full)
        assertTrue(preview.encodeToByteArray().size <= AddLoadRawDraftStore.PREVIEW_MAX_BYTES)
        assertFalse(preview.contains('\uFFFD'))
    }

    @Test
    fun clearRemovesTheHandleAndTheFile() {
        val dir = Files.createTempDirectory("add-load-clear").toFile()
        val handle = SavedStateHandle()
        val store = AddLoadRawDraftStore(dir, handle)
        val generation = store.stage("Trip ID: T-1")
        store.writeIfCurrent(generation, "Trip ID: T-1")
        store.clear()
        assertEquals("", handle.get<String>(AddLoadRawDraftStore.KEY_RAW))
        assertEquals("", store.restore())
    }

    @Test
    fun signatureTokenStaysShortForALongPaste() {
        val text = "x".repeat(5_000)
        val token = AddLoadRawDraftStore.signatureToken(text)
        assertTrue(token.length < 32)
        assertEquals("hello", AddLoadRawDraftStore.signatureToken("hello"))
        assertNull(AddLoadInputPrep.cleanOrNull("\u0000".repeat(80)))
    }
}
