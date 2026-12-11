package com.truckerload.presentation.screens.add

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AddLoadHistoryTipTest {
    @Test
    fun showsOnEmptyPasteOnly() {
        assertTrue(shouldShowAddLoadHistoryTip(AddLoadInputMode.PASTE, "", false))
        assertFalse(shouldShowAddLoadHistoryTip(AddLoadInputMode.DOCUMENT, "", false))
    }

    @Test
    fun hidesWhenTypingOrExtractingOrOnManual() {
        assertFalse(shouldShowAddLoadHistoryTip(AddLoadInputMode.PASTE, "Trip ID: T-1", false))
        assertFalse(shouldShowAddLoadHistoryTip(AddLoadInputMode.DOCUMENT, "", true))
        assertFalse(shouldShowAddLoadHistoryTip(AddLoadInputMode.MANUAL, "", false))
    }
}
