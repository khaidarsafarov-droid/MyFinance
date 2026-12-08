package com.truckerload.presentation.screens.maintenance

import android.app.Application
import androidx.lifecycle.SavedStateHandle
import com.truckerload.data.repository.MaintenanceRepository
import com.truckerload.domain.maintenance.MaintenanceCompletion
import com.truckerload.domain.model.MaintenanceProgress
import com.truckerload.domain.model.MaintenanceReminderType
import com.truckerload.domain.model.MaintenanceTask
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
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.kotlin.any
import org.mockito.kotlin.argumentCaptor
import org.mockito.kotlin.doReturn
import org.mockito.kotlin.mock
import org.mockito.kotlin.stub
import org.mockito.kotlin.verify
import org.mockito.kotlin.whenever
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class MaintenanceDoneAndEditTest {

    private val dispatcher = UnconfinedTestDispatcher()
    private lateinit var repository: MaintenanceRepository
    private lateinit var viewModel: MaintenanceViewModel
    private val published = mutableListOf<MaintenanceCompletion.Outcome>()

    private val oil = MaintenanceTask(
        id = 7L,
        title = "Oil change",
        startDate = "2026-09-01",
        reminderType = MaintenanceReminderType.MILES,
        intervalMiles = 10_000.0,
        odometerAtStart = 100_000.0,
        createdAt = 5L,
    )

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
        repository = mock()
        val progress = MaintenanceProgress(
            task = oil,
            milesDrivenSinceStart = 10_000.0,
            estimatedOdometer = 110_000.0,
            targetOdometer = 110_000.0,
            milesRemaining = 0.0,
            daysRemaining = null,
            isDue = true,
            loadsCounted = 2,
            progressFraction = 1f,
        )
        whenever(repository.watchActiveProgress()).thenReturn(flowOf(listOf(progress)))
        whenever(repository.watchTasks()).thenReturn(MutableStateFlow(listOf(oil)))
        whenever(repository.watchArchive()).thenReturn(flowOf(emptyList()))
        whenever(repository.watchTruckOdometer()).thenReturn(flowOf(null))
        whenever(repository.watchYearMiles()).thenReturn(flowOf(0.0))
        repository.stub {
            onBlocking { getTask(7L) } doReturn oil
            onBlocking { updateTask(any()) } doReturn Unit
        }
        viewModel = MaintenanceViewModel(
            RuntimeEnvironment.getApplication() as Application,
            repository,
            SavedStateHandle(),
            com.truckerload.utils.OCRService(RuntimeEnvironment.getApplication()),
        )
        viewModel.onTaskCompleted = { _, outcome -> published += outcome }
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun confirmComplete_rollsARepeatingMilesReminder_andCanOpenAVisit() = runTest(dispatcher) {
        backgroundScope.launch { viewModel.uiState.collect {} }
        viewModel.requestComplete(7L)
        assertEquals("110000", viewModel.uiState.value.pendingDone?.odometerText)
        viewModel.confirmComplete(logVisit = true)
        val saved = argumentCaptor<MaintenanceTask>()
        verify(repository).updateTask(saved.capture())
        assertFalse(saved.firstValue.isCompleted)
        assertEquals(110_000.0, saved.firstValue.odometerAtStart)
        assertEquals(10_000.0, saved.firstValue.intervalMiles)
        assertEquals(1, published.size)
        assertTrue(viewModel.uiState.value.showAddArchive)
        assertEquals("Oil change", viewModel.uiState.value.archiveDraft.lines.single().description)
        assertNull(viewModel.uiState.value.pendingDone)
    }

    @Test
    fun saveTask_updatesTheSameRow_insteadOfInsertingAnother() = runTest(dispatcher) {
        backgroundScope.launch { viewModel.uiState.collect {} }
        viewModel.openEditTask(7L)
        viewModel.updateTaskDraft { it.copy(title = "Oil and filter") }
        viewModel.saveTask()
        val saved = argumentCaptor<MaintenanceTask>()
        verify(repository).updateTask(saved.capture())
        assertEquals(7L, saved.firstValue.id)
        assertEquals("Oil and filter", saved.firstValue.title)
        assertEquals(5L, saved.firstValue.createdAt)
        assertNull(saved.firstValue.notifiedAt)
    }
}
