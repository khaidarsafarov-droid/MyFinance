package com.truckerload.domain.parser

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * A sheet of unrelated loads stays the first load. Lines that share a trip id still add,
 * which is how an Amazon Relay tour plus its fuel line is one payout.
 */
class DelimitedRowSumTest {

    @Test
    fun differentLoadNumbersKeepTheFirstRate() {
        val table = "Load #\tPU City\tRate\n111\tGary\t1000\n222\tDallas\t2000\n"
        val draft = DelimitedDraftExtractor.extract(table)!!
        assertEquals("111", draft.tripId)
        assertEquals(1000.0, draft.rate!!, 0.01)
        assertEquals("Gary", draft.pickup)
        val loads = DelimitedLoadParser.parseAll(table)
        assertEquals(2, loads.size)
        assertEquals(100_000L, loads[0].totalRate.cents)
        assertEquals(200_000L, loads[1].totalRate.cents)
    }

    @Test
    fun sameTripGrossPayStillAdds() {
        val table = "Trip ID\tPU City\tGross Pay\nT-1\tGary\t1000\nT-1\tGary\t335\n"
        val draft = DelimitedDraftExtractor.extract(table)!!
        assertEquals("T-1", draft.tripId)
        assertEquals(1335.0, draft.rate!!, 0.01)
    }

    @Test
    fun differentTripIdsWithGrossPayDoNotSum() {
        val table = "Trip ID\tPU City\tGross Pay\nT-1\tGary\t1000\nT-2\tDallas\t2000\n"
        val draft = DelimitedDraftExtractor.extract(table)!!
        assertEquals("T-1", draft.tripId)
        assertEquals(1000.0, draft.rate!!, 0.01)
        assertEquals("Gary", draft.pickup)
        val loads = DelimitedLoadParser.parseAll(table)
        assertEquals(2, loads.size)
        assertEquals(100_000L, loads[0].totalRate.cents)
        assertEquals(200_000L, loads[1].totalRate.cents)
    }

    @Test
    fun multiTripRelayExportSumsOnlyTheFirstTrip() {
        val table = "Trip ID\tPU City\tGross Pay\n" +
            "T-1\tGary\t1000\n" +
            "T-1\tGary\t335\n" +
            "T-2\tDallas\t2000\n" +
            "T-2\tDallas\t400\n"
        val draft = DelimitedDraftExtractor.extract(table)!!
        assertEquals("T-1", draft.tripId)
        assertEquals(1335.0, draft.rate!!, 0.01)
        assertEquals("Gary", draft.pickup)
    }

    @Test
    fun blankIdFooterTotalIsNotAdded() {
        val table = "Trip ID\tPU City\tGross Pay\n" +
            "T-1\tGary\t1000\n" +
            "T-1\tGary\t335\n" +
            "\tTotal\t1335\n"
        val draft = DelimitedDraftExtractor.extract(table)!!
        assertEquals(1335.0, draft.rate!!, 0.01)
    }

    @Test
    fun tableWithoutIdColumnKeepsTheFirstRow() {
        val table = "PU City\tDel City\tGross Pay\nGary\tDallas\t1000\nDenver\tReno\t2000\n"
        val draft = DelimitedDraftExtractor.extract(table)!!
        assertEquals(1000.0, draft.rate!!, 0.01)
        assertEquals("Gary", draft.pickup)
    }

    @Test
    fun sameTripDeductionAndCaseNoiseStillAdd() {
        val table = "Load #\tPU City\tGross Pay\r\n" +
            "LD-500\tChicago\t${'$'}1,250.50\r\n" +
            "ld-500\tChicago\t-${'$'}150.00\r\n"
        val draft = DelimitedDraftExtractor.extract(table)!!
        assertEquals("LD-500", draft.tripId)
        assertEquals(1100.5, draft.rate!!, 0.01)
    }

    @Test
    fun blankIdSubRowsBelongToTheTripAbove() {
        val table = "Trip ID\tPU City\tGross Pay\n" +
            "T-1\tGary\t1000\n" +
            "\tGary\t335\n" +
            "T-2\tDallas\t2000\n" +
            "\tDallas\t400\n"
        assertEquals(1335.0, DelimitedDraftExtractor.extract(table)!!.rate!!, 0.01)
    }

    @Test
    fun russianTotalRowsAreSkippedAndIdsAreTrimmed() {
        val table = "Trip ID\tPU City\tGross Pay\n" +
            " T-7 \tGary\t1000\n" +
            "t-7\tGary\t200\n" +
            "Итого\t\t1200\n" +
            "Всего\t\t1200\n"
        assertEquals(1200.0, DelimitedDraftExtractor.extract(table)!!.rate!!, 0.01)
    }

    @Test
    fun idWithoutADigitIsNotATripId() {
        val table = "Trip ID\tPU City\tGross Pay\nn/a\tGary\t1000\nn/a\tDallas\t2000\n"
        assertEquals(1000.0, DelimitedDraftExtractor.extract(table)!!.rate!!, 0.01)
    }
}
