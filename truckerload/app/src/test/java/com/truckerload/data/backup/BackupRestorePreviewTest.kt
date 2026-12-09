package com.truckerload.data.backup

import com.truckerload.domain.model.Load
import com.truckerload.domain.money.Money
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class BackupRestorePreviewTest {

    @Test
    fun countsTheJournalBeforeRestore() {
        val preview = BackupRestorePreview.from(
            BackupData(
                exportedAt = 50L,
                loads = listOf(load("1"), load("2")),
                paychecks = emptyList(),
                diesel = emptyList(),
            ),
            archive = false,
        )
        assertEquals(2, preview.loads)
        assertEquals(0, preview.paychecks)
        assertEquals(0, preview.diesel)
        assertEquals(50L, preview.exportedAtMillis)
        assertFalse(preview.archive)
    }

    private fun load(id: String) = Load(
        id = id,
        tripId = "T-$id",
        date = "2026-07-22",
        totalRate = Money.fromDollars(100.0),
        totalMiles = 10.0,
        pointA = "A",
        pointB = "B",
        puCount = 1,
        delCount = 1,
        weekNumber = 30,
        year = 2026,
        rawMessage = "",
        parsedAt = 1L,
        updatedAt = 1L,
    )
}
