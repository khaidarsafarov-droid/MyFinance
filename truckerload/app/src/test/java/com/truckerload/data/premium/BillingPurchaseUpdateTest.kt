package com.truckerload.data.premium

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** The purchase listener must not treat a partial Play callback as the whole entitlement. */
class BillingPurchaseUpdateTest {

    @Test
    fun okUpdateRefreshesPurchasesInsteadOfSavingTheCallbackList() {
        val source = readBillingManager()
        val start = source.indexOf("private fun onPurchasesUpdated")
        val end = source.indexOf("private suspend fun applyPurchases")
        assertTrue(start >= 0 && end > start)
        val listener = source.substring(start, end)
        assertTrue(listener.contains("scope.launch { refresh() }"))
        assertFalse(listener.contains("cache.save"))
        assertFalse(listener.contains("applyPurchases(purchases"))
    }

    private fun readBillingManager(): String {
        val candidates = listOf(
            File("src/main/java/com/truckerload/data/premium/BillingManager.kt"),
            File("app/src/main/java/com/truckerload/data/premium/BillingManager.kt"),
        )
        return candidates.firstOrNull(File::isFile)?.readText()
            ?: error("missing BillingManager.kt")
    }
}
