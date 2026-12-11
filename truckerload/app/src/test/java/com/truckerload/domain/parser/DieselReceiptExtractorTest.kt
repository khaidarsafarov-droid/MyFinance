package com.truckerload.domain.parser

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DieselReceiptExtractorTest {

    @Test
    fun pumpDisplay_readsGallonsAndPpgWithoutTotal() {
        val text = """
            GALLONS
            45.230
            PRICE/GAL
            $3.899
        """.trimIndent()

        val fields = DieselReceiptExtractor.extract(text)

        assertEquals(45.230, fields.gallons!!, 0.001)
        assertEquals(3.899, fields.pricePerGallon!!, 0.001)
        assertNull(fields.totalAmount)
        assertTrue(fields.hasAnyField)
    }

    @Test
    fun pumpDisplay_inlineGalAndSlashPrice() {
        val fields = DieselReceiptExtractor.extract("102.450 GAL\n$3.459 / GAL")

        assertEquals(102.450, fields.gallons!!, 0.001)
        assertEquals(3.459, fields.pricePerGallon!!, 0.001)
    }

    @Test
    fun receipt_fillsKnownStopAndLeavesDiscountEmpty() {
        val text = """
            LOVE'S TRAVEL STOP
            4120 I-40, Oklahoma City, OK
            Diesel
            120.5 gallons
            Price $4.15 / gal
            Total Amount: $500.08
        """.trimIndent()

        val fields = DieselReceiptExtractor.extract(text)

        assertEquals(120.5, fields.gallons!!, 0.01)
        assertEquals(4.15, fields.pricePerGallon!!, 0.01)
        assertEquals(500.08, fields.totalAmount!!, 0.01)
        assertNull(fields.discountPricePerGallon)
        assertEquals("Love's Travel Stop", fields.vendor)
        assertTrue(fields.location!!.contains("Love's Travel Stop"))
        assertTrue(fields.location!!.contains("Oklahoma City, OK"))
    }

    @Test
    fun partialOcr_onlyGallons_leavesPriceEmpty() {
        val fields = DieselReceiptExtractor.extract("SALE GALS 88.1")

        assertEquals(88.1, fields.gallons!!, 0.01)
        assertNull(fields.pricePerGallon)
        assertNull(fields.totalAmount)
        assertNull(fields.location)
    }

    @Test
    fun derivesPpgWhenTotalAndGallonsPresent() {
        val fields = DieselReceiptExtractor.extract(
            "Diesel\nGallons: 50\nTotal Amount: $199.50",
        )

        assertEquals(50.0, fields.gallons!!, 0.01)
        assertEquals(3.99, fields.pricePerGallon!!, 0.01)
    }

    @Test
    fun pricePerGalLabel_isNotParsedAsGallons() {
        val fields = DieselReceiptExtractor.extract("PRICE/GAL\n3.899")
        assertEquals(3.899, fields.pricePerGallon!!, 0.001)
        assertNull(fields.gallons)
    }

    @Test
    fun blankText_hasNoFields() {
        val fields = DieselReceiptExtractor.extract("   ")
        assertFalse(fields.hasAnyField)
    }

    @Test
    fun pumpReceipt_readsPumpTotalPpuAndQty() {
        val fields = DieselReceiptExtractor.extract(
            """
            LOVE'S
            ULSD
            QTY 88.210
            PPU 3.459
            PUMP TOTAL ${'$'}305.12
            """.trimIndent(),
        )
        assertEquals(88.210, fields.gallons!!, 0.001)
        assertEquals(3.459, fields.pricePerGallon!!, 0.001)
        assertEquals(305.12, fields.totalAmount!!, 0.01)
        assertEquals("Love's Travel Stop", fields.vendor)
    }

    @Test
    fun pumpNumberAboveTheLabelIsNotGallons() {
        val fields = DieselReceiptExtractor.extract(
            """
            PUMP 07
            GALLONS
            120,543
            PRICE/GAL
            3,899
            """.trimIndent(),
        )
        assertEquals(120.543, fields.gallons!!, 0.001)
        assertEquals(3.899, fields.pricePerGallon!!, 0.001)
        assertEquals(ReviewDecision.NEEDS_REVIEW, fields.decision)
    }

    @Test
    fun discountTotalDoesNotReplaceListPrice() {
        val fields = DieselReceiptExtractor.extract(
            """
            DIESEL
            Gallons 100
            Price ${'$'}4.20 / gal
            Discount price ${'$'}3.80
            Total Amount ${'$'}380.00
            """.trimIndent(),
        )
        assertEquals(4.20, fields.pricePerGallon!!, 0.001)
        assertEquals(3.80, fields.discountPricePerGallon!!, 0.001)
        assertEquals(380.00, fields.totalAmount!!, 0.01)
        assertEquals(ReviewDecision.AUTO_ACCEPT, fields.decision)
    }

    @Test
    fun defLineDoesNotSupplyDieselGallons() {
        val fields = DieselReceiptExtractor.extract(
            """
            PILOT
            DEF (DIESEL EXHAUST FLUID) 8.500 GAL @ ${'$'}3.499
            ULSD #2 120.543 GAL @ ${'$'}3.899
            TOTAL AMOUNT ${'$'}469.99
            """.trimIndent(),
        )
        assertEquals(120.543, fields.gallons!!, 0.001)
        assertEquals(3.899, fields.pricePerGallon!!, 0.001)
    }

    @Test
    fun cityWithoutCommaIsKept() {
        val fields = DieselReceiptExtractor.extract(
            """
            PILOT
            DRIVER ID 12345
            KNOXVILLE TN 37918
            GALLONS 100
            PRICE/GAL 3.80
            TOTAL ${'$'}380.00
            """.trimIndent(),
        )
        val location = fields.location!!
        assertTrue(location.contains("KNOXVILLE TN"))
        assertFalse(location.contains("\n"))
        assertFalse(location.contains("DRIVER ID"))
    }

    @Test
    fun largeFillNeedsReview() {
        val fields = DieselReceiptExtractor.extract("GALLONS 450.000\nPRICE/GAL 4.000\nTOTAL ${'$'}1800.00")
        assertEquals(ReviewDecision.NEEDS_REVIEW, fields.decision)
        assertTrue(fields.uncertainFields.contains("gallons"))
    }

    @Test
    fun quartOfOilIsNotQuikTrip() {
        val fields = DieselReceiptExtractor.extract("1 QT ROTELLA T6\nGALLONS 10\nPRICE/GAL 4.00")
        assertNull(fields.vendor)
    }

    @Test
    fun formatField_trimsTrailingZeros() {
        assertEquals("45.23", DieselReceiptExtractor.formatField(45.230))
        assertEquals("4", DieselReceiptExtractor.formatField(4.0))
        assertEquals("3.899", DieselReceiptExtractor.formatField(3.899))
    }

    @Test
    fun multiLineDefBlockDoesNotLeakIntoDiesel() {
        val fields = DieselReceiptExtractor.extract(
            """
            PILOT
            DEF
            GALLONS
            8.500
            PRICE/GAL
            3.499
            DIESEL #2
            GALLONS
            100.000
            PRICE/GAL
            3.899
            TOTAL
            ${'$'}389.90
            """.trimIndent(),
        )
        assertEquals(100.0, fields.gallons!!, 0.001)
        assertEquals(3.899, fields.pricePerGallon!!, 0.0001)
    }

    @Test
    fun blueDefLineIsNotDiesel() {
        val fields = DieselReceiptExtractor.extract(
            "BLUEDEF 8.500 GAL @ ${'$'}3.499\nULSD #2 120.000 GAL @ ${'$'}3.899\nTOTAL ${'$'}467.88",
        )
        assertEquals(120.0, fields.gallons!!, 0.001)
        assertEquals(3.899, fields.pricePerGallon!!, 0.0001)
    }

    @Test
    fun smallReeferFillIsNotRebuiltFromTheTotal() {
        val fields = DieselReceiptExtractor.extract("DIESEL #2\nGALLONS 6.000\nPRICE/GAL 4.000\nTOTAL ${'$'}28.00")
        assertEquals(6.0, fields.gallons!!, 0.001)
    }
}
