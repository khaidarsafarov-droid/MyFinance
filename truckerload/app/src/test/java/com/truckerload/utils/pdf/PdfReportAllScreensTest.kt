package com.truckerload.utils.pdf

import android.content.Context
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.truckerload.data.repository.AnalyticsDashboard
import com.truckerload.domain.finance.ExpenseCategory
import com.truckerload.domain.finance.ExpenseSummary
import com.truckerload.domain.finance.ReimbStatus
import com.truckerload.domain.model.Diesel
import com.truckerload.domain.model.EquipmentType
import com.truckerload.domain.model.Load
import com.truckerload.domain.model.MaintenanceArchiveEntry
import com.truckerload.domain.model.MiscExpense
import com.truckerload.domain.model.Paycheck
import com.truckerload.domain.model.Penalty
import com.truckerload.domain.model.Stop
import com.truckerload.domain.model.StopType
import com.truckerload.domain.model.analytics.AnalyticsSummary
import com.truckerload.domain.model.analytics.DailyData
import com.truckerload.domain.model.analytics.PeriodFinance
import com.truckerload.domain.model.analytics.RouteData
import com.truckerload.domain.model.analytics.WeekData
import com.truckerload.domain.money.Money
import com.truckerload.domain.money.UnitPrice
import com.truckerload.domain.tax.AccountantExportSection
import com.truckerload.utils.AccountantWorkbookBuilder
import com.truckerload.utils.AnalyticsExportLabels
import com.truckerload.utils.PdfBox
import com.truckerload.utils.PdfTextLayerExtractor
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class PdfReportAllScreensTest {

    private lateinit var context: Context

    @Before
    fun setUp() {
        context = RuntimeEnvironment.getApplication()
        PdfBox.init(context)
    }

    @Test
    fun engine_handlesCyrillicEmojisAndMultiPagePagination() {
        val rows = (1..65).map { idx ->
            listOf("2026-12-01", "TRIP-$idx", "Москва -> Чикаго 🚚🔥", "$1,250.00")
        }
        val spec = PdfReportSpec(
            title = "Отчёт водителя 🚛",
            subtitle = "Итого за период 💰",
            generatedAt = "2026-12-21",
            metadata = listOf(PdfMetaRow("Водитель", "Хайдар Сафаров")),
            kpiCards = listOf(PdfKpi("Итого", "$81,250.00"), PdfKpi("Грузов", "65")),
            sections = listOf(
                PdfSection.Table(
                    title = "Список грузов",
                    headers = listOf("Дата", "Trip ID", "Маршрут", "Сумма"),
                    weights = listOf(1.2f, 1.2f, 3.0f, 1.4f),
                    alignments = listOf(PdfAlign.LEFT, PdfAlign.LEFT, PdfAlign.LEFT, PdfAlign.RIGHT),
                    rows = rows,
                ),
            ),
        )
        val bytes = PdfBoxEngine.render(context, spec)
        assertValidPdf(bytes)
        PDDocument.load(bytes).use { doc ->
            assertTrue("Expected multi-page PDF, got ${doc.numberOfPages}", doc.numberOfPages >= 2)
        }
        val text = PdfTextLayerExtractor.extract(bytes)
        assertTrue(text.contains("Отчёт водителя"))
        assertTrue(text.contains("Хайдар Сафаров"))
        assertTrue(text.contains("TRIP-1"))
        assertTrue(text.contains("TRIP-65"))
        assertTrue(text.contains("1 / "))
    }

    @Test
    fun analyticsPdf_rendersKpisOptionalDriverAndTables() {
        val dashboard = AnalyticsDashboard(
            weeks = listOf(WeekData(48, 2026, "W48", 4200.0, 1500.0, 3)),
            routes = listOf(RouteData("Chicago, IL", "Dallas, TX", "Chicago, IL -> Dallas, TX", 2800.0, 950.0, 1, 2.95)),
            daily = listOf(DailyData("Mon", 1, 1400.0, 1)),
            summary = AnalyticsSummary(3, 4200.0, 1500.0, 2.80, 1400.0, WeekData(48, 2026, "W48", 4200.0, 1500.0, 3)),
            finance = PeriodFinance(paycheckTotal = 3600.0, dieselTotal = 850.0, dieselGallons = 220.0, dieselSavings = 45.0),
        )
        val labelsWithDriver = sampleAnalyticsLabels(ownerName = "Khaidar Safarov")
        val bytes = PdfBoxEngine.render(context, AnalyticsPdfMapper.build(dashboard, labelsWithDriver, "2026-12-21"))
        assertValidPdf(bytes)
        val text = PdfTextLayerExtractor.extract(bytes)
        assertTrue(text.contains("Khaidar Safarov"))
        assertTrue(text.contains("Chicago, IL -> Dallas, TX"))
        assertTrue(text.contains("$4,200"))

        val labelsNoDriver = sampleAnalyticsLabels(ownerName = "")
        val bytesNoDriver = PdfBoxEngine.render(context, AnalyticsPdfMapper.build(dashboard, labelsNoDriver, "2026-12-21"))
        val textNoDriver = PdfTextLayerExtractor.extract(bytesNoDriver)
        assertFalse(textNoDriver.contains("Driver:"))
    }

    @Test
    fun paycheckPdf_rendersCyrillicAndExactTotals() {
        val rows = listOf(
            Paycheck(
                id = 1,
                weekNumber = 49,
                year = 2026,
                weekLabel = "W49",
                weekStartDate = "2026-12-01",
                weekEndDate = "2026-12-07",
                driverName = "Иван",
                grossAmount = Money.fromCents(350_000L),
                netAmount = Money.fromCents(295_000L),
                rawExtractedText = "",
                sourceFileName = null,
                addedAt = 1_765_000_000_000L,
                company = "Север Транс LLC",
                deductions = Money.fromCents(55_000L),
            ),
        )
        val spec = PaycheckPdfMapper.build(context, rows, "December 2026", "2026-12-21")
        val bytes = PdfBoxEngine.render(context, spec)
        assertValidPdf(bytes)
        val text = PdfTextLayerExtractor.extract(bytes)
        assertTrue(text.contains("Север Транс LLC"))
        assertTrue(text.contains("$2,950.00"))
        assertTrue(text.contains("$3,500.00"))
    }

    @Test
    fun miscExpensePdf_wrapsLongNotesAndShowsTotals() {
        val longNote = "Lumper fee at cold storage warehouse with very long description that must wrap across lines cleanly 🧾"
        val rows = listOf(
            MiscExpense(
                id = 1,
                amount = Money.fromCents(12_550L),
                description = longNote,
                date = "2026-12-10",
                createdAt = 1_765_000_000_000L,
                updatedAt = 1_765_000_000_000L,
                category = ExpenseCategory.LUMPER,
                reimbStatus = ReimbStatus.PENDING,
                loadId = "load-1",
            ),
            MiscExpense(
                id = 2,
                amount = Money.fromCents(4_500L),
                description = "Платная дорога I-80",
                date = "2026-12-11",
                createdAt = 1_765_100_000_000L,
                updatedAt = 1_765_100_000_000L,
                category = ExpenseCategory.TOLLS,
                reimbStatus = ReimbStatus.NONE,
            ),
        )
        val summary = ExpenseSummary(
            myCostCents = 4_500L,
            pendingCents = 12_550L,
            reimbursedCents = 0L,
            totalLoggedCents = 17_050L,
            entryCount = 2,
            byCategoryAllStatusesCents = mapOf(ExpenseCategory.LUMPER to 12_550L, ExpenseCategory.TOLLS to 4_500L),
        )
        val spec = MiscExpensePdfMapper.build(
            context = context,
            rows = rows,
            summary = summary,
            loadRefs = mapOf("load-1" to "TRIP-900"),
            periodTitle = "December 2026",
            generatedDate = "2026-12-21",
        )
        val bytes = PdfBoxEngine.render(context, spec)
        assertValidPdf(bytes)
        val text = PdfTextLayerExtractor.extract(bytes)
        assertTrue(text.contains("$170.50"))
        assertTrue(text.contains("$125.50"))
        assertTrue(text.contains("$45.00"))
        assertTrue(text.contains("TRIP-900"))
        assertTrue(text.contains("Платная дорога I-80"))
    }

    @Test
    fun taxAccountantPdf_honorsCheckedSectionsAndOmitsUnchecked() {
        val input = AccountantWorkbookBuilder.Input(
            year = 2026,
            loads = listOf(sampleLoad(tripId = "TAX-101")),
            diesel = listOf(
                Diesel(
                    id = 1,
                    weekNumber = 49,
                    year = 2026,
                    weekLabel = "W49",
                    weekStartDate = "2026-12-01",
                    weekEndDate = "2026-12-07",
                    totalAmount = Money.fromCents(41_000L),
                    gallons = 110.0,
                    pricePerGallon = UnitPrice.fromMills(3727L),
                    location = "Pilot Gary, IN",
                    rawExtractedText = "",
                    sourceFileName = null,
                    addedAt = 1_765_000_000_000L,
                    fillDate = "2026-12-03",
                ),
            ),
            perDiemDates = setOf("2026-12-03"),
            maintenance = listOf(
                MaintenanceArchiveEntry(
                    id = 1L,
                    serviceName = "Oil Change",
                    serviceDate = "2026-12-04",
                    description = "Full PM service",
                    amount = Money.fromCents(52_000L),
                ),
            ),
            grossIncome = 2400.0,
        )

        val loadsOnlySpec = TaxAccountantPdfMapper.build(
            context = context,
            rawInput = input,
            sections = setOf(AccountantExportSection.LOADS),
            generatedDate = "2026-12-21",
        )
        val loadsOnlyBytes = PdfBoxEngine.render(context, loadsOnlySpec)
        assertValidPdf(loadsOnlyBytes)
        val loadsOnlyText = PdfTextLayerExtractor.extract(loadsOnlyBytes)
        assertTrue(loadsOnlyText.contains("TAX-101"))
        assertFalse(loadsOnlyText.contains("Pilot Gary, IN"))
        assertFalse(loadsOnlyText.contains("Oil Change"))

        val allSpec = TaxAccountantPdfMapper.build(
            context = context,
            rawInput = input,
            sections = setOf(AccountantExportSection.ALL),
            generatedDate = "2026-12-21",
        )
        val allText = PdfTextLayerExtractor.extract(PdfBoxEngine.render(context, allSpec))
        assertTrue(allText.contains("TAX-101"))
        assertTrue(allText.contains("Pilot Gary, IN"))
        assertTrue(allText.contains("Oil Change"))
    }

    @Test
    fun allLoadsPdf_paginatesLargeStatement() {
        val loads = (1..55).map { idx ->
            sampleLoad(id = "id-$idx", tripId = "LD-$idx", rateCents = 180_000L)
        }
        val spec = AllLoadsPdfMapper.build(context, loads, "2026-12-21")
        val bytes = PdfBoxEngine.render(context, spec)
        assertValidPdf(bytes)
        PDDocument.load(bytes).use { doc ->
            assertTrue("Expected multi-page statement", doc.numberOfPages >= 2)
        }
        val text = PdfTextLayerExtractor.extract(bytes)
        assertTrue(text.contains("LD-1"))
        assertTrue(text.contains("LD-55"))
        assertTrue(text.contains("$99,000.00"))
    }

    @Test
    fun loadDetailPdf_rendersStopsPenaltiesBrokerAndTonu() {
        val load = sampleLoad(tripId = "DET-777", rateCents = 245_000L).copy(
            broker = "TQL Logistics",
            deadheadMiles = 45.0,
            stops = listOf(
                Stop(
                    id = 1,
                    loadId = "load-1",
                    stopNumber = 1,
                    type = StopType.PU,
                    puNumber = "PU-554",
                    note = "Check in at gate B",
                    scheduledTime = "2026-12-10 08:00",
                    timezone = "EST",
                    facilityCode = "FAC1",
                    fullAddress = "100 Main St, Newark, NJ",
                    city = "Newark",
                    state = "NJ",
                    zip = "07102",
                ),
            ),
            penalties = listOf(Penalty(1, "load-1", "Late fee", Money.fromCents(15_000L))),
        )
        val bytes = PdfBoxEngine.render(context, LoadDetailPdfMapper.build(context, load, "2026-12-21"))
        assertValidPdf(bytes)
        val text = PdfTextLayerExtractor.extract(bytes)
        assertTrue(text.contains("DET-777"))
        assertTrue(text.contains("TQL Logistics"))
        assertTrue(text.contains("PU-554"))
        assertTrue(text.contains("Late fee"))
        assertTrue(text.contains("$2,450.00"))
    }

    private fun assertValidPdf(bytes: ByteArray) {
        assertTrue("PDF too short", bytes.size > 100)
        val header = String(bytes.copyOfRange(0, 5), Charsets.US_ASCII)
        assertTrue("Expected %PDF- header, got $header", header == "%PDF-")
    }

    private fun sampleLoad(
        id: String = "load-1",
        tripId: String = "TRIP-100",
        rateCents: Long = 240_000L,
    ): Load = Load(
        id = id,
        tripId = tripId,
        date = "2026-12-10",
        totalRate = Money.fromCents(rateCents),
        totalMiles = 800.0,
        pointA = "Newark, NJ",
        pointB = "Chicago, IL",
        puCount = 1,
        delCount = 1,
        weekNumber = 50,
        year = 2026,
        rawMessage = "",
        parsedAt = 1_765_000_000_000L,
        updatedAt = 1_765_000_000_000L,
        equipmentType = EquipmentType.DRY_VAN,
    )

    private fun sampleAnalyticsLabels(ownerName: String): AnalyticsExportLabels = AnalyticsExportLabels(
        appName = "TruckoRig",
        title = "My Numbers",
        period = "Period",
        periodLine = "December 2026",
        summarySection = "Summary",
        totalLoads = "Total loads",
        totalGross = "Total gross",
        totalMiles = "Total miles",
        avgRpm = "Avg RPM",
        avgPerLoad = "Avg per load",
        bestWeek = "Best week",
        financeSection = "Finance",
        paycheck = "Paycheck",
        diesel = "Diesel",
        gallons = "Gallons",
        avgPrice = "Avg price",
        savings = "Savings",
        weeklySection = "Weekly",
        weekColumn = "Week",
        yearColumn = "Year",
        amountColumn = "Amount",
        milesColumn = "Miles",
        loadsColumn = "Loads",
        routesSection = "Top Routes",
        routeColumn = "Route",
        rpmColumn = "RPM",
        dailySection = "By Weekday",
        dayColumn = "Day",
        empty = "No data",
        ownerLabel = "Driver",
        ownerName = ownerName,
    )
}
