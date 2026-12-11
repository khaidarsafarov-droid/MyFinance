package com.truckerload.data.backup

import com.truckerload.domain.ratemap.RateMapDirection
import com.truckerload.domain.ratemap.RateMapPeriod
import com.truckerload.domain.tax.DriverType
import com.truckerload.domain.tax.FilingStatus
import com.truckerload.domain.tax.QuarterlyMode
import com.truckerload.domain.tax.TaxSettings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Stage 2 backup fields `taxProfile`, `taxPayments`, `rateMapPrefs` (same keys on iOS). */
class BackupTaxFieldsTest {

    @Test
    fun oldBackupWithoutTaxFields_stillDecodes() {
        val json = BackupDataCodec.toJson(BackupTestFixtures.sampleBackup())
        assertFalse(json.contains("taxProfile"))
        val restored = BackupDataCodec.decode(json)
        assertNull(restored.taxProfile)
        assertNull(restored.taxPayments)
        assertNull(restored.rateMapPrefs)
    }

    @Test
    fun roundTrip_keepsTaxProfilePaymentsAndRateMapPrefs() {
        val settings = TaxSettings(
            driverType = DriverType.OWNER_OPERATOR_AUTHORITY,
            filingStatus = FilingStatus.MARRIED_JOINT,
            allowNetFallback = false,
            quarterlyMode = QuarterlyMode.SAFE_HARBOR,
            priorYearTaxCentsByYear = mapOf(2025 to 1_234_500L),
            priorYearHighAgiByYear = mapOf(2025 to true),
        )
        val original = BackupTestFixtures.sampleBackup().copy(
            taxProfile = BackupTaxProfile.from(settings),
            taxPayments = listOf(BackupTaxPayment("p1", 2026, 1, 250_000L, "2026-04-15", "EFTPS 123")),
            rateMapPrefs = BackupRateMapPrefs(direction = "inbound", period = "quarter", selectedState = "TX"),
        )
        val json = BackupDataCodec.toJson(original)
        assertTrue(json.contains("\"allowNetFallbackOnMissingGross\":false"))
        assertTrue(json.contains("\"priorYearTaxCentsByYear\":{\"2025\":1234500}"))
        val restored = BackupDataCodec.decode(json)
        assertEquals(original.taxProfile, restored.taxProfile)
        assertEquals(settings, restored.taxProfile!!.toSettings())
        assertEquals(original.taxPayments, restored.taxPayments)
        val prefs = restored.rateMapPrefs!!.toPrefs()
        assertEquals(RateMapDirection.INBOUND, prefs.direction)
        assertEquals(RateMapPeriod.QUARTER, prefs.period)
        assertEquals("TX", prefs.selectedState)
    }

    @Test
    fun partialTaxProfile_fillsDefaults() {
        val profile = BackupDataCodec.gson.fromJson("""{"driverType":"company_w2"}""", BackupTaxProfile::class.java)
        val settings = profile.toSettings()
        assertEquals(DriverType.COMPANY_W2, settings.driverType)
        assertEquals(FilingStatus.SINGLE, settings.filingStatus)
        assertEquals(QuarterlyMode.ACTUAL_YTD, settings.quarterlyMode)
        assertNull(settings.allowNetFallback)
        assertTrue(settings.priorYearTaxCentsByYear.isEmpty())
    }

    @Test
    fun invalidPayment_isRejected() {
        assertFalse(BackupTaxPayment(id = "", taxYear = 2026, quarter = 1, paidDate = "2026-04-15").isValid)
        assertFalse(BackupTaxPayment(id = "x", taxYear = 2026, quarter = 5, paidDate = "2026-04-15").isValid)
        assertTrue(BackupTaxPayment(id = "x", taxYear = 2026, quarter = 4, paidDate = "2027-01-15").isValid)
    }
}
