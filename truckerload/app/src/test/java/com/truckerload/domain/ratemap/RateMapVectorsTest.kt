@file:Suppress("ktlint")

package com.truckerload.domain.ratemap

import com.truckerload.domain.finance.DateWindow
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.DayOfWeek
import java.time.LocalDate

/** Runs every case in `src/test/resources/rate_map_vectors_v1.json` exactly; iOS copies the same file. */
class RateMapVectorsTest {

    private val root = JSONObject(
        checkNotNull(javaClass.classLoader?.getResourceAsStream("rate_map_vectors_v1.json")).bufferedReader().readText(),
    )

    private fun cases(op: String): List<JSONObject> {
        val all = root.getJSONArray("cases")
        return (0 until all.length()).map { all.getJSONObject(it) }.filter { it.getString("op") == op }
    }

    private fun JSONObject.optLongOrNull(key: String): Long? = if (isNull(key)) null else getLong(key)

    private fun JSONObject.optStr(key: String): String? = if (isNull(key)) null else getString(key)

    @Test
    fun compute_cases() {
        val rows = cases("compute")
        assertTrue(rows.size >= 10)
        rows.forEach { c ->
            val name = c.getString("name")
            val i = c.getJSONObject("input")
            val arr = i.getJSONArray("loads")
            val loads = (0 until arr.length()).map { arr.getJSONObject(it) }.map {
                RateMapLoad(
                    id = it.getString("id"),
                    businessDate = it.getString("businessDate"),
                    originState = it.optStr("originState"),
                    destState = it.optStr("destState"),
                    rateCents = it.getLong("rateCents"),
                    loadedMiles = it.getDouble("loadedMiles"),
                    deadheadMiles = it.getDouble("deadheadMiles"),
                )
            }
            val r = RateMapEngine.compute(
                loads,
                RateMapDirection.fromKey(i.getString("direction")),
                RateMapMilesBasis.fromKey(i.getString("milesBasis")),
                DateWindow(LocalDate.parse(i.getString("start")), LocalDate.parse(i.getString("end"))),
            )
            val e = c.getJSONObject("expected")
            assertEquals(name, e.getInt("tripCount"), r.tripCount)
            assertEquals(name, e.getInt("excludedCount"), r.excludedCount)
            assertEquals(name, e.getLong("rateCents"), r.rateCents)
            assertEquals(name, e.optLongOrNull("allMilesRpmCents"), r.allMilesRpmCents)
            assertEquals(name, e.optLongOrNull("loadedRpmCents"), r.loadedRpmCents)
            assertEquals(name, e.optLongOrNull("averageRpmCents"), r.averageRpmCents)
            val states = e.getJSONArray("states")
            assertEquals(name, states.length(), r.states.size)
            r.states.forEachIndexed { j, s ->
                val o = states.getJSONObject(j)
                val tag = "$name/${o.getString("code")}"
                assertEquals(tag, o.getString("code"), s.code)
                assertEquals(tag, o.getInt("trips"), s.trips)
                assertEquals(tag, o.getLong("rateCents"), s.rateCents)
                assertEquals(tag, o.getDouble("loadedMiles"), s.loadedMiles, 0.0)
                assertEquals(tag, o.getDouble("deadheadMiles"), s.deadheadMiles, 0.0)
                assertEquals(tag, o.optLongOrNull("allMilesRpmCents"), s.allMilesRpmCents)
                assertEquals(tag, o.optLongOrNull("loadedRpmCents"), s.loadedRpmCents)
                assertEquals(tag, o.getString("rating"), s.rating.key)
                assertEquals(tag, o.getInt("deltaPercent"), s.deltaPercent)
            }
        }
    }

    @Test
    fun choosePeriod_cases() {
        val rows = cases("choosePeriod")
        assertTrue(rows.size >= 5)
        rows.forEach { c ->
            val i = c.getJSONObject("input")
            val counts = i.getJSONObject("counts")
            val chosen = RateMapEngine.choosePeriod(RateMapPeriod.fromKey(i.getString("requested"))) { counts.optInt(it.key, 0) }
            assertEquals(c.getString("name"), c.getJSONObject("expected").getString("period"), chosen.key)
        }
    }

    @Test
    fun periodWindow_cases() {
        val rows = cases("periodWindow")
        assertTrue(rows.size >= 9)
        rows.forEach { c ->
            val i = c.getJSONObject("input")
            val ws = when (i.getString("weekStart")) {
                "sunday" -> DayOfWeek.SUNDAY
                "saturday" -> DayOfWeek.SATURDAY
                else -> DayOfWeek.MONDAY
            }
            val w = RateMapEngine.window(
                RateMapPeriod.fromKey(i.getString("period")),
                LocalDate.parse(i.getString("today")),
                ws,
                i.optStr("earliest")?.let(LocalDate::parse),
                i.optStr("latest")?.let(LocalDate::parse),
            )
            val e = c.getJSONObject("expected")
            assertEquals(c.getString("name"), e.getString("start"), w.startIso)
            assertEquals(c.getString("name"), e.getString("end"), w.endIso)
        }
    }

    @Test
    fun crossBorder_neverSwapsDirection() {
        val load = RateMapLoad("q", "2026-02-02", "QC", "NY", 100_000L, 500.0)
        assertEquals(null, RateMapEngine.stateOf(load, RateMapDirection.OUTBOUND))
        assertEquals("NY", RateMapEngine.stateOf(load, RateMapDirection.INBOUND))
    }
}
