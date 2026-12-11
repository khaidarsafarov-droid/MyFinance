package com.truckerload.presentation.screens.add

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AddLoadSaveEnabledTest {
    @Test
    fun documentSaveStaysOffWithoutFileOrText() {
        assertFalse(
            addLoadSaveEnabled(
                mode = AddLoadInputMode.DOCUMENT,
                isSaving = false,
                isExtractingDocument = false,
                rawText = "",
            ),
        )
    }

    @Test
    fun documentSaveStaysOffWhenPickedFileWasUnreadable() {
        assertFalse(
            addLoadSaveEnabled(
                mode = AddLoadInputMode.DOCUMENT,
                isSaving = false,
                isExtractingDocument = false,
                rawText = "",
            ),
        )
    }

    @Test
    fun documentSaveTurnsOnOnceTextWasRecognized() {
        assertTrue(
            addLoadSaveEnabled(
                mode = AddLoadInputMode.DOCUMENT,
                isSaving = false,
                isExtractingDocument = false,
                rawText = "Rate 1000 Dallas, TX",
            ),
        )
    }

    @Test
    fun documentSaveStaysOffWhileExtracting() {
        assertFalse(
            addLoadSaveEnabled(
                mode = AddLoadInputMode.DOCUMENT,
                isSaving = false,
                isExtractingDocument = true,
                rawText = "rate 1000",
            ),
        )
    }

    @Test
    fun pasteRequiresText() {
        assertFalse(
            addLoadSaveEnabled(
                mode = AddLoadInputMode.PASTE,
                isSaving = false,
                isExtractingDocument = false,
                rawText = "  ",
            ),
        )
        assertTrue(
            addLoadSaveEnabled(
                mode = AddLoadInputMode.PASTE,
                isSaving = false,
                isExtractingDocument = false,
                rawText = "RATE 1200",
            ),
        )
    }
}
