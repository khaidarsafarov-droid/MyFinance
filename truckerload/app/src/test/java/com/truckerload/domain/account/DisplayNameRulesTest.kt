package com.truckerload.domain.account

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DisplayNameRulesTest {
    @Test
    fun isPresent_acceptsGivenOrFamily() {
        assertFalse(DisplayNameRules.isPresent("", "  "))
        assertTrue(DisplayNameRules.isPresent("Ada", ""))
        assertTrue(DisplayNameRules.isPresent("", "Lovelace"))
        assertTrue(DisplayNameRules.isPresent(" Ada ", " Lovelace "))
    }
}
