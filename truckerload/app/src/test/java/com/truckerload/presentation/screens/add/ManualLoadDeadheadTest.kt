package com.truckerload.presentation.screens.add

import org.junit.Assert.assertEquals
import org.junit.Test

class ManualLoadDeadheadTest {
    @Test
    fun parsesTypedDeadhead() {
        assertEquals(120.5, ManualLoadFields(deadhead = "120.5").parsedDeadhead(), 0.001)
    }

    @Test
    fun blankOrInvalidDeadheadIsZero() {
        assertEquals(0.0, ManualLoadFields().parsedDeadhead(), 0.0)
        assertEquals(0.0, ManualLoadFields(deadhead = "abc").parsedDeadhead(), 0.0)
    }
}
