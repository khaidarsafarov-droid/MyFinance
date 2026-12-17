package com.truckerload.data.premium

import org.junit.Assert.assertEquals
import org.junit.Test

class PremiumRestoreResultTest {

    @Test
    fun playAnswerMapsToDriverMessage() {
        assertEquals(PremiumRestoreResult.ACTIVE, PremiumRestoreResult.from(true))
        assertEquals(PremiumRestoreResult.NOT_FOUND, PremiumRestoreResult.from(false))
        assertEquals(PremiumRestoreResult.OFFLINE, PremiumRestoreResult.from(null))
    }
}
