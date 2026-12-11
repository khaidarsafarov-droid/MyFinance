package com.truckerload.presentation.screens.tax

import com.truckerload.data.repository.FinanceRecordsRepository
import com.truckerload.data.repository.FinanceSnapshot
import com.truckerload.data.repository.MaintenanceRepository
import com.truckerload.data.repository.MiscExpenseRepository
import com.truckerload.data.repository.PerDiemOverrideRepository
import com.truckerload.data.repository.TaxRepository
import com.truckerload.domain.finance.FinFuel
import com.truckerload.domain.finance.FinLoad
import com.truckerload.domain.finance.FinPaycheck
import com.truckerload.domain.finance.FinanceRecords
import com.truckerload.domain.model.Load
import com.truckerload.domain.money.Money
import com.truckerload.domain.tax.DriverType
import com.truckerload.domain.tax.PerDiemOverrideSnapshot
import com.truckerload.domain.tax.TaxSettings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.kotlin.any
import org.mockito.kotlin.mock
import org.mockito.kotlin.whenever
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/** Tax screen reads the live finance snapshot by business dates, per year and profile. */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28])
class TaxTrackerViewModelYearSwitchTest {

    private val dispatcher = UnconfinedTestDispatcher()
    private val settings = MutableStateFlow(TaxSettings())
    private lateinit var viewModel: TaxTrackerViewModel

    private val records = FinanceRecords(
        loads = listOf(
            FinLoad("2025-06-01", "2025-06-01", "2025-06-01", "2025-06-01", 100_000, 100.0),
            FinLoad("2026-06-01", "2026-06-01", "2026-06-01", "2026-06-01", 100_000, 100.0),
            FinLoad("2026-07-01", "2026-07-01", "2026-07-01", "2026-07-01", 100_000, 100.0, penaltiesCents = 5_000),
        ),
        fuel = listOf(
            FinFuel("1", fillDate = "2025-12-30", totalCents = 50_000),
            // Paycheck week-year 2025, but the fill date is 2026: counts in 2026.
            FinFuel("2", fillDate = "2026-01-02", totalCents = 80_000),
        ),
        paychecks = listOf(
            FinPaycheck("p1", "2025-01-07", netCents = 1_000_000, grossCents = 1_200_000),
            FinPaycheck("p2", "2026-01-07", netCents = 2_000_000, grossCents = 2_500_000),
            FinPaycheck("p3", "2026-01-14", netCents = 300_000, grossCents = null),
        ),
    )

    @Before
    fun setUp() = runTest {
        Dispatchers.setMain(dispatcher)
        RuntimeEnvironment.getApplication()
            .getSharedPreferences("truckerload_tax_profile_local_dev", 0).edit().clear().commit()
        val finance: FinanceRecordsRepository = mock()
        val loads = records.loads.map { sampleLoad(it.loadDate) }
        whenever(finance.observeWithLoads()).thenReturn(flowOf(FinanceSnapshot(records, loads)))
        val maintenance: MaintenanceRepository = mock()
        val overrides: PerDiemOverrideRepository = mock()
        whenever(overrides.snapshotForYear(any())).thenReturn(PerDiemOverrideSnapshot())
        val misc: MiscExpenseRepository = mock()
        val tax: TaxRepository = mock()
        whenever(tax.observeSettings()).thenReturn(settings)
        whenever(tax.observePayments()).thenReturn(flowOf(emptyList()))
        whenever(tax.updateSettings(any())).thenAnswer { call ->
            val transform = call.getArgument<(TaxSettings) -> TaxSettings>(0)
            settings.value = transform(settings.value)
            Unit
        }
        viewModel = TaxTrackerViewModel(RuntimeEnvironment.getApplication(), finance, maintenance, overrides, misc, tax)
        advanceUntilIdle()
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun setYear_recalculatesIncomeFuelAndPerDiemByBusinessDate() = runTest {
        val job = launch { viewModel.uiState.collect { } }
        try {
            viewModel.setYear(2025)
            advanceUntilIdle()
            val y25 = viewModel.uiState.value
            assertEquals(2025, y25.year)
            assertEquals(1_200_000L, y25.income.incomeCents)
            assertEquals(50_000L, y25.deductions.fuelCents)
            assertEquals(1, y25.perDiemDays)
            assertEquals(6_400L, y25.perDiemCents)

            viewModel.setYear(2026)
            advanceUntilIdle()
            val y26 = viewModel.uiState.value
            assertEquals(2026, y26.year)
            assertEquals(80_000L, y26.deductions.fuelCents)
            assertEquals(2, y26.perDiemDays)
            // One paycheck lacks gross: warning, and by default (never decided) net is used.
            assertEquals(1, y26.income.missingGrossCount)
            assertTrue(y26.allowNetFallback)
            assertEquals(2_800_000L, y26.income.incomeCents)
            assertEquals(2026, y26.plan?.taxYear)

            viewModel.setAllowNetFallback(false)
            advanceUntilIdle()
            assertFalse(viewModel.uiState.value.allowNetFallback)
            assertEquals(2_500_000L, viewModel.uiState.value.income.incomeCents)

            viewModel.setDriverType(DriverType.OWNER_OPERATOR_AUTHORITY)
            advanceUntilIdle()
            assertEquals(195_000L, viewModel.uiState.value.income.incomeCents)
            assertFalse(viewModel.uiState.value.driverTypeInferred)
        } finally {
            job.cancel()
        }
    }

    private fun sampleLoad(date: String) = Load(
        id = date,
        tripId = date,
        date = date,
        totalRate = Money.fromDollars(1000.0),
        totalMiles = 100.0,
        pointA = "A",
        pointB = "B",
        puCount = 1,
        delCount = 1,
        weekNumber = 1,
        year = date.take(4).toInt(),
        rawMessage = "",
        parsedAt = 1L,
        updatedAt = 1L,
        durationDays = 1.0,
    )
}
