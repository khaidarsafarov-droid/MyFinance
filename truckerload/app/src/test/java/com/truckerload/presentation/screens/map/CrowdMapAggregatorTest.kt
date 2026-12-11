package com.truckerload.presentation.screens.map

import com.truckerload.domain.crowd.CrowdRateReport
import com.truckerload.domain.crowd.CrowdRateSource
import com.truckerload.domain.model.EquipmentType
import com.truckerload.domain.model.Load
import com.truckerload.domain.money.Money
import com.truckerload.presentation.components.StateRating
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.TimeUnit

class CrowdMapAggregatorTest {

    private val now = 1_774_800_000_000L // fixed

    @Test
    fun reportsFromLoads_buildsLaneWithinWeek() {
        val load = sampleLoad(
            id = "1",
            pointA = "Seattle, WA",
            pointB = "Portland, OR",
            rate = 1200.0,
            miles = 400.0,
            parsedAt = now - TimeUnit.DAYS.toMillis(2),
        )
        val reports = CrowdMapAggregator.reportsFromLoads(listOf(load), nowMillis = now)
        assertEquals(1, reports.size)
        assertEquals("WA", reports[0].fromState)
        assertEquals("OR", reports[0].toState)
        assertEquals(Money.fromDollars(3.0), reports[0].rpm)
        assertEquals(CrowdRateSource.ME, reports[0].source)
        assertEquals("anon:0", reports[0].id)
        assertFalse(reports[0].id.contains(load.id))
        assertFalse(reports[0].id.contains(load.tripId))
    }

    @Test
    fun reportsFromLoads_skipsOlderThanWeek() {
        val load = sampleLoad(
            id = "old",
            pointA = "Dallas, TX",
            pointB = "Austin, TX",
            rate = 800.0,
            miles = 200.0,
            parsedAt = now - TimeUnit.DAYS.toMillis(10),
        )
        assertTrue(CrowdMapAggregator.reportsFromLoads(listOf(load), nowMillis = now).isEmpty())
    }

    @Test
    fun filterMeOnly_dropsNetwork() {
        val reports = listOf(
            CrowdRateReport("m", "WA", "OR", Money.fromDollars(2.5), Money.fromDollars(1000.0), 400.0, now, CrowdRateSource.ME),
            CrowdRateReport("n", "TX", "OK", Money.fromDollars(2.2), Money.fromDollars(900.0), 400.0, now, CrowdRateSource.NETWORK),
        )
        val me = CrowdMapAggregator.filterMeOnly(reports)
        assertEquals(1, me.size)
        assertEquals(CrowdRateSource.ME, me[0].source)
    }

    @Test
    fun stateSummary_listsRecentOutbound() {
        val reports = listOf(
            CrowdRateReport(
                "1",
                "WA",
                "OR",
                Money.fromDollars(2.9),
                Money.fromDollars(1160.0),
                400.0,
                now - TimeUnit.HOURS.toMillis(3),
                CrowdRateSource.ME,
            ),
            CrowdRateReport(
                "2",
                "WA",
                "CA",
                Money.fromDollars(2.5),
                Money.fromDollars(1250.0),
                500.0,
                now - TimeUnit.DAYS.toMillis(2),
                CrowdRateSource.ME,
            ),
            CrowdRateReport("3", "OR", "WA", Money.fromDollars(3.0), Money.fromDollars(900.0), 300.0, now, CrowdRateSource.ME),
        )
        val summary = CrowdMapAggregator.stateSummary(reports, "WA")
        assertEquals(2, summary.outboundTrips)
        assertEquals(2, summary.recent.size)
        assertEquals("OR", summary.recent[0].toState) // newest first
        assertTrue(summary.avgOutboundRpm.isPositive())
    }

    @Test
    fun heatmap_marksOutboundState() {
        val reports = listOf(
            CrowdRateReport("1", "WA", "OR", Money.fromDollars(3.0), Money.fromDollars(1200.0), 400.0, now, CrowdRateSource.ME),
        )
        val metrics = CrowdMapAggregator.heatmapFromOutbound(reports)
        val wa = metrics.first { it.code == "WA" }
        assertEquals(1, wa.trips)
        assertEquals(3.0, wa.revenuePerMile, 0.01)
        assertTrue(wa.rating != StateRating.NO_DATA)
        val or = metrics.first { it.code == "OR" }
        assertEquals(0, or.trips)
    }

    @Test
    fun reportsFromLoads_keepsMonthWindow() {
        val load = sampleLoad(
            id = "month",
            pointA = "Dallas, TX",
            pointB = "Austin, TX",
            rate = 800.0,
            miles = 200.0,
            parsedAt = now - TimeUnit.DAYS.toMillis(20),
        )
        assertEquals(
            1,
            CrowdMapAggregator.reportsFromLoads(
                listOf(load),
                nowMillis = now,
                windowMs = java.util.concurrent.TimeUnit.DAYS.toMillis(30),
            ).size,
        )
        assertTrue(
            CrowdMapAggregator.reportsFromLoads(
                listOf(load),
                nowMillis = now,
                windowMs = java.util.concurrent.TimeUnit.DAYS.toMillis(7),
            ).isEmpty(),
        )
    }

    @Test
    fun reportsFromLoads_yearIncludesOlderTrips() {
        val load = sampleLoad(
            id = "year",
            pointA = "Miami, FL",
            pointB = "Orlando, FL",
            rate = 900.0,
            miles = 250.0,
            parsedAt = now - TimeUnit.DAYS.toMillis(200),
        )
        assertEquals(
            1,
            CrowdMapAggregator.reportsFromLoads(
                listOf(load),
                nowMillis = now,
                windowMs = java.util.concurrent.TimeUnit.DAYS.toMillis(365),
            ).size,
        )
        assertTrue(
            CrowdMapAggregator.reportsFromLoads(
                listOf(load),
                nowMillis = now,
                windowMs = java.util.concurrent.TimeUnit.DAYS.toMillis(30),
            ).isEmpty(),
        )
    }

    @Test
    fun reportsFromLoads_copiesEquipmentType() {
        val load = sampleLoad(
            id = "eq",
            pointA = "Seattle, WA",
            pointB = "Portland, OR",
            rate = 1200.0,
            miles = 400.0,
            parsedAt = now - TimeUnit.DAYS.toMillis(1),
            equipmentType = EquipmentType.REEFER,
        )
        val reports = CrowdMapAggregator.reportsFromLoads(listOf(load), nowMillis = now)
        assertEquals(EquipmentType.REEFER, reports.single().equipmentType)
        val sample = CrowdMapAggregator.toAnonymizedSample(reports.single(), week = 31, year = 2026)
        assertEquals("WA", sample.fromState)
        assertEquals(EquipmentType.REEFER, sample.equipmentType)
        assertEquals(3.0, sample.rpm, 0.01)
    }

    @Test
    fun heatmap_aggregatesMixedEquipmentInState() {
        val reports = listOf(
            CrowdRateReport(
                "a", "WA", "OR", Money.fromDollars(2.0), Money.fromDollars(800.0), 400.0, now, CrowdRateSource.ME,
                equipmentType = EquipmentType.DRY_VAN,
            ),
            CrowdRateReport(
                "b", "WA", "OR", Money.fromDollars(4.0), Money.fromDollars(1600.0), 400.0, now, CrowdRateSource.ME,
                equipmentType = EquipmentType.REEFER,
            ),
        )
        val metrics = CrowdMapAggregator.heatmapFromOutbound(reports)
        val wa = metrics.first { it.code == "WA" }
        assertEquals(2, wa.trips)
        assertEquals(3.0, wa.revenuePerMile, 0.01)
        assertTrue(wa.rating != StateRating.NO_DATA)
    }

    @Test
    fun reportsFromLoads_usesTripDateNotALaterEdit() {
        val load = sampleLoad(
            id = "old-date",
            pointA = "Dallas, TX",
            pointB = "Austin, TX",
            rate = 800.0,
            miles = 200.0,
            parsedAt = now - TimeUnit.DAYS.toMillis(2),
        ).copy(date = "2020-01-15", updatedAt = now)
        assertTrue(CrowdMapAggregator.reportsFromLoads(listOf(load), nowMillis = now).isEmpty())
    }

    @Test
    fun reportsFromLoads_keepsLoadWhenOneStateIsValid() {
        val load = sampleLoad(
            id = "one-state",
            pointA = "Dallas, TX",
            pointB = "Somewhere",
            rate = 800.0,
            miles = 200.0,
            parsedAt = now - TimeUnit.DAYS.toMillis(1),
        )
        val reports = CrowdMapAggregator.reportsFromLoads(listOf(load), nowMillis = now)
        assertEquals(1, reports.size)
        assertEquals("TX", reports[0].fromState)
        assertEquals("", reports[0].toState)
        assertEquals(load.totalRate, reports[0].rate)
    }

    @Test
    fun reportsFromLoads_keepsCrossBorderLoadWhenOneStateIsUs() {
        val load = sampleLoad(
            id = "border",
            pointA = "Toronto, ON",
            pointB = "Miami, FL",
            rate = 2100.0,
            miles = 1400.0,
            parsedAt = now - TimeUnit.DAYS.toMillis(1),
        )
        val reports = CrowdMapAggregator.reportsFromLoads(listOf(load), nowMillis = now)
        assertEquals(1, reports.size)
        assertEquals("ON", reports[0].fromState)
        assertEquals("FL", reports[0].toState)
    }

    @Test
    fun reportsFromLoads_grossEqualsTotalRateNotRoundedRpmTimesMiles() {
        val load = sampleLoad(
            id = "gross",
            pointA = "Dallas, TX",
            pointB = "Austin, TX",
            rate = 3006.0,
            miles = 1200.0,
            parsedAt = now - TimeUnit.DAYS.toMillis(1),
        )
        val report = CrowdMapAggregator.reportsFromLoads(listOf(load), nowMillis = now).single()
        val roundedRpmTimesMiles = Money.fromDollars(3006.0 / 1200.0).scaledBy(1200.0)
        assertEquals(load.totalRate, report.rate)
        assertTrue(report.rate != roundedRpmTimesMiles)
        val tx = CrowdMapAggregator.heatmapFromOutbound(listOf(report)).first { it.code == "TX" }
        assertEquals(3006.0, tx.revenue, 0.001)
    }

    private fun sampleLoad(
        id: String,
        pointA: String,
        pointB: String,
        rate: Double,
        miles: Double,
        parsedAt: Long,
        equipmentType: EquipmentType? = null,
    ) = Load(
        id = id,
        tripId = "T-$id",
        date = java.time.Instant.ofEpochMilli(parsedAt)
            .atZone(java.time.ZoneOffset.UTC)
            .toLocalDate()
            .toString(),
        totalRate = Money.fromDollars(rate),
        totalMiles = miles,
        pointA = pointA,
        pointB = pointB,
        puCount = 1,
        delCount = 1,
        weekNumber = 31,
        year = 2026,
        rawMessage = "SECRET MESSAGE",
        parsedAt = parsedAt,
        updatedAt = parsedAt,
        equipmentType = equipmentType,
    )
}
