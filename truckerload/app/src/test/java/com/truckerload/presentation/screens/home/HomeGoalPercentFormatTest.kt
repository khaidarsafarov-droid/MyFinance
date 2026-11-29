package com.truckerload.presentation.screens.home

import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Locale

class HomeGoalPercentFormatTest {

    @Test
    fun frenchZeroPercent_keepsDigitAndPercentSign() {
        val text = formatGoalPercent(0f, Locale.FRANCE)
        assertTrue(text, text.contains("0"))
        assertTrue(text, text.contains("%"))
        // French typography uses a space (or narrow no-break space) before %
        assertTrue(text, text != "0%")
    }

    @Test
    fun usZeroPercent_isSimpleZeroPercent() {
        val text = formatGoalPercent(0f, Locale.US)
        assertTrue(text, text.replace("\u00a0", "") == "0%")
    }
}
