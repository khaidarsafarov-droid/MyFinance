package com.truckerload.presentation.components

import com.truckerload.data.backup.BackupData
import com.truckerload.data.backup.BackupDataCodec
import com.truckerload.utils.BackupService
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

/** Critical #9: the first-run restore offer isn't lost by accident and only offers a readable backup. */
class AutoRestoreFlowTest {

    @get:Rule
    val folder = TemporaryFolder()

    @Test
    fun outsideTapOrBack_hidesForNow_butKeepsFirstRunOpen() {
        val step = AutoRestoreFlow.onDismissed()
        assertEquals(AutoRestoreUi.Hidden, step.ui)
        assertFalse(step.markFirstRunDone)
    }

    @Test
    fun skip_isRemembered() {
        assertTrue(AutoRestoreFlow.onSkip().markFirstRunDone)
    }

    @Test
    fun restoring_keepsDialogUp() {
        assertEquals(AutoRestoreUi.Restoring, AutoRestoreFlow.onRestoreStarted().ui)
    }

    @Test
    fun failedRestore_staysOfferedWithError_andFirstRunOpen() {
        val step = AutoRestoreFlow.onRestoreFinished("Could not restore: bad file")
        assertEquals(AutoRestoreUi.Offer("Could not restore: bad file"), step.ui)
        assertFalse(step.markFirstRunDone)
    }

    @Test
    fun successfulRestore_endsFirstRun() {
        val step = AutoRestoreFlow.onRestoreFinished(null)
        assertEquals(AutoRestoreUi.Hidden, step.ui)
        assertTrue(step.markFirstRunDone)
    }

    @Test
    fun offeredOnlyOnEmptyFirstRunWithIntactBackup() {
        assertTrue(AutoRestoreFlow.shouldOffer(firstRun = true, hasLoads = false, intact = true))
        assertFalse(AutoRestoreFlow.shouldOffer(firstRun = true, hasLoads = false, intact = false))
        assertFalse(AutoRestoreFlow.shouldOffer(firstRun = true, hasLoads = true, intact = true))
        assertFalse(AutoRestoreFlow.shouldOffer(firstRun = false, hasLoads = false, intact = true))
    }

    @Test
    fun damagedNewestBackup_isSkipped_forOlderIntactOne() {
        val good = BackupDataCodec.toJson(BackupData(accountId = "u"))
        val newestTorn = folder.newFile("auto_backup_2.tlb").apply { writeText(good.take(good.length / 2)) }
        val olderWhole = folder.newFile("auto_backup_1.tlb").apply { writeText(good) }

        assertEquals(olderWhole, BackupService.latestRestorable(listOf(newestTorn, olderWhole)))
        assertNull(BackupService.latestRestorable(listOf(newestTorn)))
    }
}
