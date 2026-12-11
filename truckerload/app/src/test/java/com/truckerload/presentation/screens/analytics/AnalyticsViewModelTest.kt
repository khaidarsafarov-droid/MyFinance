package com.truckerload.presentation.screens.analytics

import android.app.Application
import com.truckerload.data.preferences.AnalyticsShareNameStore
import com.truckerload.data.preferences.UserProfileStore
import com.truckerload.data.repository.FinanceRecordsRepository
import com.truckerload.data.repository.FinanceSnapshot
import com.truckerload.data.repository.social.ProfileRepository
import com.truckerload.domain.finance.FinFuel
import com.truckerload.domain.finance.FinLoad
import com.truckerload.domain.finance.FinanceRecords
import com.truckerload.domain.finance.PeriodKind
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.kotlin.any
import org.mockito.kotlin.mock
import org.mockito.kotlin.whenever
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.LocalDate

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28])
class AnalyticsViewModelTest {

    private lateinit var finance: FinanceRecordsRepository
    private lateinit var profileRepository: ProfileRepository
    private lateinit var userProfileStore: UserProfileStore
    private lateinit var shareNameStore: AnalyticsShareNameStore
    private lateinit var app: Application
    private val today = LocalDate.now()
    private val snapshot = MutableStateFlow(FinanceSnapshot(records(), emptyList()))

    @Before
    fun setUp() {
        finance = mock()
        profileRepository = mock()
        userProfileStore = mock()
        shareNameStore = mock()
        app = mock()
        whenever(app.getString(any())).thenReturn("error")
        whenever(shareNameStore.given()).thenReturn("")
        whenever(shareNameStore.family()).thenReturn("")
        whenever(userProfileStore.profile).thenReturn(MutableStateFlow(null))
        whenever(profileRepository.watchMyProfile()).thenReturn(emptyFlow())
        whenever(finance.observeWithLoads()).thenReturn(snapshot)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun defaultsToTwelveWeeks_withNetOnceCostsExist() = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        val vm = AnalyticsViewModel(finance, profileRepository, userProfileStore, shareNameStore, app)
        advanceUntilIdle()
        val view = assertNotNull(vm.uiState.value.view).let { vm.uiState.value.view!! }
        assertEquals(PeriodKind.TWELVE_WEEKS, view.kind)
        assertEquals(12, view.buckets.size)
        assertEquals(200_000L, view.totals.grossCents)
        assertEquals(150_000L, view.totals.estOperatingNetCents)
        assertTrue(view.showNet)
        assertFalse(vm.uiState.value.isLoading)
    }

    @Test
    fun periodPills_andStepperNeverGoForward() = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        val vm = AnalyticsViewModel(finance, profileRepository, userProfileStore, shareNameStore, app)
        advanceUntilIdle()
        vm.selectPeriod(PeriodKind.MONTH)
        vm.stepPeriod(1)
        assertEquals(0, vm.uiState.value.offset)
        assertEquals(today.withDayOfMonth(1), vm.uiState.value.view!!.window.start)
        vm.stepPeriod(-1)
        assertEquals(today.minusMonths(1).withDayOfMonth(1), vm.uiState.value.view!!.window.start)
        vm.jumpToYear(today.year - 1)
        assertEquals(PeriodKind.YTD, vm.uiState.value.kind)
        assertEquals(LocalDate.of(today.year - 1, 12, 31), vm.uiState.value.view!!.window.end)
    }

    @Test
    fun noRecords_showsEmptyCard() = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        snapshot.value = FinanceSnapshot(FinanceRecords(), emptyList())
        val vm = AnalyticsViewModel(finance, profileRepository, userProfileStore, shareNameStore, app)
        advanceUntilIdle()
        assertTrue(vm.uiState.value.view!!.isEmpty)
    }

    private fun records(): FinanceRecords {
        val day = today.toString()
        return FinanceRecords(
            loads = listOf(FinLoad("L1", "T1", day, day, 200_000L, 800.0)),
            fuel = listOf(FinFuel("F1", day, 0L, 50_000L, 100.0)),
        )
    }
}
