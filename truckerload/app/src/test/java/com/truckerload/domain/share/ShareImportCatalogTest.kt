package com.truckerload.domain.share

import com.truckerload.share.ShareHandoffPlan
import com.truckerload.share.ShareKeptFile
import com.truckerload.share.SharePickerRows
import com.truckerload.widget.WidgetDeepLink
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ShareImportCatalogTest {

    @Test
    fun pickerOrderMatchesTheJournalsTheAppImports() {
        assertEquals(
            listOf(
                ShareImportType.LOAD,
                ShareImportType.DIESEL,
                ShareImportType.DEF,
                ShareImportType.PAYCHECK,
                ShareImportType.RATE_CONFIRMATION,
                ShareImportType.EXPENSES,
                ShareImportType.MAINTENANCE,
                ShareImportType.TRUCK,
                ShareImportType.OTHER,
            ),
            ShareImportCatalog.pickerOrder,
        )
    }

    @Test
    fun eachTypeRoutesToTheExistingImport() {
        assertEquals(
            "share_diesel_sheet",
            ShareImportCatalog.routeToken(ShareImportDestination.DIESEL_SPREADSHEET),
        )
        assertEquals("diesel", WidgetDeepLink.resolveNavRoute("share_diesel_sheet"))
        assertEquals(
            ShareImportDestination.DIESEL_SPREADSHEET,
            ShareImportCatalog.destination(ShareImportType.DIESEL, SharedFileFormat.XLSX),
        )
        assertEquals(
            ShareImportDestination.DIESEL_RECEIPT,
            ShareImportCatalog.destination(ShareImportType.DIESEL, SharedFileFormat.PDF),
        )
        assertEquals(
            "add_diesel",
            ShareImportCatalog.routeToken(ShareImportDestination.DIESEL_RECEIPT),
        )
        assertEquals(
            ShareImportDestination.ADD_LOAD,
            ShareImportCatalog.destination(ShareImportType.LOAD, SharedFileFormat.CSV),
        )
        assertEquals(
            ShareImportDestination.ADD_LOAD,
            ShareImportCatalog.destination(ShareImportType.RATE_CONFIRMATION, SharedFileFormat.PDF),
        )
        assertEquals(
            "misc_expenses",
            WidgetDeepLink.resolveNavRoute(
                ShareImportCatalog.routeToken(ShareImportDestination.MISC_EXPENSES),
            ),
        )
        assertEquals(
            "maintenance",
            WidgetDeepLink.resolveNavRoute(
                ShareImportCatalog.routeToken(ShareImportDestination.MAINTENANCE),
            ),
        )
        assertEquals(
            "add_paycheck",
            WidgetDeepLink.resolveNavRoute(
                ShareImportCatalog.routeToken(ShareImportDestination.ADD_PAYCHECK),
            ),
        )
        assertEquals(
            ShareImportDestination.DIESEL_DEF,
            ShareImportCatalog.destination(ShareImportType.DEF, SharedFileFormat.PDF),
        )
        assertEquals("add_diesel", ShareImportCatalog.routeToken(ShareImportDestination.DIESEL_DEF))
        assertEquals(
            "gallery/scans",
            WidgetDeepLink.resolveNavRoute(ShareImportCatalog.routeToken(ShareImportDestination.GALLERY_TRUCK)),
        )
        assertEquals(
            "gallery/scans",
            ShareImportCatalog.routeToken(ShareImportDestination.GALLERY_OTHER),
        )
    }

    @Test
    fun formatsFollowTheImporterThatAlreadyExists() {
        assertTrue(ShareImportCatalog.accepts(ShareImportType.DIESEL, SharedFileFormat.XLSX))
        assertTrue(ShareImportCatalog.accepts(ShareImportType.DIESEL, SharedFileFormat.CSV))
        assertTrue(ShareImportCatalog.accepts(ShareImportType.DIESEL, SharedFileFormat.PDF))
        assertTrue(ShareImportCatalog.accepts(ShareImportType.DIESEL, SharedFileFormat.IMAGE))
        assertTrue(ShareImportCatalog.accepts(ShareImportType.DIESEL, SharedFileFormat.TEXT))
        assertFalse(ShareImportCatalog.accepts(ShareImportType.DIESEL, SharedFileFormat.XLS))

        assertTrue(ShareImportCatalog.accepts(ShareImportType.LOAD, SharedFileFormat.XLSX))
        assertTrue(ShareImportCatalog.accepts(ShareImportType.LOAD, SharedFileFormat.CSV))
        assertFalse(ShareImportCatalog.accepts(ShareImportType.LOAD, SharedFileFormat.XLS))

        assertTrue(ShareImportCatalog.accepts(ShareImportType.RATE_CONFIRMATION, SharedFileFormat.PDF))
        assertTrue(ShareImportCatalog.accepts(ShareImportType.RATE_CONFIRMATION, SharedFileFormat.IMAGE))
        assertTrue(ShareImportCatalog.accepts(ShareImportType.RATE_CONFIRMATION, SharedFileFormat.TEXT))
        assertFalse(ShareImportCatalog.accepts(ShareImportType.RATE_CONFIRMATION, SharedFileFormat.XLSX))
        assertFalse(ShareImportCatalog.accepts(ShareImportType.RATE_CONFIRMATION, SharedFileFormat.CSV))

        assertTrue(ShareImportCatalog.accepts(ShareImportType.EXPENSES, SharedFileFormat.IMAGE))
        assertTrue(ShareImportCatalog.accepts(ShareImportType.EXPENSES, SharedFileFormat.PDF))
        assertFalse(ShareImportCatalog.accepts(ShareImportType.EXPENSES, SharedFileFormat.XLSX))

        assertTrue(ShareImportCatalog.accepts(ShareImportType.MAINTENANCE, SharedFileFormat.IMAGE))
        assertTrue(ShareImportCatalog.accepts(ShareImportType.MAINTENANCE, SharedFileFormat.PDF))

        assertTrue(ShareImportCatalog.accepts(ShareImportType.PAYCHECK, SharedFileFormat.PDF))
        assertTrue(ShareImportCatalog.accepts(ShareImportType.PAYCHECK, SharedFileFormat.XLSX))
        assertFalse(ShareImportCatalog.accepts(ShareImportType.PAYCHECK, SharedFileFormat.XLS))
        assertTrue(ShareImportCatalog.accepts(ShareImportType.DEF, SharedFileFormat.PDF))
        assertFalse(ShareImportCatalog.accepts(ShareImportType.DEF, SharedFileFormat.XLSX))
        assertTrue(ShareImportCatalog.accepts(ShareImportType.TRUCK, SharedFileFormat.PDF))
        assertTrue(ShareImportCatalog.accepts(ShareImportType.OTHER, SharedFileFormat.IMAGE))
        assertFalse(ShareImportCatalog.accepts(ShareImportType.TRUCK, SharedFileFormat.XLSX))
        assertFalse(ShareImportCatalog.accepts(ShareImportType.OTHER, SharedFileFormat.CSV))
    }

    @Test
    fun pickerDisablesTypesTheFileCannotUseAndPreselectsAConfidentGuess() {
        val sheet = listOf(kept(SharedFileFormat.XLSX, "fuel.xlsx"))
        val sheetRows = SharePickerRows.rows(sheet)
        assertEquals(ShareImportCatalog.pickerOrder, sheetRows.map { it.type })
        assertTrue(row(sheetRows, ShareImportType.DIESEL).enabled)
        assertTrue(row(sheetRows, ShareImportType.LOAD).enabled)
        assertFalse(row(sheetRows, ShareImportType.RATE_CONFIRMATION).enabled)
        assertFalse(row(sheetRows, ShareImportType.EXPENSES).enabled)
        assertFalse(row(sheetRows, ShareImportType.MAINTENANCE).enabled)
        assertFalse(row(sheetRows, ShareImportType.DEF).enabled)
        assertFalse(row(sheetRows, ShareImportType.TRUCK).enabled)
        assertFalse(row(sheetRows, ShareImportType.OTHER).enabled)
        assertTrue(row(sheetRows, ShareImportType.PAYCHECK).enabled)
        assertEquals(
            ShareImportType.DIESEL,
            SharePickerRows.selection(sheetRows, ShareImportType.DIESEL),
        )
        assertNull(SharePickerRows.selection(sheetRows, ShareImportType.MAINTENANCE))

        val classic = SharePickerRows.rows(listOf(kept(SharedFileFormat.XLS, "fuel.xls")))
        assertTrue(classic.none { it.enabled })
        assertTrue(SharePickerRows.showXlsHint(listOf(kept(SharedFileFormat.XLS, "fuel.xls"))))

        val photo = SharePickerRows.rows(listOf(kept(SharedFileFormat.IMAGE, "receipt.jpg")))
        assertTrue(photo.all { it.enabled })
        assertEquals(
            ShareImportType.MAINTENANCE,
            SharePickerRows.selection(photo, ShareImportType.MAINTENANCE),
        )
    }

    @Test
    fun detectionPreselectsDieselPaycheckRateConfirmationAndMaintenance() {
        val diesel = "Diesel\nAmount Due: \$75.50"
        assertEquals(
            ShareImportType.DIESEL,
            ShareTypeDetection.preselect(diesel, "fuel.txt", SharedFileFormat.TEXT),
        )
        assertTrue(
            ShareImportDecider(nowMillis = 1_776_441_600_000L).decide(
                diesel,
                "fuel.txt",
                "hash",
                MemoryShareImportIndex(),
            ) is ShareImportDecision.Reject,
        )
        assertEquals(
            ShareImportType.DEF,
            ShareTypeDetection.preselect("DEF\nAmount Due: \$12.00", "def.txt", SharedFileFormat.TEXT),
        )
        assertEquals(
            ShareImportType.PAYCHECK,
            ShareTypeDetection.preselect("Settlement Total: \$950.00", "pay.pdf", SharedFileFormat.PDF),
        )
        assertEquals(
            ShareImportType.RATE_CONFIRMATION,
            ShareTypeDetection.preselect(
                "Rate confirmation\nEstimated Rate: \$1800.00",
                "ratecon.pdf",
                SharedFileFormat.PDF,
            ),
        )
        assertEquals(
            ShareImportType.MAINTENANCE,
            ShareTypeDetection.preselect("oil change invoice", "shop.jpg", SharedFileFormat.IMAGE),
        )
        assertNull(
            ShareTypeDetection.preselect("oil change invoice", "shop.xlsx", SharedFileFormat.XLSX),
        )
        assertEquals(
            ShareImportType.DIESEL,
            ShareTypeDetection.preselect("", "fuel.xlsx", SharedFileFormat.XLSX, sheet = true),
        )
        assertNull(ShareTypeDetection.preselect("hello", "note.txt", SharedFileFormat.TEXT))
    }

    @Test
    fun handoffKeepsOnlyFilesThatMatchTheChosenDestination() {
        val files = listOf(
            kept(SharedFileFormat.XLSX, "fuel.xlsx"),
            kept(SharedFileFormat.PDF, "note.pdf"),
        )
        val plan = ShareHandoffPlan.plan(ShareImportType.DIESEL, files)
        assertEquals(ShareImportDestination.DIESEL_SPREADSHEET, plan?.first)
        assertEquals(listOf("fuel.xlsx"), plan?.second?.map { it.displayName })
        assertEquals(
            ShareImportDestination.MISC_EXPENSES,
            ShareHandoffPlan.plan(ShareImportType.EXPENSES, files)?.first,
        )
        val photo = ShareHandoffPlan.plan(
            ShareImportType.EXPENSES,
            listOf(kept(SharedFileFormat.IMAGE, "park.jpg")),
        )
        assertEquals(ShareImportDestination.MISC_EXPENSES, photo?.first)
    }

    private fun row(rows: List<com.truckerload.share.SharePickerRow>, type: ShareImportType) = rows.first { it.type == type }

    private fun kept(format: SharedFileFormat, name: String) = ShareKeptFile(
        path = "/tmp/$name",
        displayName = name,
        mime = "application/octet-stream",
        format = format,
        text = "",
    )
}
