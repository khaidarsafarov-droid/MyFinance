package com.truckerload.presentation.premium

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** The reverse trial is wired where K S asked, and nothing sells through notifications. */
class PremiumTrialWiringTest {

    @Test
    fun dataScreens_becomeBlurredTeasersAfterTheTrial() {
        val nav = readMain("presentation/navigation/ToolsNavGraph.kt")
        listOf("ANALYTICS", "MAP", "TAX").forEach { feature ->
            val gate = "PremiumGate(PremiumFeature.$feature, onBack = { navController.popBackStack() }, "
            assertTrue(feature, nav.contains(gate + "blurTeaser = true)"))
        }
    }

    @Test
    fun touchesReplaceTheFirstRunOffer() {
        val graph = readMain("presentation/navigation/NavGraph.kt")
        assertTrue(graph.contains("TrialTouchHost(currentRoute)"))
        assertFalse(graph.contains("PremiumFirstRunOffer"))
        listOf("TrialTouchHost.kt", "TrialTouchSheet.kt", "PremiumTrialTeaser.kt").forEach { file ->
            val source = readMain("presentation/premium/$file")
            assertFalse(file, source.contains("Notification"))
        }
    }

    @Test
    fun backup_carriesTheTrialStartAndRestoreKeepsTheEarliest() {
        val snapshot = readMain("data/backup/BackupSnapshotBuilder.kt")
        assertTrue(snapshot.contains("trialStartedAt = PremiumTrialStore(context)"))
        val applier = readMain("data/backup/BackupPrefsApplier.kt")
        assertTrue(applier.contains("PremiumTrialStore(app).mergeEarliest(started)"))
        val access = readMain("data/premium/PremiumAccess.kt")
        assertTrue(access.contains("trial.mergeEarliest(blockStore.read())"))
    }

    private fun readMain(relativePath: String): String {
        val candidates = listOf(
            java.io.File("src/main/java/com/truckerload/$relativePath"),
            java.io.File("app/src/main/java/com/truckerload/$relativePath"),
        )
        return candidates.first { it.exists() }.readText()
    }
}
