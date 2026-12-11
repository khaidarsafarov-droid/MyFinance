package com.truckerload.presentation.screens.privacy

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class PrivacyPolicyLinkTest {

    @Test
    fun privacyScreenOpensTheSamePolicyUrlAsThePaywall() {
        val screen = read("presentation/screens/privacy/PrivacySettingsScreen.kt")
        val paywall = read("presentation/premium/PaywallFeatureList.kt")
        assertTrue(screen.contains("PRIVACY_URL"))
        assertTrue(screen.contains("R.string.paywall_privacy_link"))
        assertTrue(paywall.contains("internal const val PRIVACY_URL"))
        assertTrue(paywall.contains("https://khaidarsafarov-droid.github.io/MyFinance/privacy/"))
    }

    private fun read(relativePath: String): String {
        val candidates = listOf(
            File("src/main/java/com/truckerload/$relativePath"),
            File("app/src/main/java/com/truckerload/$relativePath"),
        )
        return candidates.firstOrNull(File::isFile)?.readText()
            ?: error("missing $relativePath")
    }
}
