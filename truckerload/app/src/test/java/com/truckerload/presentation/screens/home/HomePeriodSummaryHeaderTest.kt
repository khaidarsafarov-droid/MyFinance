package com.truckerload.presentation.screens.home

import com.truckerload.domain.filter.LoadFilter
import com.truckerload.domain.filter.LoadFilterUseCase
import com.truckerload.domain.money.Money
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28])
class HomePeriodSummaryHeaderTest {

    @Test
    fun thisMonth_formatsFromMonthAndYear_ignoresStaleLabel() {
        val app = RuntimeEnvironment.getApplication()
        val totals = LoadFilterUseCase.Totals(
            loadCount = 2,
            totalRate = Money.fromDollars(100.0),
            totalMiles = 50.0,
        )
        val state = HomeUiState(
            filter = LoadFilter.THIS_MONTH,
            selectedMonth = 8,
            selectedMonthYear = 2026,
            selectedMonthLabel = "March 2019",
        )
        val header = buildPeriodSummaryHeader(state, totals, app)
        assertNotNull(header)
        val label = header!!.label
        assertTrue(label, label.contains("2026"))
        assertFalse(label, label.contains("March"))
        assertFalse(label, label.contains("2019"))
        assertTrue(label, label.contains("August") || label.contains("Август"))
    }
}
