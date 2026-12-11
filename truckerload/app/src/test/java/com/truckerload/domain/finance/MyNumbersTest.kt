package com.truckerload.domain.finance

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.DayOfWeek
import java.time.LocalDate

class MyNumbersTest {

    private val today = LocalDate.parse("2026-12-11")

    @Test
    fun weekView_usesDayBuckets_andGrossOnlyWithoutCosts() {
        val records = FinanceRecords(
            loads = listOf(
                FinLoad("A", "T", "2026-12-07", "2026-12-08", 100_000L, 400.0),
                FinLoad("B", "T", "2026-12-09", "2026-12-10", 150_000L, 500.0),
            ),
        )
        val view = MyNumbers.view(records, PeriodKind.WEEK, 0, today, DayOfWeek.MONDAY)
        assertEquals(7, view.buckets.size)
        assertEquals(listOf(0L, 100_000L, 0L, 150_000L, 0L, 0L, 0L), view.buckets.map { it.grossCents })
        assertFalse(view.showNet)
        assertNull(view.deltaTenthsPercent)
        assertEquals("B", view.bestBucket?.loadIds?.single())
    }

    @Test
    fun weekdays_averagePerActiveDay() {
        val records = FinanceRecords(
            loads = listOf(
                FinLoad("A", "T", "2026-12-01", "2026-12-01", 100_000L, 400.0),
                FinLoad("B", "T", "2026-12-08", "2026-12-08", 200_000L, 400.0),
                FinLoad("C", "T", "2026-12-08", "2026-12-08", 50_000L, 100.0),
            ),
        )
        val points = MyNumbers.weekdays(records, DateWindow(LocalDate.parse("2026-12-01"), LocalDate.parse("2026-12-31")), DayOfWeek.SUNDAY)
        val tuesday = points.single { it.day == DayOfWeek.TUESDAY }
        assertEquals(350_000L, tuesday.totalCents)
        assertEquals(2, tuesday.activeDays)
        assertEquals(175_000L, tuesday.avgPerActiveDayCents)
        assertEquals(DayOfWeek.SUNDAY, points.first().day)
    }

    @Test
    fun allPeriod_hasNoDelta_andEmptyFlag() {
        val view = MyNumbers.view(FinanceRecords(), PeriodKind.ALL, 0, today, DayOfWeek.SUNDAY)
        assertTrue(view.isEmpty)
        assertNull(view.deltaTenthsPercent)
    }

    @Test
    fun chartScale_roundTicks_fromZero() {
        val s = ChartScale.of(listOf(1_000.0, 6_750.0, 3_000.0))
        assertEquals(0.0, s.min, 0.0)
        assertEquals(2_000.0, s.step, 0.0)
        assertEquals(8_000.0, s.max, 0.0)
        val neg = ChartScale.of(listOf(-900.0, 2_100.0))
        assertEquals(-1_000.0, neg.min, 0.0)
        assertTrue(neg.max >= 2_100.0)
        assertEquals(0.0, ChartScale.of(emptyList()).min, 0.0)
    }
}
