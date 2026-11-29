package com.truckerload.presentation.screens.add

import android.app.Application
import androidx.lifecycle.SavedStateHandle
import com.truckerload.data.preferences.LastUsedDefaultsStore
import com.truckerload.data.repository.PaycheckRepository
import com.truckerload.domain.model.Paycheck
import com.truckerload.domain.money.Money
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.kotlin.any
import org.mockito.kotlin.argumentCaptor
import org.mockito.kotlin.doReturn
import org.mockito.kotlin.mock
import org.mockito.kotlin.never
import org.mockito.kotlin.stub
import org.mockito.kotlin.verifyBlocking
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/** Audit G3-13 (critical #6): saving into a week that already has a paycheck asks first. */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class AddPaycheckReplaceTest {

    private lateinit var repository: PaycheckRepository
    private lateinit var viewModel: AddPaycheckViewModel

    private fun existing(week: Int, year: Int) = Paycheck(
        id = 5,
        weekNumber = week,
        year = year,
        weekLabel = "W$week",
        weekStartDate = "2026-11-16",
        weekEndDate = "2026-11-22",
        driverName = "Old driver",
        grossAmount = Money.fromDollars(3400.0),
        netAmount = Money.fromDollars(2100.0),
        rawExtractedText = "old stub text",
        sourceFileName = "old-stub.pdf",
        addedAt = 1L,
        sourceFilePath = "paychecks/old-stub.pdf",
    )

    @Before
    fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        repository = mock()
        val app = RuntimeEnvironment.getApplication() as Application
        viewModel = AddPaycheckViewModel(app, repository, LastUsedDefaultsStore(app, "replace-test"), SavedStateHandle())
        val state = viewModel.uiState.value
        repository.stub {
            onBlocking { getPaycheckForWeek(state.weekNumber, state.year) } doReturn existing(state.weekNumber, state.year)
        }
        viewModel.setAmountText("2500")
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private fun awaitState(check: (AddPaycheckUiState) -> Boolean) {
        val deadline = System.currentTimeMillis() + 5_000
        while (!check(viewModel.uiState.value) && System.currentTimeMillis() < deadline) Thread.sleep(10)
        assertTrue("state never matched: ${viewModel.uiState.value}", check(viewModel.uiState.value))
    }

    @Test
    fun busyWeek_asksFirst_andCancelWritesNothing() {
        viewModel.save()
        awaitState { it.pendingReplace != null }
        val prompt = viewModel.uiState.value.pendingReplace!!
        assertEquals(Money.fromDollars(2100.0), prompt.existingNet)
        assertEquals(2500.0, prompt.newNet, 0.001)
        assertFalse(viewModel.uiState.value.isSaving)

        viewModel.cancelReplace()
        assertNull(viewModel.uiState.value.pendingReplace)
        assertEquals("2500", viewModel.uiState.value.amountText)
        verifyBlocking(repository, never()) { updatePaycheck(any()) }
        verifyBlocking(repository, never()) { insertPaycheck(any()) }
    }

    @Test
    fun replace_manualAmount_keepsOldAttachmentWhole() {
        viewModel.save()
        awaitState { it.pendingReplace != null }
        viewModel.confirmReplace()
        awaitState { it.saved }
        val captor = argumentCaptor<Paycheck>()
        verifyBlocking(repository) { updatePaycheck(captor.capture()) }
        val saved = captor.firstValue
        assertEquals(5, saved.id)
        assertEquals(Money.fromDollars(2500.0), saved.netAmount)
        // Never an old file path with an empty file name.
        assertEquals("old-stub.pdf", saved.sourceFileName)
        assertEquals("paychecks/old-stub.pdf", saved.sourceFilePath)
        assertNotNull(saved.rawExtractedText)
    }
}
