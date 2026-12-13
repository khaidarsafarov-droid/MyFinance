package com.truckerload.presentation.components

import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import org.junit.Assert.assertEquals
import org.junit.Test

/** Number and decimal keyboards must offer Done, or the driver cannot close them (Goal broker-offer field). */
class FormImeTest {

    @Test
    fun doneFlagGivesTheDoneKeyAndKeepsTheKeyboardType() {
        val options = formKeyboard(KeyboardType.Decimal, done = true)
        assertEquals(ImeAction.Done, options.imeAction)
        assertEquals(KeyboardType.Decimal, options.keyboardType)
    }

    @Test
    fun withoutTheDoneFlagTheKeyMovesToTheNextField() {
        assertEquals(ImeAction.Next, formKeyboard(KeyboardType.Number).imeAction)
    }
}
