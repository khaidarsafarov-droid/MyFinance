package com.truckerload.presentation.premium

import android.Manifest
import com.truckerload.presentation.screens.camera.CameraPermissions
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Free forever vs Premium after the regrouping: free flows never hit a hard paywall. */
class PremiumRegroupTest {

    @Test
    fun goalAndPlainCamera_areNotBehindAHardGate() {
        val nav = readMain("presentation/navigation/ToolsNavGraph.kt")
        assertFalse(nav.contains("PremiumGate(PremiumFeature.WEEKLY_GOAL"))
        assertFalse(nav.contains("PremiumGate(PremiumFeature.CAMERA"))
        assertFalse(nav.contains("PremiumFeature.CAMERA"))
        // Paid screens keep their gate (the paywall itself is the soft teaser).
        listOf("ANALYTICS", "MAP", "TAX", "SCANNER").forEach { feature ->
            assertTrue(feature, nav.contains("PremiumGate(PremiumFeature.$feature"))
        }
    }

    @Test
    fun goalScreen_teasesPaceInsteadOfBlocking() {
        val goal = readMain("presentation/screens/goal/WeeklyGoalScreen.kt")
        val premiumUi = readMain("presentation/screens/goal/GoalPremiumUi.kt")
        assertFalse(goal.contains("PremiumGate(PremiumFeature.WEEKLY_GOAL"))
        assertTrue(goal.contains("GoalPremiumTeaser("))
        assertTrue(goal.contains("GoalHeroCard("))
        assertTrue(premiumUi.contains("status.allows(PremiumFeature.WEEKLY_GOAL)"))
    }

    @Test
    fun periodShare_keepsTextFreeAndTeasesPdf() {
        val share = readMain("presentation/screens/home/HomePeriodShare.kt")
        assertTrue(share.contains("format == PeriodReportFormat.PDF && !pdfUnlocked"))
        assertTrue(share.contains("PremiumPaywallOverlay(PremiumFeature.EXPORT"))
    }

    @Test
    fun freeCamera_asksOnlyForTheCamera() {
        assertArrayEquals(arrayOf(Manifest.permission.CAMERA), CameraPermissions.request(proofStamp = false))
        assertTrue(CameraPermissions.request(proofStamp = true).contains(Manifest.permission.ACCESS_FINE_LOCATION))
        val vm = readMain("presentation/screens/camera/CameraViewModel.kt")
        assertTrue(vm.contains("photoManager.proofStamp = proofStamp"))
    }

    private fun readMain(relativePath: String): String {
        val candidates = listOf(
            java.io.File("src/main/java/com/truckerload/$relativePath"),
            java.io.File("app/src/main/java/com/truckerload/$relativePath"),
            java.io.File("../app/src/main/java/com/truckerload/$relativePath"),
        )
        return candidates.firstOrNull(java.io.File::isFile)?.readText()
            ?: error("missing $relativePath")
    }
}
