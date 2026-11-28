package com.truckerload.domain.parser

import com.truckerload.utils.LoadDocumentTextExtractor
import com.truckerload.utils.PdfTextLayerExtractor
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Gemini parser universality: broker header city, km fallback, diacritics, last PDF page, day-first dates. */
class ParserUniversalityTest {

    private val mps = MessageParseService()

    @Test
    fun brokerHeaderCity_isNotAStop_inTheCityFallback() {
        val text = "RATE CONFIRMATION\nBroker: Acme Logistics\n100 Main St, Chicago, IL 60601\n" +
            "MC# 123456\nLoad 778899\nDallas, TX 75201\nAtlanta, GA 30301\nTotal $2,100.00"
        val (a, b) = RateConfirmationLoadParser.extractStops(text)
        assertTrue(a, a.startsWith("Dallas, TX"))
        assertTrue(b, b.startsWith("Atlanta, GA"))
    }

    @Test
    fun labelledCincinnatiPickup_isKept() {
        val text = "Shipper: Queen City Paper\n1 Plant Rd\nCincinnati, OH 45202\nConsignee: Delta Foods\nMemphis, TN 38103"
        val (a, _) = RateConfirmationLoadParser.extractStops(text)
        assertTrue(a, a.contains("Cincinnati, OH"))
    }

    @Test
    fun brokerAddressLines_stripsMarkerAndFollowingLine() {
        val kept = BrokerAddressLines.strip("Bill to: Acme\nChicago, IL 60601\nDallas, TX 75201\nDOT# 99\nX\nAtlanta, GA")
        assertEquals("Dallas, TX 75201\nX\nAtlanta, GA", kept)
    }

    @Test
    fun kilometres_areAFallbackConvertedToMiles() {
        assertEquals(335.5, KilometerMiles.firstAsMiles("Toronto, ON -> Montreal, QC, 540 km", 20.0..5_000.0)!!, 0.05)
        assertEquals(540.6, KilometerMiles.firstAsMiles("Пробег 870 км", 20.0..5_000.0)!!, 0.05)
        assertEquals(null, KilometerMiles.firstAsMiles("deadhead 40 km", 20.0..5_000.0))
        assertEquals(null, KilometerMiles.firstAsMiles("speed 100 km/h", 20.0..5_000.0))
        val chat = ChatLoadParser.extract("PU: Toronto ON DEL: Montreal QC 540 km 1500\$")
        assertEquals(335.5, chat!!.miles!!, 0.05)
        val rc = RateConTextExtractor.extract(
            "Pickup\nToronto, ON M5V 2T6\nDelivery\nMontreal, QC H2Y 1C6\nDistance: 540 km\nTotal Rate: $1,500.00",
        )
        assertEquals(335.5, rc.miles!!, 0.05)
    }

    @Test
    fun milesStillWinOverKilometres() {
        val rc = RateConTextExtractor.extract(
            "Pickup\nToronto, ON M5V 2T6\nDelivery\nDetroit, MI 48226\n370 km / 230 miles\nTotal Rate: $900.00",
        )
        assertEquals(230.0, rc.miles!!, 0.001)
        assertEquals(230.0, ChatLoadParser.extract("PU: Toronto ON DEL: Detroit MI 230 mi (370 km) 900\$")!!.miles!!, 0.001)
    }

    @Test
    fun flexible_readsDistanceInKilometres() {
        val fields = FlexibleLoadParser.extractFields("Pickup: Toronto, ON\nDelivery: Montreal, QC\nDistance: 540 km\nRate: $1500")
        assertEquals(335.5, fields.parsedMiles(), 0.05)
    }

    @Test
    fun diacriticCities_areReadWhole() {
        val fields = RateConTextExtractor.extract("Pickup\nMontréal, QC H2Y 1C6\nDelivery\nSan José, CA 95113\nTotal Rate: $4,200.00")
        assertEquals("Montréal, QC", fields.pickup)
        assertEquals("San José, CA", fields.delivery)
        val chat = ChatLoadParser.extract("PU: Montréal QC DEL: Saint-Jérôme QC 1200\$")
        assertEquals("Montréal, QC", chat!!.pickup)
        assertEquals("Saint-Jérôme, QC", chat.delivery)
    }

    @Test
    fun cyrillicLabelWords_neverBecomeACity() {
        val chat = ChatLoadParser.extract("Погрузка Laredo TX Выгрузка Memphis TN 2400\$")
        assertEquals("Laredo, TX", chat!!.pickup)
        assertEquals("Memphis, TN", chat.delivery)
    }

    @Test
    fun longPdf_includesTheLastPage() {
        assertEquals((0..7).toList(), LoadDocumentTextExtractor.pdfPageIndices(8))
        assertEquals((0..7).toList() + 9, LoadDocumentTextExtractor.pdfPageIndices(10))
        assertEquals(listOf(0, 1), LoadDocumentTextExtractor.pdfPageIndices(2))
        assertEquals((1..12).toList() + 20, PdfTextLayerExtractor.layerPageNumbers(20, 12))
        assertEquals((1..5).toList(), PdfTextLayerExtractor.layerPageNumbers(5, 12))
    }

    @Test
    fun dayFirstDates_areDetectedPerDocument() {
        assertTrue(ParseUtils.detectDayFirst("Pickup: 04/03/2026\nDelivery: 18/03/2026"))
        assertFalse(ParseUtils.detectDayFirst("Pickup: 04/03/2026\nDelivery: 04/18/2026"))
        assertFalse(ParseUtils.detectDayFirst("Pickup: 04/03/2026"))
        assertEquals("2026-03-04", ParseUtils.normalizeDate("04/03/2026", preferDayFirst = true))
        assertEquals("2026-04-03", ParseUtils.normalizeDate("04/03/2026"))
        assertEquals("2026-03-18", ParseUtils.normalizeDate("18/03/2026"))
        val fields = FlexibleLoadParser.extractFields("Pickup: Dallas, TX 04/03/2026\nDelivery: Atlanta, GA 18/03/2026\nRate: $2000")
        assertEquals("2026-03-04", fields.date)
    }

    @Test
    fun corpusStyleSample_endToEnd() {
        val draft = mps.extractLoadFields(
            "Toronto, ON -> Montreal, QC, 540 km, rate \$1500",
            CorpusCheck.REFERENCE_MILLIS,
        )
        assertEquals(335.5, draft.parsedMiles(), 1.0)
    }
}
