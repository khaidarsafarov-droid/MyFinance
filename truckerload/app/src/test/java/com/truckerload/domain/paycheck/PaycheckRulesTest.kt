package com.truckerload.domain.paycheck

import com.truckerload.domain.model.Paycheck
import com.truckerload.domain.money.Money
import com.truckerload.domain.parser.PaycheckCarrierName
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.time.ZoneOffset

class PaycheckRulesTest {

    private val zone: ZoneId = ZoneId.of("America/New_York")

    private fun paycheck(
        id: Int,
        week: Int,
        year: Int = 2026,
        net: Double = 2000.0,
        gross: Double? = null,
        miles: Double? = null,
        payDay: LocalDate = LocalDate.of(2026, 12, 1),
        weekEnd: String = "2026-01-07",
    ) = Paycheck(
        id = id,
        weekNumber = week,
        year = year,
        weekLabel = "W$week",
        weekStartDate = "2026-01-01",
        weekEndDate = weekEnd,
        driverName = null,
        grossAmount = gross?.let { Money.fromDollars(it) },
        netAmount = Money.fromDollars(net),
        rawExtractedText = "",
        sourceFileName = null,
        addedAt = 99L,
        depositDate = payDay.atTime(12, 0).atZone(zone).toInstant().toEpochMilli(),
        miles = miles,
    )

    @Test
    fun periods_monthQuarterYtdByWeekEnd_weekByReportingWeek() {
        val today = LocalDate.of(2026, 12, 11)
        val dec = paycheck(1, week = 48, payDay = LocalDate.of(2026, 12, 9), weekEnd = "2026-12-05")
        val oct = paycheck(2, week = 41, payDay = LocalDate.of(2026, 11, 2), weekEnd = "2026-10-10")
        // Work week ended Dec 27, 2025 but was paid in January: it stays in 2025.
        val lastYear = paycheck(3, week = 52, year = 2025, payDay = LocalDate.of(2026, 1, 2), weekEnd = "2025-12-27")
        val all = listOf(dec, oct, lastYear)
        fun sel(p: PaycheckPeriod, m: YearMonth = YearMonth.of(2026, 12), w: Int = 48) =
            PaycheckPeriodSelection(p, m, PaycheckWeekKey(w, 2026))
        assertEquals(listOf(1), PaycheckPeriodFilter.inPeriod(all, sel(PaycheckPeriod.MONTH), today, zone).map { it.id })
        assertEquals(listOf(1, 2), PaycheckPeriodFilter.inPeriod(all, sel(PaycheckPeriod.QUARTER), today, zone).map { it.id })
        assertEquals(listOf(1, 2), PaycheckPeriodFilter.inPeriod(all, sel(PaycheckPeriod.YTD), today, zone).map { it.id })
        assertEquals(listOf(1), PaycheckPeriodFilter.inPeriod(all, sel(PaycheckPeriod.WEEK), today, zone).map { it.id })
        assertEquals(listOf(1, 2, 3), PaycheckPeriodFilter.inPeriod(all, sel(PaycheckPeriod.ALL), today, zone).map { it.id })
        assertEquals(4, sel(PaycheckPeriod.QUARTER).quarter)
    }

    @Test
    fun stepper_neverGoesPastTheCurrentPeriod() {
        val nowMonth = YearMonth.of(2026, 12)
        val nowWeek = PaycheckWeekKey(50, 2026)
        fun sel(p: PaycheckPeriod, m: YearMonth, w: Int = 50) = PaycheckPeriodSelection(p, m, PaycheckWeekKey(w, 2026))
        assertTrue(!sel(PaycheckPeriod.MONTH, nowMonth).canStepForward(nowMonth, nowWeek))
        assertTrue(sel(PaycheckPeriod.MONTH, YearMonth.of(2026, 11)).canStepForward(nowMonth, nowWeek))
        assertTrue(!sel(PaycheckPeriod.QUARTER, YearMonth.of(2026, 10)).canStepForward(nowMonth, nowWeek))
        assertTrue(sel(PaycheckPeriod.QUARTER, YearMonth.of(2026, 9)).canStepForward(nowMonth, nowWeek))
        assertTrue(!sel(PaycheckPeriod.WEEK, nowMonth).canStepForward(nowMonth, nowWeek))
        assertTrue(sel(PaycheckPeriod.WEEK, nowMonth, w = 49).canStepForward(nowMonth, nowWeek))
        assertTrue(!sel(PaycheckPeriod.YTD, nowMonth).canStepForward(nowMonth, nowWeek))
    }

    @Test
    fun summary_netPerMileUsesOnlyRowsWithMiles() {
        val summary = PaycheckSummary.of(
            listOf(
                paycheck(1, 48, net = 2000.0, gross = 3000.0, miles = 2500.0),
                paycheck(2, 47, net = 1000.0, miles = null),
            ),
        )
        assertEquals(2, summary.count)
        assertEquals(Money.fromDollars(3000.0), summary.net)
        assertEquals(Money.fromDollars(3000.0), summary.gross)
        assertEquals(2500.0, summary.miles, 0.0)
        assertEquals(0.80, summary.netPerMile!!, 0.0001)
        assertNull(PaycheckMath.netPerMile(Money.fromDollars(100.0), 0.0))
        assertNull(PaycheckSummary.of(listOf(paycheck(3, 46))).netPerMile)
    }

    @Test
    fun deductions_storedElseGrossMinusNetWhenAbove() {
        assertEquals(Money.fromDollars(1000.0), PaycheckMath.deductions(paycheck(1, 48, net = 2000.0, gross = 3000.0)))
        assertNull(PaycheckMath.deductions(paycheck(1, 48, net = 2000.0, gross = 2000.0)))
        assertNull(PaycheckMath.deductions(paycheck(1, 48, net = 2000.0)))
        val stored = paycheck(1, 48, net = 2000.0, gross = 3000.0).copy(deductions = Money.fromDollars(12.0))
        assertEquals(Money.fromDollars(12.0), PaycheckMath.deductions(stored))
        assertEquals(Money.fromDollars(1000.0), PaycheckSummary.of(listOf(paycheck(1, 48, net = 2000.0, gross = 3000.0))).deductions)
    }

    @Test
    fun loadCheck_matchWithinMax25DollarsOr2Percent() {
        val small = mapOf(PaycheckWeekKey(48, 2026) to WeekLoads(1, Money.fromDollars(1000.0)))
        assertEquals(PaycheckLoadCheck.Status.MATCHES, PaycheckLoadCheck.of(paycheck(1, 48, gross = 1025.0), small)!!.status)
        assertEquals(PaycheckLoadCheck.Status.ABOVE, PaycheckLoadCheck.of(paycheck(1, 48, gross = 1025.01), small)!!.status)
        val big = mapOf(PaycheckWeekKey(48, 2026) to WeekLoads(3, Money.fromDollars(5000.0)))
        assertEquals(PaycheckLoadCheck.Status.MATCHES, PaycheckLoadCheck.of(paycheck(1, 48, gross = 4900.0), big)!!.status)
        assertEquals(PaycheckLoadCheck.Status.BELOW, PaycheckLoadCheck.of(paycheck(1, 48, gross = 4899.99), big)!!.status)
        assertEquals(PaycheckLoadCheck.Status.NO_GROSS, PaycheckLoadCheck.of(paycheck(1, 48), big)!!.status)
        assertNull(PaycheckLoadCheck.of(paycheck(1, 47), big))
    }

    @Test
    fun missingWeeks_skipPaidAndOffDuty_newestFirst() {
        val previous: (PaycheckWeekKey) -> PaycheckWeekKey = { k ->
            if (k.weekNumber > 1) PaycheckWeekKey(k.weekNumber - 1, k.year) else PaycheckWeekKey(52, k.year - 1)
        }
        val start: (PaycheckWeekKey) -> String = { "${it.year}-W${it.weekNumber}" }
        val missing = PaycheckMissingWeeks.find(
            paychecks = listOf(paycheck(1, 44), paycheck(2, 47)),
            offDutyWeekStarts = setOf("2026-W45"),
            current = PaycheckWeekKey(50, 2026),
            previous = previous,
            weekStart = start,
        )
        assertEquals(listOf(PaycheckWeekKey(49, 2026), PaycheckWeekKey(48, 2026), PaycheckWeekKey(46, 2026)), missing)
        assertTrue(PaycheckMissingWeeks.find(emptyList(), emptySet(), PaycheckWeekKey(50, 2026), previous, start).isEmpty())
        val capped = PaycheckMissingWeeks.find(
            listOf(paycheck(1, 1, year = 2020)),
            emptySet(),
            PaycheckWeekKey(50, 2026),
            previous,
            start,
        )
        assertEquals(PaycheckMissingWeeks.MAX_WEEKS_BACK, capped.size)
    }

    @Test
    fun duplicates_sameWeekOnly_ignoringTheEditedRow() {
        val rows = listOf(paycheck(1, 48), paycheck(2, 48), paycheck(3, 47))
        assertEquals(listOf(1, 2), PaycheckDuplicates.sameWeek(rows, PaycheckWeekKey(48, 2026)).map { it.id })
        assertEquals(listOf(2), PaycheckDuplicates.sameWeek(rows, PaycheckWeekKey(48, 2026), ignoreId = 1).map { it.id })
        assertTrue(PaycheckDuplicates.sameWeek(rows, PaycheckWeekKey(48, 2025)).isEmpty())
    }

    @Test
    fun csv_rfc4180CrlfOldestFirstWithTotalsAndFormulaGuard() {
        val newer = paycheck(1, 48, net = 2000.0, gross = 3000.0, miles = 2500.0)
            .copy(
                weekStartDate = "2026-11-29",
                company = "=HYPERLINK(\"x\")",
                notes = "a, b",
                settlementDate = PaycheckDates.settlementMillis("2026-12-01"),
            )
        val older = paycheck(2, 47, net = 1000.0).copy(weekStartDate = "2026-11-22", notes = "say \"hi\"")
        val csv = PaycheckCsv.build(listOf(newer, older), zone)
        assertTrue(csv.endsWith("\r\n"))
        val lines = csv.removeSuffix("\r\n").split("\r\n")
        assertEquals(4, lines.size)
        assertEquals(PaycheckCsv.COLUMNS.joinToString(","), lines[0])
        assertTrue(lines[0].startsWith("Pay period start,Pay period end,Week,Deposit date,Company,Driver,Gross,"))
        assertTrue(lines[1], lines[1].startsWith("2026-11-22,") && lines[1].endsWith(",\"say \"\"hi\"\"\""))
        assertTrue(lines[2], lines[2].contains("'=HYPERLINK"))
        assertTrue(lines[2], lines[2].endsWith(",\"a, b\""))
        assertTrue(lines[2], lines[2].contains(",3000.00,1000.00,2000.00,2500.0,0.80,2026-12-01,"))
        assertEquals("Total,,,,,,3000.00,1000.00,3000.00,2500.0,0.80,,,", lines[3])
    }

    @Test
    fun settlementDate_isNoonUtcOfTheStatementDay() {
        val ms = PaycheckDates.settlementMillis("2026-12-01")!!
        assertEquals(LocalDate.of(2026, 12, 1).atTime(12, 0).toInstant(ZoneOffset.UTC).toEpochMilli(), ms)
        assertEquals("2026-12-01", PaycheckDates.settlementIso(ms))
        assertNull(PaycheckDates.settlementMillis("not a date"))
    }

    @Test
    fun detailFields_parseAndFlagBadNumbers() {
        val ok = PaycheckDetailFields(gross = "3,200.50", deductions = "", miles = "2850", company = "  Acme  ")
        assertEquals(Money.fromDollars(3200.5), ok.grossMoney())
        assertNull(ok.deductionsMoney())
        assertEquals(2850.0, ok.milesValue()!!, 0.0)
        assertEquals("Acme", ok.companyValue())
        assertNull(ok.invalidField())
        assertEquals(PaycheckDetailFields.Field.MILES, PaycheckDetailFields(miles = "abc").invalidField())
    }

    @Test
    fun carrierName_labeledLineWins() {
        assertEquals("Acme Freight LLC", PaycheckCarrierName.find("Settlement statement\nCarrier: Acme Freight LLC\nNet pay 2,000.00"))
    }
}
