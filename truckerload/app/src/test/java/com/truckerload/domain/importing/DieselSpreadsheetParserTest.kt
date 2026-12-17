package com.truckerload.domain.importing

import com.truckerload.domain.money.UnitPrice
import com.truckerload.domain.store.FakeDieselStore
import com.truckerload.domain.week.WeekStartRuntime
import com.truckerload.utils.formatIsoDate
import com.truckerload.utils.getWeekNumberAndYearFromDate
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28])
class DieselSpreadsheetParserTest {

    @Test
    fun parseFileName_extractsDriverAndDates() {
        val meta = DieselSpreadsheetParser.parseFileName(
            "Khaidar-Safarov_2026-08-17-2026-08-23.xlsx.xlsx",
        )
        requireNotNull(meta)
        assertEquals("Khaidar Safarov", meta.first)
        assertEquals("2026-08-17", meta.second)
        assertEquals("2026-08-23", meta.third)
    }

    @Test
    fun parse_dropsARowWhoseDateCellIsBlank() {
        val csv = """
            Date,Location,Gallons,Amount
            2026-08-18,Pilot,40.0,150.00
            ,Love's,10.0,40.00
        """.trimIndent()
        val result = DieselSpreadsheetParser.parse(csv.toByteArray(), "fuel-blank-date.csv")
        assertEquals(1, result.fills.size)
        assertEquals(150.00, result.fills[0].totalAmount, 0.01)
        assertEquals("Pilot", result.fills[0].location)
    }

    @Test
    fun parse_keepsRowsOfASheetWithoutADateColumn() {
        val csv = """
            Location,Gallons,Amount
            Pilot,40.0,150.00
            Love's,10.0,40.00
            Total,50.0,190.00
        """.trimIndent()
        val result = DieselSpreadsheetParser.parse(csv.toByteArray(), "Khaidar-Safarov_2026-08-17-2026-08-23.xlsx")
        assertEquals(2, result.fills.size)
        assertNull(result.fills[0].transactionDate)
        assertNull(result.fills[0].weekNumber)
        assertEquals(40.00, result.fills[1].totalAmount, 0.01)
    }

    @Test
    fun parse_readsFleetStyleWorkbook() {
        val bytes = MinimalXlsxBuilder.build(
            headers = listOf("Date", "Location", "Gallons", "Price / gal", "Amount"),
            rows = listOf(
                listOf("2026-08-18", "Pilot, Garner NC", "52.10", "3.89", "202.67"),
                listOf("2026-08-20", "Love's, Atlanta GA", "48.00", "3.75", "180.00"),
            ),
        )
        val result = DieselSpreadsheetParser.parse(
            bytes = bytes,
            fileName = "Khaidar-Safarov_2026-08-17-2026-08-23.xlsx",
        )
        assertEquals(2, result.fills.size)
        assertEquals("Khaidar Safarov", result.driverName)
        assertEquals(2026, result.year)
        assertEquals(202.67, result.fills[0].totalAmount, 0.01)
        assertEquals(52.10, result.fills[0].gallons!!, 0.01)
        assertEquals("Pilot, Garner NC", result.fills[0].location)
        assertEquals("2026-08-18", result.fills[0].transactionDate)
    }

    @Test
    fun parse_skipsNonDieselProductRows() {
        val bytes = MinimalXlsxBuilder.build(
            headers = listOf("Date", "Product", "Gallons", "Amount"),
            rows = listOf(
                listOf("2026-08-18", "Diesel #2", "40.0", "150.00"),
                listOf("2026-08-19", "DEF", "5.0", "20.00"),
            ),
        )
        val result = DieselSpreadsheetParser.parse(bytes, "driver_2026-08-17-2026-08-23.xlsx")
        assertEquals(1, result.fills.size)
        assertEquals(150.0, result.fills[0].totalAmount, 0.01)
    }

    @Test
    fun parseDateCell_readsExcelSerial() {
        assertEquals("2026-09-28", DieselSpreadsheetParser.parseDateCell("46293.795138888891"))
        assertEquals("2026-10-04", DieselSpreadsheetParser.parseDateCell("46299.75"))
        assertNull(DieselSpreadsheetParser.parseDateCell("3513.73"))
    }

    @Test
    fun parse_readsPrimexInvoiceWithExcelDatesAndDiscountedAmount() {
        val header = listOf(
            "Driver Name",
            "Tran Date",
            "Location Name",
            "City",
            "State/Prov",
            "Item",
            "Unit Price",
            "Disc PPU",
            "Qty",
            "Disc Amt",
            "Amt",
            "Total Payables after Non-cash Adjustment:",
        )
        val fills = listOf(
            primexRow("46293.795138888891", "PILOT NEWBURGH 394", "NEWBURGH", "NY", "63.9", "6.799", "5.907", "56.9988", "377.4573"),
            primexRow("46294.409722222219", "TA SOUTHINGTON", "MILLDALE", "CT", "142.74", "6.739", "5.848", "127.18134", "834.74352"),
            primexRow(
                "46295.61319444445", "LOVES #682 TRAVEL STOP", "HAGERSTOWN", "MD",
                "55.99", "6.849", "5.787", "59.46138", "324.01413",
            ),
            primexRow(
                "46296.871527777781", "LOVES #682 TRAVEL STOP", "HAGERSTOWN", "MD",
                "72.3", "6.849", "5.838", "73.0953", "422.0874",
            ),
            primexRow(
                "46298.714583333334", "LOVES #646 TRAVEL STOP", "WILLINGTON", "CT",
                "121.63", "6.719", "5.974", "90.61435", "726.61762",
            ),
            primexRow("46299.75", "LOVES #330 TRAVEL STOP", "BAXTER", "TN", "147.58", "5.949", "5.616", "49.14414", "828.80928"),
        )
        val bytes = MinimalXlsxBuilder.build(
            headers = listOf("Driver`s Name", "ULSD Qty", "ULSD Amt", "Total Discount", "Fees", "Total"),
            rows = listOf(
                listOf("Khaidar Safarov", "604.14", "3513.73", "456.50", "0", "3513.73"),
                listOf("DETAILS:"),
                header,
                listOf("Khaidar Safarov"),
                listOf("Khaidar Safarov", "46297", "TA", "CITY", "NY", "DEF", "4.00", "3.50", "5.0", "2.50", "17.50"),
            ) + fills,
        )
        val result = DieselSpreadsheetParser.parse(bytes, "diesel_7299.xlsx")
        assertEquals(6, result.fills.size)
        assertEquals("Khaidar Safarov", result.driverName)
        assertEquals("2026-09-27", result.weekStartDate)
        assertEquals("2026-10-03", result.weekEndDate)
        assertEquals(604.14, result.fills.sumOf { it.gallons ?: 0.0 }, 0.02)
        assertEquals(3513.73, result.fills.sumOf { it.totalAmount }, 0.02)

        val first = result.fills.first()
        assertEquals("2026-09-28", first.transactionDate)
        assertEquals("PILOT NEWBURGH 394, NEWBURGH, NY", first.location)
        assertEquals(63.9, first.gallons!!, 0.01)
        assertEquals(6.799, first.pricePerGallon!!, 0.001)
        assertEquals(5.907, first.discountPricePerGallon!!, 0.001)
        assertEquals(377.4573, first.totalAmount, 0.001)
        assertEquals("2026-10-04", result.fills.last().transactionDate)
        assertEquals("LOVES #330 TRAVEL STOP, BAXTER, TN", result.fills.last().location)

        val useCase = DieselImportUseCase(FakeDieselStore())
        val saved = result.fills.mapIndexed { index, fill -> useCase.toDiesel(result, fill, index + 1) }
        assertEquals("2026-09-27", saved.first().weekStartDate)
        assertEquals("2026-10-03", saved.first().weekEndDate)
        assertEquals("2026-10-04", formatIsoDate(saved.last().addedAt))
        assertEquals(
            getWeekNumberAndYearFromDate("2026-09-28", WeekStartRuntime.diesel),
            saved.first().weekNumber to saved.first().year,
        )
        assertEquals(
            getWeekNumberAndYearFromDate("2026-10-04", WeekStartRuntime.diesel),
            saved.last().weekNumber to saved.last().year,
        )
        assertNotEquals(
            saved.first().weekNumber to saved.first().year,
            saved.last().weekNumber to saved.last().year,
        )
        assertEquals(UnitPrice.fromDollars(5.907), saved.first().discountPricePerGallon!!)

        val preview = com.truckerload.domain.ingest.FleetDieselPreview.from(result)
        requireNotNull(preview)
        val fuelCents = com.truckerload.domain.money.Money.fromDollars(result.fills.sumOf { it.totalAmount })
        assertEquals(com.truckerload.domain.money.Money.parse("3513.73").cents, fuelCents.cents)
        assertEquals(3513.73, preview.amount!!, 0.001)
        assertEquals(604.14, preview.gallons!!, 0.001)
        assertTrue(kotlin.math.abs(preview.amount!! - preview.gallons!!) > 1.0)
        val html = com.truckerload.domain.ingest.ReceiptPreviewFormatter.toHtml(
            preview,
            "Diesel",
            "Save \$3,513.73?",
        )
        assertTrue(html.contains("3,513.73"))
        assertTrue(html.contains("604.14 gal"))
        assertFalse(html.contains("ULSD"))
        assertFalse(html.contains("Total Payables"))
    }

    private fun primexRow(
        serial: String,
        location: String,
        city: String,
        state: String,
        qty: String,
        unitPrice: String,
        discPpu: String,
        discAmt: String,
        amt: String,
    ): List<String> = listOf(
        "Khaidar Safarov",
        serial,
        location,
        city,
        state,
        "ULSD",
        unitPrice,
        discPpu,
        qty,
        discAmt,
        amt,
    )

    @Test
    fun xlsxReader_parsesSharedStrings() {
        val bytes = MinimalXlsxBuilder.build(
            headers = listOf("Date", "Amount"),
            rows = listOf(listOf("2026-08-18", "99.00")),
        )
        val table = XlsxWorkbookReader.readPrimaryTable(bytes)
        assertFalse(table.isEmpty())
        assertEquals("Date", table[0][0])
        assertEquals("99.00", table[1][1])
    }

    @Test
    fun parse_convertsLiterVolumeAndPriceToGallons() {
        val bytes = MinimalXlsxBuilder.build(
            headers = listOf("Date", "Location", "Liters", "Price / L", "Amount"),
            rows = listOf(
                listOf("2026-08-18", "Station, Lyon", "100.00", "1.50", "150.00"),
            ),
        )
        val result = DieselSpreadsheetParser.parse(
            bytes = bytes,
            fileName = "driver_2026-08-17-2026-08-23.xlsx",
        )
        assertEquals(1, result.fills.size)
        val storedGallons = com.truckerload.domain.units.MeasurementUnits.storedVolume(100.00, metric = true)
        val storedPrice = com.truckerload.domain.units.MeasurementUnits.storedPricePerVolume(1.50, metric = true)
        assertEquals(storedGallons, result.fills[0].gallons!!, 0.0001)
        assertEquals(storedPrice, result.fills[0].pricePerGallon!!, 0.0001)
        assertEquals(150.00, result.fills[0].totalAmount, 0.01)
    }

    @Test
    fun parse_assignsWeekFromEachRowDate() {
        val csv = """
            Date,Location,Gallons,Amount
            2026-08-18,Pilot,10.00,40.00
            2026-08-24,Loves,12.00,48.00
        """.trimIndent()
        val result = DieselSpreadsheetParser.parse(csv.toByteArray(), "fuel-two-weeks.csv")
        assertEquals(2, result.fills.size)
        val firstWeek = getWeekNumberAndYearFromDate("2026-08-18", WeekStartRuntime.diesel)
        val secondWeek = getWeekNumberAndYearFromDate("2026-08-24", WeekStartRuntime.diesel)
        assertEquals(firstWeek, result.fills[0].weekNumber to result.fills[0].year)
        assertEquals(secondWeek, result.fills[1].weekNumber to result.fills[1].year)
        assertNotEquals(firstWeek, secondWeek)
        val saved = result.fills.map { DieselImportUseCase(FakeDieselStore()).toDiesel(result, it, 0) }
        assertEquals(firstWeek, saved[0].weekNumber to saved[0].year)
        assertEquals(secondWeek, saved[1].weekNumber to saved[1].year)
    }

    @Test
    fun parse_fuelQtyColumnIsVolumeNotTheProduct() {
        val csv = """
            Date,Fuel Qty,Fuel Type,Amount
            2026-08-18,120.50,Diesel,469.99
            2026-08-18,5.00,DEF,20.00
        """.trimIndent()
        val result = DieselSpreadsheetParser.parse(csv.toByteArray(), "fuel-qty.csv")
        assertEquals(1, result.fills.size)
        assertEquals(120.50, result.fills[0].gallons!!, 0.01)
        assertEquals(469.99, result.fills[0].totalAmount, 0.01)
        assertEquals("Diesel", result.fills[0].productLabel)
    }

    @Test
    fun parse_keepsRowWhenTotalIsNotTheDateColumn() {
        val csv = """
            Date,Location,Gallons,Amount,Note
            2026-08-18,Total Energies Dallas,10.50,40.00,fleet total card
            ,Total,99.00,400.00,summary
            Total,Pilot,11.00,44.00,footer
        """.trimIndent()
        val result = DieselSpreadsheetParser.parse(csv.toByteArray(), "fuel-total.csv")
        assertEquals(1, result.fills.size)
        assertEquals("Total Energies Dallas", result.fills[0].location)
        assertEquals("2026-08-18", result.fills[0].transactionDate)
    }

    @Test
    fun parse_rejectsClassicXls() {
        val ole = byteArrayOf(
            0xD0.toByte(),
            0xCF.toByte(),
            0x11.toByte(),
            0xE0.toByte(),
            0xA1.toByte(),
            0xB1.toByte(),
        )
        val error = runCatching { DieselSpreadsheetParser.parse(ole, "fuel.xls") }.exceptionOrNull()
        assertEquals("xls_unsupported", error?.message)
    }

    @Test
    fun addFromFile_skipsDuplicateDayVolumeAndAmount() = runBlocking {
        val csv = """
            Date,Location,Gallons,Amount
            2026-08-18,Pilot,10.00,40.00
            2026-08-18,Pilot again,10.00,40.00
            2026-08-19,Loves,11.00,44.00
        """.trimIndent()
        val parsed = DieselSpreadsheetParser.parse(csv.toByteArray(), "fuel.csv")
        val store = FakeDieselStore()
        val useCase = DieselImportUseCase(store)
        useCase.apply(useCase.buildReview(parsed), DieselImportAction.ADD_FROM_FILE)
        assertEquals(2, store.inserted.size)
        useCase.apply(useCase.buildReview(parsed), DieselImportAction.ADD_FROM_FILE)
        assertEquals(2, store.inserted.size)
    }

    @Test
    fun xlsxReader_readsEntitiesAndSelfClosingCells() {
        val shared = XlsxWorkbookReader.parseSharedStrings(
            """<sst><si><t>Total &amp; Fuel</t></si><si><t>A&#38;B</t></si></sst>""",
        )
        assertEquals("Total & Fuel", shared[0])
        assertEquals("A&B", shared[1])
        val rows = XlsxWorkbookReader.parseSheet(
            """
            <sheetData>
              <row r="1"><c r="A1" t="s"><v>0</v></c><c r="B1"/></row>
              <row r="2"><x:c r="A2" t="inlineStr"><is><t>Pilot</t></is></x:c></row>
            </sheetData>
            """.trimIndent(),
            shared,
        )
        assertEquals("Total & Fuel", rows[0][0])
        assertEquals("", rows[0].getOrElse(1) { "" })
        assertEquals("Pilot", rows[1][0])
    }

    @Test
    fun parse_dropsABlankDateRowEvenWhenTheFileNameHasTheWeek() {
        val bytes = MinimalXlsxBuilder.build(
            headers = listOf("Date", "Location", "Gallons", "Amount"),
            rows = listOf(
                listOf("2026-08-18", "Pilot", "40.0", "150.00"),
                listOf("", "Love's", "10.0", "40.00"),
            ),
        )
        val result = DieselSpreadsheetParser.parse(bytes, "driver_2026-08-17-2026-08-23.xlsx")
        assertEquals(1, result.fills.size)
        assertEquals("Pilot", result.fills[0].location)
        assertEquals("2026-08-18", result.fills[0].transactionDate)
        assertEquals(150.00, result.fills[0].totalAmount, 0.01)
    }

    @Test
    fun parse_fuelCardAndFuelCostAreNotTheProductWithoutFuelType() {
        val csv = """
            Fuel Date,Fuel Card,Fuel Qty,Fuel Cost,Fuel Discount,Product Description
            2026-08-18,7083 1234 5678,120.50,469.99,12.05,ULSD Diesel
            2026-08-18,7083 1234 5678,5.00,20.00,0.00,DEF
        """.trimIndent()
        val result = DieselSpreadsheetParser.parse(csv.toByteArray(), "fuel-card.csv")
        assertEquals(1, result.fills.size)
        assertEquals(120.50, result.fills[0].gallons!!, 0.01)
        assertEquals(469.99, result.fills[0].totalAmount, 0.01)
        assertEquals("ULSD Diesel", result.fills[0].productLabel)
    }

    @Test
    fun parse_fuelCardAloneDoesNotDropDieselRows() {
        val csv = """
            Date,Fuel Card,Gallons,Amount
            2026-08-18,7083 1234 5678,100.00,389.00
            2026-08-19,7083 1234 5678,90.00,350.10
        """.trimIndent()
        val result = DieselSpreadsheetParser.parse(csv.toByteArray(), "fuel-card-only.csv")
        assertEquals(2, result.fills.size)
        assertNull(result.fills[0].productLabel)
    }

    @Test
    fun parseDateCell_supportsYearFirstSlashAndDotDates() {
        assertEquals("2026-08-17", DieselSpreadsheetParser.parseDateCell("2026/08/17"))
        assertEquals("2026-08-17", DieselSpreadsheetParser.parseDateCell("2026.08.17"))
        assertEquals("2026-08-17", DieselSpreadsheetParser.parseDateCell("08/17/2026"))
    }
}
