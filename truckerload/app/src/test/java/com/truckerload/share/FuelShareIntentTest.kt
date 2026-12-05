package com.truckerload.share

import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import androidx.test.core.app.ApplicationProvider
import com.truckerload.R
import com.truckerload.domain.share.FuelFileTypes
import com.truckerload.domain.share.ImportDestination
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34]) // Android 14 jar already seeded for CI (android-all-instrumented 14).
class FuelShareIntentTest {

    @Test
    fun sendXlsxRoutesToTheDieselImport() {
        val uri = Uri.parse("content://telegram/cache/fuel.xlsx")
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = FuelFileTypes.XLSX
            putExtra(Intent.EXTRA_STREAM, uri)
        }
        val decision = FuelShareIntents.read(intent) { "Khaidar_2026-08-17-2026-08-23.xlsx" }
        assertEquals(
            ImportDestination.DIESEL_SPREADSHEET,
            FuelShareIntents.route(decision, intent.type),
        )
        val diesel = decision as FuelShareDecision.ImportDiesel
        assertEquals(uri, diesel.uri)
    }

    @Test
    fun sendMultipleCsvUsesTheFirstSpreadsheet() {
        val first = Uri.parse("content://files/week.csv")
        val second = Uri.parse("content://files/notes.csv")
        val intent = Intent(Intent.ACTION_SEND_MULTIPLE).apply {
            type = FuelFileTypes.CSV
            putParcelableArrayListExtra(Intent.EXTRA_STREAM, arrayListOf(first, second))
        }
        val decision = FuelShareIntents.read(intent) { uri -> uri.lastPathSegment }
        val diesel = decision as FuelShareDecision.ImportDiesel
        assertEquals(first, diesel.uri)
        assertEquals(ImportDestination.DIESEL_SPREADSHEET, FuelShareIntents.route(decision, intent.type))
    }

    @Test
    fun viewXlsRoutesToTheDieselImport() {
        val uri = Uri.parse("file:///storage/fuel.xls")
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, FuelFileTypes.XLS)
        }
        val decision = FuelShareIntents.read(intent) { "fuel.xls" }
        assertEquals(ImportDestination.DIESEL_SPREADSHEET, FuelShareIntents.route(decision, intent.type))
    }

    @Test
    fun octetStreamAcceptsSpreadsheetExtensionsAndRejectsOtherFiles() {
        assertEquals(
            ImportDestination.DIESEL_SPREADSHEET,
            routeOctet("content://share/blob", "week.xlsx"),
        )
        assertEquals(
            ImportDestination.DIESEL_SPREADSHEET,
            routeOctet("content://share/export.xls", null),
        )
        assertEquals(
            ImportDestination.DIESEL_SPREADSHEET,
            routeOctet("content://share/folder/fuel.csv", "download"),
        )
        assertNull(routeOctet("content://share/blob", "setup.exe"))
        val zip = FuelShareIntents.decide(
            FuelFileTypes.OCTET,
            listOf(NamedTarget(Uri.parse("content://share/photos.zip"), "photos.zip")),
        )
        assertTrue(zip is FuelShareDecision.RejectedFile)
        val archive = FuelShareIntents.read(octetIntent("content://share/archive.zip")) { "archive.zip" }
        assertTrue(archive is FuelShareDecision.RejectedFile)
    }

    @Test
    fun manifestResolvesShareAndViewForEachMime() {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        val manager = context.packageManager
        val label = context.getString(R.string.app_name)
        val mimes = listOf(
            FuelFileTypes.XLSX,
            FuelFileTypes.XLS,
            FuelFileTypes.CSV,
            FuelFileTypes.CSV_ALT,
            FuelFileTypes.OCTET,
            FuelFileTypes.PDF,
        )
        mimes.forEach { mime ->
            assertResolves(manager, Intent(Intent.ACTION_SEND).setType(mime), mime, label)
            assertResolves(manager, Intent(Intent.ACTION_SEND_MULTIPLE).setType(mime), mime, label)
            val view = Intent(Intent.ACTION_VIEW).apply {
                addCategory(Intent.CATEGORY_DEFAULT)
                setDataAndType(Uri.parse("content://docs/shared"), mime)
            }
            assertResolves(manager, view, mime, label)
        }
    }

    private fun routeOctet(uri: String, displayName: String?): ImportDestination? {
        val parsed = Uri.parse(uri)
        val decision = FuelShareIntents.read(octetIntent(uri)) { displayName ?: parsed.lastPathSegment }
        return FuelShareIntents.route(decision, FuelFileTypes.OCTET)
    }

    private fun octetIntent(uri: String): Intent = Intent(Intent.ACTION_SEND).apply {
        type = FuelFileTypes.OCTET
        putExtra(Intent.EXTRA_STREAM, Uri.parse(uri))
    }

    private fun assertResolves(manager: PackageManager, intent: Intent, mime: String, label: String) {
        intent.addCategory(Intent.CATEGORY_DEFAULT)
        val matches = manager.queryIntentActivities(intent, PackageManager.MATCH_DEFAULT_ONLY)
        val ours = matches.filter { it.activityInfo.name.endsWith("ShareReceiverActivity") }
        assertTrue("missing $mime for ${intent.action}", ours.isNotEmpty())
        assertEquals(label, ours.first().loadLabel(manager).toString())
    }
}
