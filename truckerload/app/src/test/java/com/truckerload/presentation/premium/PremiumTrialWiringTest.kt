package com.truckerload.presentation.premium

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** Premium is the store subscription. The on-device 14-day trial is not wired. */
class PremiumTrialWiringTest {

    @Test
    fun dataScreens_stayBehindTheStoreSubscription() {
        val nav = readMain("presentation/navigation/ToolsNavGraph.kt")
        listOf("ANALYTICS", "MAP", "TAX").forEach { feature ->
            val gate = "PremiumGate(PremiumFeature.$feature, onBack = { navController.popBackStack() }, "
            assertTrue(feature, nav.contains(gate + "blurTeaser = true)"))
        }
    }

    @Test
    fun onDeviceTrial_isNotShownOrGranted() {
        val graph = readMain("presentation/navigation/NavGraph.kt")
        assertFalse(graph.contains("TrialTouchHost"))
        assertFalse(graph.contains("PremiumFirstRunOffer"))
        listOf(
            "presentation/premium/TrialTouchHost.kt",
            "presentation/premium/TrialTouchSheet.kt",
            "domain/premium/PremiumTrialPolicy.kt",
            "data/premium/PremiumTrialStore.kt",
            "data/premium/TrialBlockStore.kt",
        ).forEach { relative ->
            assertFalse(relative, mainFile(relative).exists())
        }
        val access = readMain("data/premium/PremiumAccess.kt")
        assertFalse(access.contains("PremiumTrialStore"))
        assertFalse(access.contains("trialDaysLeft"))
        assertFalse(access.contains("TrialBlockStore"))
        val policy = readMain("domain/premium/PremiumPolicy.kt")
        assertFalse(policy.contains("trialDaysLeft"))
        assertTrue(policy.contains("unlocked = subscribed"))
        val applier = readMain("data/backup/BackupPrefsApplier.kt")
        assertFalse(applier.contains("PremiumTrialStore"))
        assertFalse(applier.contains("restoreTrialStart"))
        val snapshot = readMain("data/backup/BackupSnapshotBuilder.kt")
        assertFalse(snapshot.contains("PremiumTrialStore"))
    }

    private fun readMain(relativePath: String): String = mainFile(relativePath).readText()

    private fun mainFile(relativePath: String): File {
        val candidates = listOf(
            File("src/main/java/com/truckerload/$relativePath"),
            File("app/src/main/java/com/truckerload/$relativePath"),
        )
        return candidates.firstOrNull { it.exists() } ?: candidates.last()
    }
}
