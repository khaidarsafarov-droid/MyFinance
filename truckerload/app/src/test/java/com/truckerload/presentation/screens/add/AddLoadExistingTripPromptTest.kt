package com.truckerload.presentation.screens.add

import androidx.lifecycle.SavedStateHandle
import com.truckerload.data.repository.AiRepository
import com.truckerload.data.repository.LoadRepository
import com.truckerload.domain.model.Load
import com.truckerload.domain.model.Penalty
import com.truckerload.domain.money.Money
import com.truckerload.domain.parser.ParseInputSanitizer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.kotlin.any
import org.mockito.kotlin.argumentCaptor
import org.mockito.kotlin.mock
import org.mockito.kotlin.never
import org.mockito.kotlin.verify
import org.mockito.kotlin.whenever
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28])
class AddLoadExistingTripPromptTest {

    private val dispatcher = UnconfinedTestDispatcher()
    private lateinit var loadRepository: LoadRepository
    private lateinit var savedStateHandle: SavedStateHandle
    private lateinit var viewModel: AddLoadViewModel

    @Before
    fun setUp() = runTest {
        Dispatchers.setMain(dispatcher)
        loadRepository = mock()
        savedStateHandle = SavedStateHandle()
        whenever(loadRepository.getByTripId(any())).thenReturn(existingLoad())
        viewModel = AddLoadViewModel(
            application = RuntimeEnvironment.getApplication(),
            loadRepository = loadRepository,
            aiRepository = AiRepository(),
            savedStateHandle = savedStateHandle,
        )
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun sameTripIdAsksBeforeUpdatingAndKeepsSavedFields() = runTest {
        fillCompleteForm()
        save()

        assertEquals("T-77001", viewModel.uiState.value.existingTripId)
        assertFalse(viewModel.uiState.value.isSaving)
        verify(loadRepository, never()).updateLoad(any(), any())
        verify(loadRepository, never()).insertLoad(any(), any(), any())

        viewModel.confirmExistingTripUpdate(saveErrorFormatter = { it }, onOptimisticInsert = null)

        val captor = argumentCaptor<Load>()
        verify(loadRepository).updateLoad(captor.capture(), any())
        val saved = captor.firstValue
        assertEquals("room-7", saved.id)
        assertEquals(42L, saved.parsedAt)
        assertEquals("2026-08-21 07:05", saved.actualFinishDate)
        assertTrue(saved.isDispute)
        assertEquals(Money.fromDollars(120.0), saved.disputeAmount)
        assertEquals(existingLoad().penalties, saved.penalties)
        assertTrue(saved.stops.isNotEmpty())
        assertTrue(saved.stops.all { it.loadId == "room-7" })
        assertEquals(Money.fromDollars(2100.50), saved.totalRate)
        assertNull(viewModel.uiState.value.existingTripId)
    }

    @Test
    fun dismissingThePromptDoesNotWrite() = runTest {
        fillCompleteForm()
        save()
        viewModel.dismissExistingTrip()

        verify(loadRepository, never()).updateLoad(any(), any())
        verify(loadRepository, never()).insertLoad(any(), any(), any())
        assertNull(viewModel.uiState.value.existingTripId)
        assertEquals("2100.50", viewModel.uiState.value.manual.rate)
    }

    @Test
    fun hugePasteKeepsOnlyAPreviewInSavedState() = runTest {
        val huge = "A".repeat(20_000)
        viewModel.setRawText(huge)
        val staged = savedStateHandle.get<String>(AddLoadRawDraftStore.KEY_RAW).orEmpty()
        assertTrue(staged.encodeToByteArray().size <= AddLoadRawDraftStore.PREVIEW_MAX_BYTES)
        assertEquals(huge, viewModel.uiState.value.rawText)
        assertTrue(staged.length < huge.length)

        val over = "B".repeat(ParseInputSanitizer.MAX_SINGLE_DOC_CHARS + 80)
        viewModel.setRawText(over)
        assertEquals(ParseInputSanitizer.MAX_SINGLE_DOC_CHARS, viewModel.uiState.value.rawText.length)
    }

    private fun fillCompleteForm() {
        viewModel.setMode(AddLoadInputMode.MANUAL)
        viewModel.setManualTripId("T-77001")
        viewModel.setManualDate("2026-08-20")
        viewModel.setManualRate("2100.50")
        viewModel.setManualMiles("700")
        viewModel.setManualPoint(0, "Garner, NC")
        viewModel.setManualPoint(1, "Dallas, TX")
    }

    private fun save() = viewModel.save(
        parseFailedFallback = "parse failed",
        saveErrorFormatter = { it },
        onOptimisticInsert = null,
    )

    private fun existingLoad() = Load(
        id = "room-7",
        tripId = "T-77001",
        date = "2026-08-01",
        totalRate = Money.fromDollars(900.0),
        totalMiles = 100.0,
        pointA = "Reno, NV",
        pointB = "Boise, ID",
        puCount = 1,
        delCount = 1,
        weekNumber = 31,
        year = 2026,
        rawMessage = "old",
        parsedAt = 42L,
        updatedAt = 42L,
        isDispute = true,
        disputeResponseDate = "2026-08-25",
        disputeCompleted = true,
        disputeAmount = Money.fromDollars(120.0),
        disputeApplyToLoad = true,
        disputeAmountApplied = true,
        actualFinishDate = "2026-08-21 07:05",
        penalties = listOf(Penalty(4, "room-7", "Detention", Money.fromDollars(40.0))),
    )
}
