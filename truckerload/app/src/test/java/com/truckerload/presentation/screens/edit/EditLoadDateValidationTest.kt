package com.truckerload.presentation.screens.edit

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class EditLoadDateValidationTest {

    @Test
    fun isoDayAndBlank_areAccepted() {
        assertTrue(EditLoadForm.loadDateOk("2026-12-14"))
        assertTrue(EditLoadForm.loadDateOk(" 2026-12-14 "))
        assertTrue(EditLoadForm.loadDateOk(""))
    }

    @Test
    fun brokenDates_areRefused() {
        assertFalse(EditLoadForm.loadDateOk("12/14/2026"))
        assertFalse(EditLoadForm.loadDateOk("2026-15-99"))
        assertFalse(EditLoadForm.loadDateOk("2026-02-30"))
    }
}
