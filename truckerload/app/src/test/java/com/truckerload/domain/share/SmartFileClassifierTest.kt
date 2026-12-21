package com.truckerload.domain.share

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SmartFileClassifierTest {

    @Test
    fun rateConPdfEnglish_isLoadOrRateConfirmation() {
        val verdict = classify(RATE_EN, "carrier-rate-confirmation.pdf", SharedFileFormat.PDF)
        assertTrue(verdict.kind == InboundKind.LOAD || verdict.kind == InboundKind.RATE_CONFIRMATION)
        assertNotEquals(InboundKind.PAYCHECK, verdict.kind)
        assertTrue(verdict.confidence != SmartFileConfidence.LOW)
    }

    @Test
    fun rateConJpgRussian_isLoadFamily() {
        val verdict = classify(RATE_RU, "ratecon.jpg", SharedFileFormat.IMAGE)
        assertTrue(verdict.kind == InboundKind.LOAD || verdict.kind == InboundKind.RATE_CONFIRMATION)
        assertNotEquals(InboundKind.PAYCHECK, verdict.kind)
    }

    @Test
    fun rateConSpanish_isLoadFamily() {
        val verdict = classify(RATE_ES, "confirmacion.pdf", SharedFileFormat.PDF)
        assertTrue(verdict.kind == InboundKind.LOAD || verdict.kind == InboundKind.RATE_CONFIRMATION)
    }

    @Test
    fun settlementPdfWithTripsAndRates_isPaycheckNeverLoad() {
        val verdict = classify(SETTLEMENT, "Settlement 12.07-12.13 weekly.pdf", SharedFileFormat.PDF)
        assertEquals(InboundKind.PAYCHECK, verdict.kind)
        assertNotEquals(InboundKind.LOAD, verdict.kind)
        assertNotEquals(InboundKind.RATE_CONFIRMATION, verdict.kind)
        assertTrue(verdict.confidence != SmartFileConfidence.LOW)
    }

    @Test
    fun payStub_isPaycheck() {
        val verdict = classify(PAY_STUB, "paystub.pdf", SharedFileFormat.PDF)
        assertEquals(InboundKind.PAYCHECK, verdict.kind)
    }

    @Test
    fun dieselPlusDefReceipt_isDiesel() {
        val verdict = classify(DIESEL_DEF, "pilot.jpg", SharedFileFormat.IMAGE)
        assertEquals(InboundKind.DIESEL, verdict.kind)
        assertNotEquals(InboundKind.DEF, verdict.kind)
    }

    @Test
    fun dieselSpreadsheetAndCsv_areDiesel() {
        val xlsx = SmartFileClassifier.classify(
            SmartFileInput(
                text = DIESEL_SHEET,
                fileName = "fuel.xlsx",
                format = SharedFileFormat.XLSX,
                dieselSheet = true,
            ),
        )
        val csv = classify(DIESEL_SHEET, "fuel.csv", SharedFileFormat.CSV)
        assertEquals(InboundKind.DIESEL, xlsx.kind)
        assertEquals(InboundKind.DIESEL, csv.kind)
    }

    @Test
    fun maintenancePdfAndJpg_areMaintenance() {
        val pdf = classify(MAINT, "shop-invoice.pdf", SharedFileFormat.PDF)
        val jpg = classify(MAINT, "oil-change.jpg", SharedFileFormat.IMAGE)
        assertEquals(InboundKind.MAINTENANCE, pdf.kind)
        assertEquals(InboundKind.MAINTENANCE, jpg.kind)
    }

    @Test
    fun lumperTollAndScale_areExpenses() {
        assertEquals(InboundKind.EXPENSES, classify(LUMPER, "lumper.jpg", SharedFileFormat.IMAGE).kind)
        assertEquals(InboundKind.EXPENSES, classify(TOLL, "toll-receipt.pdf", SharedFileFormat.PDF).kind)
        assertEquals(InboundKind.EXPENSES, classify(SCALE, "cat-scale.jpg", SharedFileFormat.IMAGE).kind)
    }

    @Test
    fun podWithoutRate_isOtherNotLoad() {
        val verdict = classify(POD, "signed-bol.pdf", SharedFileFormat.PDF)
        assertEquals(InboundKind.OTHER, verdict.kind)
        assertNotEquals(InboundKind.LOAD, verdict.kind)
    }

    @Test
    fun randomPhoto_isLowConfidence() {
        val verdict = classify("blue sky and a parking lot", "IMG_100.jpg", SharedFileFormat.IMAGE)
        assertEquals(SmartFileConfidence.LOW, verdict.confidence)
        assertTrue(verdict.needsPicker)
    }

    @Test
    fun corruptedPdf_keepsPreviewFault() {
        val verdict = SmartFileClassifier.classify(
            SmartFileInput(
                text = "",
                fileName = "broken.pdf",
                format = SharedFileFormat.PDF,
                previewFault = SmartFilePreviewFault.CORRUPT,
            ),
        )
        assertEquals(SmartFilePreviewFault.CORRUPT, verdict.previewFault)
        assertEquals(SmartFileConfidence.LOW, verdict.confidence)
    }

    @Test
    fun duplicateHash_setsWarning() {
        val index = MemoryShareImportIndex()
        index.remember("load-1", "RC-99881", "Prairie Lane Logistics", "abc")
        val verdict = SmartFileClassifier.classify(
            SmartFileInput(RATE_EN, "rate.pdf", SharedFileFormat.PDF, fileHash = "abc"),
            index = index,
        )
        assertNotNull(verdict.duplicate)
        assertEquals("load-1", verdict.duplicate?.existingId)
    }

    @Test
    fun duplicateLoadAndBroker_setsWarning() {
        val index = MemoryShareImportIndex()
        index.remember("load-9", "RC-99881", "Prairie Lane Logistics", "other")
        val verdict = SmartFileClassifier.classify(
            SmartFileInput(RATE_EN, "rate.pdf", SharedFileFormat.PDF, fileHash = "fresh"),
            index = index,
        )
        assertNotNull(verdict.duplicate)
        assertEquals("identity", verdict.duplicate?.reason)
    }

    private fun classify(text: String, name: String, format: SharedFileFormat) =
        SmartFileClassifier.classify(SmartFileInput(text, name, format))

    private companion object {
        val RATE_EN = """
            RATE CONFIRMATION
            Load #: RC-99881
            Broker: Prairie Lane Logistics
            MC# 778812
            Carrier: Demo Freight LLC
            Line Haul: $1800
            Miles: 620
            Origin: Houston, TX 77001
            Destination: Atlanta, GA 30301
            Date: 08/18/2026
        """.trimIndent()

        val RATE_RU = """
            Подтверждение ставки
            Номер груза: 4412
            Ставка: 1800
            Погрузка: Garner, NC
            Разгрузка: Dallas, TX
            Брокер: Север
        """.trimIndent()

        val RATE_ES = """
            Confirmación de tarifa
            Número de carga: ES-2201
            Tarifa: $1650
            Recogida: Laredo, TX
            Entrega: Dallas, TX
            Line Haul: $1650
        """.trimIndent()

        val SETTLEMENT = """
            Driver Settlement
            Pay Period: 12/07/2026 - 12/13/2026
            Trip 1 Load 123 Rate $1800 Houston TX to Atlanta GA
            Trip 2 Load 456 Rate $2100 Dallas TX to Phoenix AZ
            Gross Pay: $4000.00
            Deductions: $220.00
            Net Pay: $3780.00
            YTD: $91000.00
        """.trimIndent()

        val PAY_STUB = """
            Pay stub
            Gross Pay: $2100.00
            Deductions: $180.00
            Net Pay: $1920.00
            Pay Period: 12/01-12/07
        """.trimIndent()

        val DIESEL_DEF = """
            PILOT TRAVEL CENTER
            DIESEL 82.40 gal $328.10
            DEF 6.10 gal $21.40
            Pump Total $349.50
        """.trimIndent()

        val DIESEL_SHEET = """
            Date,Gallons,Amount,Location,Diesel
            2026-08-18,80.1,320.40,Pilot,ULSD
        """.trimIndent()

        val MAINT = """
            Shop invoice
            Oil change and preventive maintenance
            Work order 441
            Total $186.00
        """.trimIndent()

        const val LUMPER = "Lumper receipt\nUnload fee $75.00\nWarehouse dock 4"
        const val TOLL = "Toll receipt\nPlaza 12\nAmount $14.50"
        const val SCALE = "CAT Scale ticket\nSteer 12000\nDrive 34000\nGross 78000"
        val POD = """
            PROOF OF DELIVERY
            Bill of Lading
            Consignee signature: J. Hale
            Pieces received in good order
        """.trimIndent()
    }
}
