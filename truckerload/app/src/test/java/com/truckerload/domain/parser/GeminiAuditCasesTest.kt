package com.truckerload.domain.parser

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

/** The 15 cases from the external parser audit bundle, plus unit checks for each fix. */
class GeminiAuditCasesTest {

    private val service = MessageParseService()

    private fun draft(id: String) = service.extractLoadFields(CorpusCheck.sample(id), CorpusCheck.REFERENCE_MILLIS)

    private fun expectedPickupDate(id: String): String? {
        val pickup = CorpusCheck.expected(id).optJSONObject("pickup")
        return if (pickup == null || pickup.isNull("date")) null else pickup.getString("date")
    }

    private fun assertCase(id: String, allowedFailures: Set<String> = emptySet()) {
        val draft = draft(id)
        val failures = CorpusCheck.failures(id, draft).filterNot { f -> allowedFailures.any { f.startsWith(it) } }
        assertTrue("$id: $failures (draft=$draft)", failures.isEmpty())
        expectedPickupDate(id)?.let { assertEquals("$id date", it, draft.date.take(10)) }
    }

    @Test fun relayHourIsNotAYear001() = assertCase("001")

    @Test fun agreementDateLosesToPickupDate003() = assertCase("003")

    @Test fun createdDateLosesToPuStopDate008() = assertCase("008")

    @Test fun faxHeaderDateLosesToShipperDate010() = assertCase("010")

    /** The OCR text itself glues the city to the state (`SOUTH PLAINFIELNJ`): the pickup city cannot be read. */
    @Test fun gluedOcrCityStillGivesEverythingElse011() = assertCase("011", allowedFailures = setOf("pickup"))

    @Test fun documentDateLosesToPickupDate020() = assertCase("020")

    @Test fun relayYearlessDate027() = assertCase("027")

    @Test fun relayPayoutTsvSumsGrossPay034() = assertCase("034")

    @Test fun explicitDateBeatsWeekday035() = assertCase("035")

    @Test fun totalUsdAndLastDeliveryStop053() = assertCase("053")

    @Test fun newRateBeatsPreviousRate063() = assertCase("063")

    @Test fun totalPayIncludingTarpFeeNotFine067() = assertCase("067")

    @Test fun edi204Tender082() = assertCase("082")

    @Test fun jsonCarrierPayAndTypedStops085() = assertCase("085")

    @Test fun uzbekLabels098() = assertCase("098")

    @Test
    fun hourAfterDayIsNotTheYear() {
        assertEquals("", ParseUtils.normalizeTextMonthDate("Fri, Nov 27, 10:45 AM", 2026))
        assertEquals(
            "2026-11-27",
            ParseUtils.normalizeTextMonthDate("Fri, Nov 27, 10:45 AM", 2026, CorpusCheck.REFERENCE_MILLIS),
        )
        assertEquals("2026-11-27", ParseUtils.normalizeTextMonthDate("Nov 27, 2026 10:45", 2020))
    }

    @Test
    fun explicitDateBeatsWeekdayName() {
        val today = LocalDate.of(2026, 11, 18)
        assertEquals(LocalDate.of(2026, 12, 14), MultilingualDate.extract("Pickup Mon 12/14", today))
        assertEquals(LocalDate.of(2026, 12, 3), MultilingualDate.extract("Thu, Dec 3, 6:00 PM", today))
        assertEquals(LocalDate.of(2026, 11, 23), MultilingualDate.extract("pickup monday", today))
    }

    @Test
    fun rateSignals() {
        assertEquals(1495.0, RateSignals.explicitRate("Previous rate: \$1,395.00 (voided)\nNEW RATE: \$1,495.00")!!, 0.001)
        assertEquals(1210.0, RateSignals.explicitRate("Flat Rate 1.00 \$900.00 \$900.00\nTotal   USD \$1,210.00")!!, 0.001)
        assertEquals(1485.0, RateSignals.explicitRate("Rate: CAD \$1485.00 all-in   Miles 721")!!, 0.001)
        assertNull(RateSignals.explicitRate("Total miles: 723\nRate: \$1,485.00"))
    }

    @Test
    fun chatRateWithoutDollarSign() {
        val today = LocalDate.of(2026, 11, 18)
        assertEquals(
            3370.0,
            ChatLoadParser.extract("Concord, NH -> Gloucester, MA\nрейт 3370 вместе с фуел, 782 миль", today)!!.rate!!,
            0.001,
        )
        assertEquals(2250.0, ChatLoadParser.extract("SAV GA > KIN TN 12/18 2250 1506mi", today)!!.rate!!, 0.001)
    }

    @Test
    fun edi204Parser() {
        val load = Edi204LoadParser.parseOne(CorpusCheck.sample("082"), CorpusCheck.REFERENCE_MILLIS)!!
        assertEquals("18717995", load.tripId)
        assertEquals(141_000L, load.totalRate.cents)
        assertNull(Edi204LoadParser.parseOne("Load 123\nRate: \$1,000"))
    }
}
