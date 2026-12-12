package com.truckerload.sync.telegram

import com.truckerload.data.repository.DieselRepository
import com.truckerload.data.repository.PaycheckRepository
import com.truckerload.domain.model.Diesel
import com.truckerload.domain.money.Money
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.mockito.kotlin.any
import org.mockito.kotlin.mock
import org.mockito.kotlin.never
import org.mockito.kotlin.verify
import org.mockito.kotlin.whenever

/** A receipt scanned with the camera and later sent to the bot must not be saved twice. */
class TelegramDieselDuplicateTest {

    private val saved = Diesel(
        id = 7,
        weekNumber = 50,
        year = 2026,
        weekLabel = "",
        weekStartDate = "2026-12-07",
        weekEndDate = "2026-12-13",
        totalAmount = Money.fromDollars(512.34),
        gallons = 120.0,
        pricePerGallon = null,
        location = null,
        rawExtractedText = "camera scan text",
        sourceFileName = null,
        addedAt = 0L,
        fillDate = "2026-12-10",
    )

    private fun ingest(repo: DieselRepository) = TelegramJournalIngest(mock<PaycheckRepository>(), repo)

    @Test
    fun sameTotalNextDayIsDuplicate() = runBlocking {
        val repo = mock<DieselRepository>()
        whenever(repo.getAllDieselOnce()).thenReturn(listOf(saved))

        val outcome = ingest(repo).insertDiesel(
            totalAmount = 512.34,
            gallons = 120.0,
            pricePerGallon = null,
            location = null,
            dateHint = "2026-12-11",
            messageDateSeconds = null,
            rawText = "telegram pdf text",
        )

        assertEquals(TelegramJournalIngest.DieselOutcome.Duplicate, outcome)
        verify(repo, never()).insertDiesel(any())
    }

    @Test
    fun differentTotalIsSaved() = runBlocking {
        val repo = mock<DieselRepository>()
        whenever(repo.getAllDieselOnce()).thenReturn(listOf(saved))

        val outcome = ingest(repo).insertDiesel(
            totalAmount = 498.10,
            gallons = 118.0,
            pricePerGallon = null,
            location = null,
            dateHint = "2026-12-10",
            messageDateSeconds = null,
            rawText = "another fill",
        )

        assertTrue(outcome is TelegramJournalIngest.DieselOutcome.Inserted)
        verify(repo).insertDiesel(any())
    }
}
