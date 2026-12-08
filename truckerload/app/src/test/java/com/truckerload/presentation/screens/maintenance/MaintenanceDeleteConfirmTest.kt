package com.truckerload.presentation.screens.maintenance

import android.app.Application
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.lifecycle.SavedStateHandle
import com.truckerload.data.repository.MaintenanceRepository
import com.truckerload.domain.model.MaintenanceArchiveEntry
import com.truckerload.domain.model.MaintenanceReminderType
import com.truckerload.domain.model.MaintenanceTask
import com.truckerload.domain.money.Money
import com.truckerload.presentation.components.ConfirmDeleteDialog
import com.truckerload.presentation.theme.TruckerLoadTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.kotlin.any
import org.mockito.kotlin.doAnswer
import org.mockito.kotlin.mock
import org.mockito.kotlin.stub
import org.mockito.kotlin.whenever
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/** Audit G5-01/04 (critical #5): one tap on the bin only asks; Cancel never deletes. */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "en-rUS-w360dp-h800dp")
class MaintenanceDeleteConfirmTest {

    @get:Rule
    val composeRule = createComposeRule()

    private val dispatcher = UnconfinedTestDispatcher()
    private val deletedTasks = mutableListOf<Long>()
    private val deletedVisits = mutableListOf<List<Long>>()
    private lateinit var viewModel: MaintenanceViewModel

    private val oilChange = MaintenanceTask(
        id = 7L,
        title = "Oil change",
        startDate = "2026-11-01",
        reminderType = MaintenanceReminderType.DATE,
        isCompleted = true,
    )
    private val visit = MaintenanceArchiveEntry(
        id = 11L,
        serviceName = "Speedco",
        serviceDate = "2026-11-02",
        description = "Oil",
        amount = Money(12_000),
        photoPath = "/tmp/receipt.jpg",
    )

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
        val repository: MaintenanceRepository = mock()
        whenever(repository.watchActiveProgress()).thenReturn(flowOf(emptyList()))
        whenever(repository.watchTasks()).thenReturn(MutableStateFlow(listOf(oilChange)))
        whenever(repository.watchArchive()).thenReturn(MutableStateFlow(listOf(visit)))
        whenever(repository.watchTruckOdometer()).thenReturn(flowOf(null))
        whenever(repository.watchYearMiles()).thenReturn(flowOf(0.0))
        repository.stub {
            onBlocking { deleteTask(any()) } doAnswer { inv: org.mockito.invocation.InvocationOnMock ->
                deletedTasks += inv.getArgument<Long>(0)
                Unit
            }
            onBlocking { deleteArchives(any()) } doAnswer { inv: org.mockito.invocation.InvocationOnMock ->
                deletedVisits += inv.getArgument<List<Long>>(0)
                Unit
            }
        }
        viewModel = MaintenanceViewModel(
            RuntimeEnvironment.getApplication() as Application,
            repository,
            SavedStateHandle(),
            com.truckerload.utils.OCRService(RuntimeEnvironment.getApplication()),
        )
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun requestThenCancel_deletesNothing() = runTest(dispatcher) {
        backgroundScope.launch { viewModel.uiState.collect {} }
        viewModel.requestDeleteTask(7L)
        assertEquals(MaintenancePendingDelete.Task(7L, "Oil change"), viewModel.uiState.value.pendingDelete)
        assertTrue(deletedTasks.isEmpty())
        viewModel.dismissPendingDelete()
        assertNull(viewModel.uiState.value.pendingDelete)
        assertTrue(deletedTasks.isEmpty())
    }

    @Test
    fun requestThenConfirm_deletesOnce() = runTest(dispatcher) {
        backgroundScope.launch { viewModel.uiState.collect {} }
        viewModel.requestDeleteVisit(listOf(11L))
        assertEquals(
            MaintenancePendingDelete.Visit(listOf(11L), "Speedco", hasReceipt = true),
            viewModel.uiState.value.pendingDelete,
        )
        viewModel.confirmPendingDelete()
        viewModel.confirmPendingDelete()
        assertEquals(listOf(listOf(11L)), deletedVisits)
        assertNull(viewModel.uiState.value.pendingDelete)
    }

    @Test
    fun dialog_cancelDoesNotDelete_confirmDeletes() {
        var deleted = 0
        var dismissed = 0
        composeRule.setContent {
            TruckerLoadTheme(darkTheme = true, dynamicColor = false, reduceMotion = true) {
                ConfirmDeleteDialog(
                    title = "Delete visit?",
                    message = "Cannot be undone",
                    onConfirm = { deleted++ },
                    onDismiss = { dismissed++ },
                )
            }
        }
        composeRule.onNodeWithText("Delete visit?").assertIsDisplayed()
        composeRule.onNodeWithText("Cancel").performClick()
        assertEquals(0, deleted)
        assertEquals(1, dismissed)
        composeRule.onNodeWithText("Delete").performClick()
        assertEquals(1, deleted)
    }

    @Test
    fun namedTaskMessage_showsTheReminderName() {
        composeRule.setContent {
            TruckerLoadTheme(darkTheme = true, dynamicColor = false, reduceMotion = true) {
                MaintenanceDeleteConfirm(
                    pending = MaintenancePendingDelete.Task(7L, "Oil change"),
                    onConfirm = {},
                    onDismiss = {},
                )
            }
        }
        composeRule.onNodeWithText("Delete reminder?").assertIsDisplayed()
        composeRule.onNodeWithText("“Oil change” will be deleted. This cannot be undone.").assertIsDisplayed()
    }
}
