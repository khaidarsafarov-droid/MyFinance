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
                documentName = null,
            ),
        )
    }

    @Test
    fun documentSaveTurnsOnWhenFilePicked() {
        assertTrue(
            addLoadSaveEnabled(
                mode = AddLoadInputMode.DOCUMENT,
                isSaving = false,
                isExtractingDocument = false,
                rawText = "",
                documentName = "rate-con.pdf",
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
                documentName = "rate-con.pdf",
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
                documentName = null,
            ),
        )
        assertTrue(
            addLoadSaveEnabled(
                mode = AddLoadInputMode.PASTE,
                isSaving = false,
                isExtractingDocument = false,
                rawText = "RATE 1200",
                documentName = null,
            ),
        )
    }
}
