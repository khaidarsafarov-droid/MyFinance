package com.truckerload.domain.tax

import com.truckerload.domain.model.analytics.AnalyticsFilter
import com.truckerload.domain.model.analytics.AnalyticsPeriod
import com.truckerload.utils.formatUsOrderWeekRange
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.util.Locale

/**
 * Golden numbers shared with the iOS port. The cases live in
 * `src/test/resources/p0_06_finance_cases.json` so XCTest can copy the same file.
 * Tax tables, brackets and estimates moved to `tax_engine_vectors_v1.json` ([TaxEngineVectorsTest]).
 */
class TaxEstimatorIosParityTest {

    private val root: JSONObject = JSONObject(
        checkNotNull(javaClass.classLoader?.getResourceAsStream("p0_06_finance_cases.json"))
            .bufferedReader()
            .readText(),
    )

    private val tolerance = 0.02

    @Test
    fun quarterlyDates_matchSharedJson() {
        root.getJSONArray("quarterly").forEachObject { row ->
            if (row.has("today")) {
                val next = QuarterlyTaxDates.next(LocalDate.parse(row.getString("today")))
                assertEquals(row.getInt("quarter"), next.quarter)
                assertEquals(LocalDate.parse(row.getString("date")), next.date)
                if (row.has("daysUntil")) {
                    assertEquals(row.getInt("daysUntil"), next.daysUntil)
                }
            }
            if (row.has("nominal")) {
                assertEquals(
                    LocalDate.parse(row.getString("businessDay")),
                    QuarterlyTaxDates.businessDayOnOrAfter(LocalDate.parse(row.getString("nominal"))),
                )
            }
        }
    }

    @Test
    fun perDiemAmounts_matchSharedJson() {
        root.getJSONArray("perDiem").forEachObject { row ->
            if (row.has("dailyRate")) {
                assertEquals(row.getDouble("dailyRate"), PerDiemCalculator.DAILY_RATE, 0.0)
                assertEquals(row.getDouble("deductibleShare"), PerDiemCalculator.DEDUCTIBLE_SHARE, 0.0)
            }
            if (row.has("dayCount")) {
                val days = row.getInt("dayCount")
                assertEquals(row.getDouble("fullAmount"), PerDiemCalculator.amount(days), tolerance)
                assertEquals(row.getDouble("deductibleAmount"), PerDiemCalculator.deductibleAmount(days), tolerance)
            }
        }
    }

    @Test
    fun perDiemOverrides_matchSharedJson() {
        root.getJSONArray("perDiemOverrides").forEachObject { row ->
            val effective = PerDiemDayOverrides.apply(
                row.getJSONArray("auto").toStringSet(),
                PerDiemOverrideSnapshot(
                    included = row.getJSONArray("included").toStringSet(),
                    excluded = row.getJSONArray("excluded").toStringSet(),
                ),
            )
            assertEquals(row.getJSONArray("effective").toStringSet(), effective)
        }
        root.getJSONArray("perDiemToggle").forEachObject { row ->
            assertEquals(
                PerDiemOverrideMutation.valueOf(row.getString("mutation")),
                PerDiemDayOverrides.mutationForToggle(
                    isoDate = row.getString("iso"),
                    autoDates = row.getJSONArray("auto").toStringSet(),
                    effectiveDates = row.getJSONArray("effective").toStringSet(),
                ),
            )
        }
    }

    @Test
    fun analyticsFilter_matchesSharedJson() {
        root.getJSONArray("analyticsFilter").forEachObject { row ->
            var filter = AnalyticsFilter.DEFAULT
            row.getJSONArray("steps").forEachObject { step ->
                filter = when (step.getString("op")) {
                    "preset" -> filter.selectPreset(AnalyticsPeriod.valueOf(step.getString("preset")))
                    "year" -> filter.selectYear(step.getInt("year"))
                    "month" -> filter.selectMonth(step.getInt("month"))
                    "week" -> filter.selectWeek(step.getInt("week"), step.getInt("weekYear"))
                    else -> error("unknown step ${step.getString("op")}")
                }
            }
            if (row.has("preset")) {
                val preset = row.opt("preset")
                if (preset == null || preset == JSONObject.NULL) {
                    assertNull(filter.preset)
                } else {
                    assertEquals(AnalyticsPeriod.valueOf(preset as String), filter.preset)
                }
            }
            if (row.has("isCalendar")) assertEquals(row.getBoolean("isCalendar"), filter.isCalendar)
            if (row.has("exportKey")) assertEquals(row.getString("exportKey"), filter.exportKey())
            if (row.has("year")) assertNullableInt(row, "year", filter.year)
            if (row.has("month")) assertNullableInt(row, "month", filter.month)
            if (row.has("weekNumber")) assertNullableInt(row, "weekNumber", filter.weekNumber)
            if (row.has("weekYear")) assertNullableInt(row, "weekYear", filter.weekYear)
        }
    }

    @Test
    fun weekRange_usesUsOrderInTheActiveLocale() {
        root.getJSONArray("weekRanges").forEachObject { row ->
            val label = formatUsOrderWeekRange(
                row.getString("start"),
                row.getString("end"),
                Locale.forLanguageTag(row.getString("locale")),
            )
            assertEquals(row.getString("label"), label)
        }
        val russian = formatUsOrderWeekRange("2026-10-18", "2026-10-24", Locale.forLanguageTag("ru"))
        val english = formatUsOrderWeekRange("2026-10-18", "2026-10-24", Locale.US)
        assertFalse(russian.contains("2026"))
        assertTrue(russian.indexOf("18") < russian.indexOf("24"))
        assertFalse(russian.startsWith("18"))
        assertTrue(russian != english)
    }

    private fun assertNullableInt(row: JSONObject, key: String, actual: Int?) {
        val value = row.opt(key)
        if (value == null || value == JSONObject.NULL) {
            assertNull(actual)
        } else {
            assertEquals((value as Number).toInt(), actual)
        }
    }

    private fun JSONArray.toStringSet(): Set<String> = buildSet {
        for (index in 0 until length()) add(getString(index))
    }

    private fun JSONArray.forEachObject(block: (JSONObject) -> Unit) {
        for (index in 0 until length()) block(getJSONObject(index))
    }
}
