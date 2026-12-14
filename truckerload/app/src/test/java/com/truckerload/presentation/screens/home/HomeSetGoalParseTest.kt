package com.truckerload.presentation.screens.home

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class HomeSetGoalParseTest {
    @Test
    fun parsesPositiveAmounts() {
        assertEquals(3500.0, parseSetGoalAmount("3500")!!, 0.001)
        assertEquals(2500.5, parseSetGoalAmount(" 2500,5 ")!!, 0.001)
        assertEquals(1200.0, parseSetGoalAmount("$1200")!!, 0.001)
    }

    @Test
    fun rejectsEmptyZeroAndNegative() {
        assertNull(parseSetGoalAmount(""))
        assertNull(parseSetGoalAmount("abc"))
        assertNull(parseSetGoalAmount("0"))
        assertNull(parseSetGoalAmount("-10"))
    }
}
