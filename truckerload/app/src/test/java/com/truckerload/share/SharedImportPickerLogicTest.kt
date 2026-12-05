package com.truckerload.share

import com.truckerload.R
import com.truckerload.domain.share.FuelFileTypes
import com.truckerload.domain.share.ImportDestination
import com.truckerload.domain.share.SharedImportCatalog
import com.truckerload.domain.share.SharedImportKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SharedImportPickerLogicTest {

    @Test
    fun pickerListsEveryRealImportInOrder() {
        assertEquals(
            listOf(
                SharedImportKind.LOAD,
                SharedImportKind.RATE_CONFIRMATION,
                SharedImportKind.DIESEL,
                SharedImportKind.PAYCHECK,
                SharedImportKind.MAINTENANCE,
                SharedImportKind.EXPENSE,
            ),
            SharedImportCatalog.kinds,
        )
        SharedImportCatalog.kinds.forEach { kind ->
            assertTrue(shareKindTitle(kind) != 0)
            assertTrue(shareKindDetail(kind) != 0)
        }
        assertEquals(R.string.scan_category_load, shareKindTitle(SharedImportKind.LOAD))
        assertEquals(R.string.scan_category_diesel, shareKindTitle(SharedImportKind.DIESEL))
        assertEquals(R.string.scan_category_paycheck, shareKindTitle(SharedImportKind.PAYCHECK))
        assertEquals(R.string.maintenance_title, shareKindTitle(SharedImportKind.MAINTENANCE))
        assertEquals(R.string.misc_expense_title, shareKindTitle(SharedImportKind.EXPENSE))
    }

    @Test
    fun confidentLoadStaysOnTheDirectPath() {
        val guess = SharedImportDetector.guess(RELAY, "relay.txt", FuelFileTypes.TEXT)
        assertTrue(SharedImportDetector.opensLoadDirectly(guess))
        assertEquals(SharedImportKind.LOAD, SharedImportDetector.preselect(guess))
    }

    @Test
    fun uncertainTextShowsThePickerWithNothingSelected() {
        val guess = SharedImportDetector.guess("Parking lot sunset. No paperwork.", "IMG.jpg", "image/jpeg")
        assertFalse(SharedImportDetector.opensLoadDirectly(guess))
        assertNull(SharedImportDetector.preselect(guess))
    }

    @Test
    fun confidentNonLoadPreselectsThatType() {
        assertEquals(SharedImportKind.DIESEL, preselect("Diesel fuel receipt\n120 gallons\nPilot", "fuel.jpg"))
        assertEquals(SharedImportKind.PAYCHECK, preselect("Driver Settlement\nNet Pay\nGross Pay", "week.pdf"))
        assertEquals(SharedImportKind.MAINTENANCE, preselect("Oil change\nShop invoice", "pm.jpg"))
        assertEquals(
            SharedImportKind.RATE_CONFIRMATION,
            preselect("RATE CONFIRMATION\nPlease review the carrier rate.", "rate-con.pdf"),
        )
        assertEquals(
            SharedImportKind.DIESEL,
            SharedImportDetector.preselect(
                SharedImportDetector.guess("", "week.xlsx", FuelFileTypes.XLSX),
            ),
        )
    }

    @Test
    fun eachKindRoutesToItsExistingImport() {
        assertEquals(ImportDestination.ADD_LOAD_DOCUMENT, dest(SharedImportKind.LOAD, FuelFileTypes.PDF, "bol.pdf"))
        assertEquals(
            ImportDestination.ADD_LOAD_DOCUMENT,
            dest(SharedImportKind.RATE_CONFIRMATION, FuelFileTypes.PDF, "rate.pdf"),
        )
        assertNull(dest(SharedImportKind.RATE_CONFIRMATION, FuelFileTypes.XLSX, "week.xlsx"))
        assertEquals(
            ImportDestination.DIESEL_SPREADSHEET,
            dest(SharedImportKind.DIESEL, FuelFileTypes.XLSX, "week.xlsx"),
        )
        assertEquals(
            ImportDestination.DIESEL_SPREADSHEET,
            dest(SharedImportKind.DIESEL, FuelFileTypes.CSV, "week.csv"),
        )
        assertEquals(ImportDestination.DIESEL_RECEIPT, dest(SharedImportKind.DIESEL, "image/jpeg", "pump.jpg"))
        assertNull(dest(SharedImportKind.DIESEL, FuelFileTypes.PDF, "fuel.pdf"))
        assertEquals(ImportDestination.ADD_PAYCHECK, dest(SharedImportKind.PAYCHECK, FuelFileTypes.PDF, "pay.pdf"))
        assertEquals(ImportDestination.ADD_PAYCHECK, dest(SharedImportKind.PAYCHECK, FuelFileTypes.DOCX, "pay.docx"))
        assertNull(dest(SharedImportKind.PAYCHECK, FuelFileTypes.OCTET, "notes.exe"))
        assertEquals(
            ImportDestination.MAINTENANCE_RECEIPT,
            dest(SharedImportKind.MAINTENANCE, "image/jpeg", "shop.jpg"),
        )
        assertNull(dest(SharedImportKind.MAINTENANCE, FuelFileTypes.PDF, "shop.pdf"))
        assertEquals(ImportDestination.EXPENSE_RECEIPT, dest(SharedImportKind.EXPENSE, "image/png", "park.png"))
        assertNull(dest(SharedImportKind.EXPENSE, FuelFileTypes.PDF, "park.pdf"))
    }

    @Test
    fun octetStreamExtensionCheckMatchesTheFuelRule() {
        assertTrue(FuelFileTypes.octetSpreadsheet("fuel.xlsx", "content://x/blob"))
        assertTrue(FuelFileTypes.octetSpreadsheet("download", "content://x/fuel.xls"))
        assertTrue(FuelFileTypes.octetSpreadsheet(null, "content://x/week.csv"))
        assertFalse(FuelFileTypes.octetSpreadsheet("setup.exe", "content://x/blob"))
        assertFalse(FuelFileTypes.octetSpreadsheet("photos.zip", "content://x/photos.zip"))
    }

    private fun preselect(text: String, fileName: String): SharedImportKind? =
        SharedImportDetector.preselect(SharedImportDetector.guess(text, fileName, null))

    private fun dest(kind: SharedImportKind, mime: String, fileName: String): ImportDestination? =
        SharedImportCatalog.destination(kind, mime, fileName)

    private companion object {
        val RELAY = """
            Trip ID: T-116KYL6KW
            Total Rate: 2500.00
            Total Loaded Miles: 850 mi
            Pu-address: SWF2, Garner, NC
            Del-address: DAL3, Dallas, TX
        """.trimIndent()
    }
}
