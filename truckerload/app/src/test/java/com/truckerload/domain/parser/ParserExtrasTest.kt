package com.truckerload.domain.parser

import com.truckerload.domain.importing.DieselSpreadsheetParser
import com.truckerload.domain.importing.MinimalXlsxBuilder
import com.truckerload.domain.ingest.DocumentBytesDecoder
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

/** Remaining Gemini parser items: Mexican codes, km fallbacks, Cyrillic cities, diacritics, broker header (share). */
class ParserExtrasTest {

    @Test
    fun mexicanCodes_areOnlyTheUnambiguousOnes() {
        assertTrue("QR" in StateCodes.all)
        assertTrue("DF" in StateCodes.all)
        assertEquals("QR", StateCodes.byName["QUINTANA ROO"])
        // Mexican abbreviations that equal a US code or are not two letters stay out.
        listOf("CH", "SO", "TB", "JAL", "CHIH").forEach { assertFalse(it, it in StateCodes.all && it !in US_AND_CA) }
        assertEquals(setOf("DF", "QR"), StateCodes.all - US_AND_CA)
    }

    @Test
    fun kilometres_inLoadMessageAndRateConParsers_areConvertedAsFallback() {
        val fields = RateConfirmationLoadParser.parseOne(
            "RATE CONFIRMATION\nLoad # 100234\nPick Up\nToronto, ON M5V 2T6\nDelivery\nMontreal, QC H2Y 1C6\n" +
                "Total Rate: $1,500.00\nDistance: 540 km",
            fileName = null,
        )
        assertNotNull(fields)
        assertEquals("rate-con km", 335.5, fields!!.totalMiles, 0.06)
        val relay = "Trip ID: T-116P1ZLK1  PU# 1162L65P5\nPu-time: 07/03 07:49 CDT\nPu-address: Southport Parkway\n" +
            "WILMER, TX 75172\nDel-time: 07/03 09:29 CDT\nDel-address: Mark IV Pky\nFORT WORTH, TX 76131\n" +
            "Total Rate: $2710.55\nTotal Loaded Miles: 540 km"
        val message = LoadMessageParser.parseAll(relay)
        assertEquals("message km", 335.5, message.firstOrNull()?.totalMiles ?: 0.0, 0.06)
    }

    @Test
    fun milesStillWin_whenBothUnitsPresent() {
        val fields = RateConfirmationLoadParser.parseOne(
            "RATE CONFIRMATION\nLoad # 100234\nPick Up\nDetroit, MI 48226\nDelivery\nChicago, IL 60601\n" +
                "Total Rate: $900.00\nMiles: 283\nDistance: 455 km",
            fileName = null,
        )
        assertEquals(283.0, fields!!.totalMiles, 0.001)
    }

    @Test
    fun cyrillicCities_mapOnlyKnownNames() {
        assertEquals("Chicago, IL", CyrillicCities.toLatin("Чикаго"))
        assertEquals("Chicago IL", CyrillicCities.toLatin("Чикаго IL"))
        assertEquals("Los Angeles, CA", CyrillicCities.toLatin("Лос-Анджелес"))
        assertEquals("Salt Lake City, UT", CyrillicCities.toLatin("Солт-Лейк-Сити"))
        val labels = "Погрузка Выгрузка Ставка Миль Оплата Разгрузка"
        assertEquals(labels, CyrillicCities.toLatin(labels))
        assertEquals("plain ASCII text", CyrillicCities.toLatin("plain ASCII text"))
    }

    @Test
    fun chat_readsRussianCityNamesWithAndWithoutState() {
        val withState = ChatLoadParser.extract("Погрузка Чикаго IL, выгрузка Даллас TX. Ставка 1800$, 925 миль")
        assertEquals("Chicago, IL", withState!!.pickup)
        assertEquals("Dallas, TX", withState.delivery)
        val arrow = ChatLoadParser.extract("Лос-Анджелес → Финикс 900$ 370 миль")
        assertEquals("Los Angeles, CA", arrow!!.pickup)
        assertEquals("Phoenix, AZ", arrow.delivery)
        val labelsOnly = ChatLoadParser.extract("Погрузка: Laredo TX Выгрузка: Memphis TN 2400$")
        assertEquals("Laredo, TX", labelsOnly!!.pickup)
        assertEquals("Memphis, TN", labelsOnly.delivery)
    }

    @Test
    fun chat_labelWordsAreNotCities() {
        val parsed = ChatLoadParser.extract(
            "Load ID: 99812. Trip OK. Rate IN. PU: Dallas TX DEL: Denver CO. Rate: \$2100",
            LocalDate.of(2026, 11, 18),
        )
        assertEquals("Dallas, TX", parsed!!.pickup)
        assertEquals("Denver, CO", parsed.delivery)
        assertEquals(2100.0, parsed.rate!!, 0.01)
    }

    @Test
    fun chat_labelPrefixIsStrippedAndRealCitiesWithLabelWordsStay() {
        val day = LocalDate.of(2026, 11, 18)
        val prefixed = ChatLoadParser.extract("Pickup Dallas TX -> Delivery Denver CO. Rate: \$2100", day)
        assertEquals("Dallas, TX", prefixed!!.pickup)
        assertEquals("Denver, CO", prefixed.delivery)
        val miles = ChatLoadParser.extract("PU: Miles City MT DEL: Billings MT. Rate: \$1500", day)
        assertEquals("Miles City, MT", miles!!.pickup)
        val accented = ChatLoadParser.extract("PU: Perú IL DEL: Montréal QC. Rate: \$1900", day)
        assertEquals("Perú, IL", accented!!.pickup)
        assertEquals("Montréal, QC", accented.delivery)
    }

    @Test
    fun chat_tourIdAndAllInAreNotCities() {
        val parsed = ChatLoadParser.extract(
            "Tour ID: 1182. All IN \$2400. Check IN 08:00. PU: Laredo TX DEL: Memphis TN",
            LocalDate.of(2026, 11, 18),
        )
        assertEquals("Laredo, TX", parsed!!.pickup)
        assertEquals("Memphis, TN", parsed.delivery)
    }

    @Test
    fun diacritics_inLastDeliveryAndFlexibleFallback() {
        val last = LastDeliveryFinder.find(
            "Stop 1: Pickup\nDallas, TX\nStop 2: Delivery\nTulsa, OK\nStop 3: Delivery\nMontréal, QC\n",
        )
        assertEquals("Montréal, QC", last)
        val flexible = FlexibleLoadParser.extractFields("Rate: $2000\nMontréal, QC\nSan José, CA\n")
        assertEquals("Montréal, QC", flexible.pointA)
        assertEquals("San José, CA", flexible.pointB)
    }

    @Test
    fun shareBrokerHeader_dropsBrokerCityOnlyWhenTwoOthersRemain() {
        val text = "Rate confirmation\nBroker: Acme Logistics\nChicago, IL 60601\nDallas, TX 75201\nAtlanta, GA 30301\nRate $2,100"
        val outside = BrokerAddressLines.outsideBroker(text, Regex("[A-Z][a-z]+, [A-Z]{2}").findAll(text).toList())
        assertEquals(listOf("Dallas, TX", "Atlanta, GA"), outside.map { it.value })
        // A bare PO Box line is not a labelled header for the share reader.
        val poBox = "PO Box 55, Keller, TX 76244\nDallas, TX 75201"
        val kept = BrokerAddressLines.outsideBroker(poBox, Regex("[A-Z][a-z]+, [A-Z]{2}").findAll(poBox).toList())
        assertEquals(2, kept.size)
    }

    @Test
    fun encodedCorpusFiles_decodeToTheSameExtraction() {
        val ru = CorpusCheck.sample("125")
        val plain = MessageParseService().extractLoadFields(ru, CorpusCheck.REFERENCE_MILLIS)
        val bom = byteArrayOf(0xEF.toByte(), 0xBB.toByte(), 0xBF.toByte()) + ru.toByteArray(Charsets.UTF_8)
        val cp1251 = ru.toByteArray(charset("windows-1251"))
        listOf(bom, cp1251).forEach { bytes ->
            val decoded = DocumentBytesDecoder.decodeText(bytes)
            assertEquals(ru, decoded)
            assertEquals(plain, MessageParseService().extractLoadFields(decoded, CorpusCheck.REFERENCE_MILLIS))
        }
        assertNull(plain.pointA.takeIf { it.isBlank() })
    }

    @Test
    fun multiSheetFuelWorkbook_findsTransactionsOnTheLaterSheet() {
        val cover = listOf(listOf("Fleet fuel report"), listOf("Prepared for dispatch")) + (1..30).map { listOf("Note $it") }
        val summary = listOf(listOf("Driver", "Total gallons")) + (1..5).map { listOf("Driver $it", "100") }
        val fuel = listOf(listOf("Date", "Location", "Gallons", "Price / gal", "Amount")) +
            (1..4).map { listOf("2026-08-1$it", "Pilot, Garner NC", "50.00", "3.80", "190.00") }
        val bytes = MinimalXlsxBuilder.buildSheets(listOf(cover, summary, fuel))
        val result = DieselSpreadsheetParser.parse(bytes, "Fleet_2026-08-10-2026-08-16.xlsx")
        assertEquals(4, result.fills.size)
    }

    private companion object {
        val US_AND_CA: Set<String> = (
            "AL AK AZ AR CA CO CT DE DC FL GA HI ID IL IN IA KS KY LA ME MD MA MI MN MS MO MT NE NV NH NJ NM NY NC ND OH OK " +
                "OR PA RI SC SD TN TX UT VT VA WA WV WI WY ON QC BC AB MB NS NB SK PE NL YT NT NU"
            ).split(' ').toSet()
    }
}
