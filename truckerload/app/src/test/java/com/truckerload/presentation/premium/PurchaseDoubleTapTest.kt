package com.truckerload.presentation.premium

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class PurchaseDoubleTapTest {

    @Test
    fun startPurchaseReturnsImmediatelyWhenAlreadyBuying() {
        val source = listOf(
            File("src/main/java/com/truckerload/presentation/premium/PaywallScreen.kt"),
            File("app/src/main/java/com/truckerload/presentation/premium/PaywallScreen.kt"),
        ).firstOrNull(File::isFile)?.readText() ?: error("missing PaywallScreen.kt")
        val start = source.indexOf("fun startPurchase()")
        assertTrue(start >= 0)
        val body = source.substring(start, start + 180)
        assertTrue(body.contains("if (buying) return"))
    }
}
