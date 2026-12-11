package com.truckerload.domain.tax

import com.truckerload.domain.finance.FinLoad
import com.truckerload.domain.finance.FinPaycheck
import com.truckerload.domain.finance.FinanceRecords
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

/**
 * Runs every case in `src/test/resources/tax_engine_vectors_v1.json` with 0-cent tolerance.
 * iOS copies the same file byte for byte.
 */
class TaxEngineVectorsTest {

    private val root = JSONObject(
        checkNotNull(javaClass.classLoader?.getResourceAsStream("tax_engine_vectors_v1.json"))
            .bufferedReader()
            .readText(),
    )

    private fun cases(op: String): List<JSONObject> {
        val all = root.getJSONArray("cases")
        return (0 until all.length()).map { all.getJSONObject(it) }.filter { it.getString("op") == op }
    }

    @Test
    fun tables_matchBundledTables() {
        val rows = root.getJSONArray("tables")
        assertEquals(TaxTables.all.size, rows.length())
        for (i in 0 until rows.length()) {
            val row = rows.getJSONObject(i)
            val t = TaxTables.tableFor(row.getInt("year"), FilingStatus.fromKey(row.getString("filingStatus")))
            assertEquals(row.getLong("standardDeductionCents"), t.standardDeductionCents)
            assertEquals(row.getLong("oasdiWageBaseCents"), t.oasdiWageBaseCents)
            assertEquals(row.getLong("addlMedicareThresholdCents"), t.addlMedicareThresholdCents)
            val b = row.getJSONArray("brackets")
            assertEquals(t.brackets.size, b.length())
            t.brackets.forEachIndexed { j, br ->
                val o = b.getJSONObject(j)
                assertEquals(if (o.isNull("upToCents")) null else o.getLong("upToCents"), br.upToCents)
                assertEquals(o.getInt("rateBp"), br.rateBp)
            }
        }
    }

    @Test
    fun estimate_cases() {
        val rows = cases("estimate")
        assertTrue(rows.size >= 20)
        rows.forEach { c ->
            val i = c.getJSONObject("input")
            val r = TaxEngine.estimate(
                TaxInput(
                    year = i.getInt("year"),
                    filingStatus = FilingStatus.fromKey(i.optString("status", "single")),
                    driverType = DriverType.fromKey(i.optString("driver", "owner_operator_leased"))!!,
                    incomeCents = i.optLong("income"),
                    fuelCents = i.optLong("fuel"),
                    maintenanceCents = i.optLong("maint"),
                    otherExpensesCents = i.optLong("other"),
                    perDiemCents = i.optLong("perDiem"),
                ),
            )
            val e = c.getJSONObject("expect")
            val id = c.getString("id")
            assertEquals(id, e.getInt("tableYear"), r.tableYear)
            assertEquals(id, e.getBoolean("usesLatestTable"), r.usesLatestTable)
            assertEquals(id, e.getBoolean("summaryOnly"), r.summaryOnly)
            val actual = mapOf(
                "deductionsCents" to r.deductionsCents,
                "scheduleCProfitCents" to r.scheduleCProfitCents,
                "seEarningsCents" to r.seEarningsCents,
                "oasdiCents" to r.oasdiCents,
                "medicareCents" to r.medicareCents,
                "addlMedicareCents" to r.addlMedicareCents,
                "seTaxCents" to r.seTaxCents,
                "halfSeDeductionCents" to r.halfSeDeductionCents,
                "standardDeductionCents" to r.standardDeductionCents,
                "taxableIncomeCents" to r.taxableIncomeCents,
                "federalIncomeTaxCents" to r.federalIncomeTaxCents,
                "totalEstimatedTaxCents" to r.totalEstimatedTaxCents,
            )
            actual.forEach { (k, v) -> assertEquals("$id.$k", e.getLong(k), v) }
        }
    }

    @Test
    fun bracketTax_cases() {
        cases("bracketTax").forEach { c ->
            val i = c.getJSONObject("input")
            val table = TaxTables.tableFor(i.getInt("year"), FilingStatus.fromKey(i.getString("status")))
            assertEquals(
                c.getString("id"),
                c.getJSONObject("expect").getLong("federalIncomeTaxCents"),
                TaxEngine.bracketTaxCents(i.getLong("taxableCents"), table.brackets),
            )
        }
    }

    @Test
    fun perDiem_cases() {
        cases("perDiemTotals").forEach { c ->
            val dates = c.getJSONObject("input").getJSONArray("dates").strings().map(LocalDate::parse)
            val t = TaxEngine.perDiemTotals(dates)
            val e = c.getJSONObject("expect")
            assertEquals(c.getString("id"), e.getInt("days"), t.days)
            assertEquals(c.getString("id"), e.getLong("fullCents"), t.fullCents)
            assertEquals(c.getString("id"), e.getLong("deductibleCents"), t.deductibleCents)
        }
        cases("perDiemDays").forEach { c ->
            val i = c.getJSONObject("input")
            val ivs = i.getJSONArray("intervals").objects().map {
                TaxEngine.DutyInterval(LocalDate.parse(it.getString("start")), LocalDate.parse(it.getString("end")))
            }
            val days = TaxEngine.perDiemDays(ivs, i.getInt("year"), LocalDate.parse(i.getString("today")))
            val e = c.getJSONObject("expect")
            assertEquals(c.getString("id"), e.getJSONArray("dates").strings(), days.sorted().map { it.toString() })
            assertEquals(c.getString("id"), e.getLong("deductibleCents"), TaxEngine.perDiemTotals(days).deductibleCents)
        }
    }

    @Test
    fun dueDate_cases() {
        cases("dueDate").forEach { c ->
            val i = c.getJSONObject("input")
            assertEquals(
                c.getString("id"),
                c.getJSONObject("expect").getString("date"),
                QuarterlyTaxDates.dueDate(i.getInt("taxYear"), i.getInt("quarter")).toString(),
            )
        }
        cases("nextDue").forEach { c ->
            val n = QuarterlyTaxDates.next(LocalDate.parse(c.getJSONObject("input").getString("today")))
            val e = c.getJSONObject("expect")
            assertEquals(c.getString("id"), e.getInt("taxYear"), n.taxYear)
            assertEquals(c.getString("id"), e.getInt("quarter"), n.quarter)
            assertEquals(c.getString("id"), e.getString("date"), n.date.toString())
            assertEquals(c.getString("id"), e.getInt("daysUntil"), n.daysUntil)
        }
    }

    @Test
    fun income_cases() {
        cases("income").forEach { c ->
            val i = c.getJSONObject("input")
            val records = FinanceRecords(
                loads = i.getJSONArray("loads").objects().map {
                    FinLoad(
                        id = it.getString("id"),
                        tripId = it.getString("id"),
                        loadDate = it.getString("loadDate"),
                        deliveryDate = if (it.isNull("deliveryDate")) null else it.getString("deliveryDate"),
                        rateCents = it.getLong("rateCents"),
                        loadedMiles = it.getDouble("loadedMiles"),
                        penaltiesCents = it.getLong("penaltiesCents"),
                    )
                },
                paychecks = i.getJSONArray("paychecks").objects().map {
                    FinPaycheck(
                        id = it.getString("id"),
                        weekEndDate = it.getString("weekEndDate"),
                        netCents = it.getLong("netCents"),
                        grossCents = if (it.isNull("grossCents")) null else it.getLong("grossCents"),
                        depositDate = it.optStringOrNull("depositDate"),
                        settlementDate = it.optStringOrNull("settlementDate"),
                    )
                },
            )
            val r = TaxIncomeRules.income(
                records,
                i.getInt("year"),
                DriverType.fromKey(i.getString("driverType"))!!,
                i.getBoolean("allowNetFallback"),
            )
            val e = c.getJSONObject("expect")
            val id = c.getString("id")
            assertEquals(id, e.getLong("incomeCents"), r.incomeCents)
            assertEquals(id, e.getInt("paycheckCount"), r.paycheckCount)
            assertEquals(id, e.getLong("paychecksGrossCents"), r.paychecksGrossCents)
            assertEquals(id, e.getLong("paychecksNetCents"), r.paychecksNetCents)
            assertEquals(id, e.getInt("missingGrossCount"), r.missingGrossCount)
            assertEquals(id, e.getLong("missingGrossNetCents"), r.missingGrossNetCents)
            assertEquals(id, e.getBoolean("netFallbackUsed"), r.netFallbackUsed)
            assertEquals(id, e.getLong("loadGrossCents"), r.loadGrossCents)
            assertEquals(id, e.getLong("loadPenaltiesCents"), r.loadPenaltiesCents)
        }
        cases("inferDriverType").forEach { c ->
            val i = c.getJSONObject("input")
            assertEquals(
                c.getString("id"),
                c.getJSONObject("expect").getString("driverType"),
                DriverType.inferred(i.getBoolean("hasLoads"), i.getBoolean("hasPaychecks")).key,
            )
        }
    }

    @Test
    fun yearShift_cases() {
        cases("yearShifts").forEach { c ->
            val i = c.getJSONObject("input")
            val records = FinanceRecords(paychecks = i.getJSONArray("paychecks").objects().map(::paycheck))
            val r = TaxIncomeRules.yearShifts(records, i.getInt("year"))
            val e = c.getJSONObject("expect")
            val id = c.getString("id")
            assertEquals(id, e.getInt("movedInCount"), r.movedInCount)
            assertEquals(id, e.getLong("movedInCents"), r.movedInCents)
            assertEquals(id, e.getInt("movedOutCount"), r.movedOutCount)
            assertEquals(id, e.getLong("movedOutCents"), r.movedOutCents)
        }
    }

    @Test
    fun quarterlyPlan_cases() {
        val rows = cases("quarterlyPlan")
        assertTrue(rows.size >= 8)
        rows.forEach { c ->
            val i = c.getJSONObject("input")
            val plan = TaxQuarterlyPlanner.plan(
                taxYear = i.getInt("taxYear"),
                mode = QuarterlyMode.fromKey(i.getString("mode")),
                ytdTaxCents = i.getLong("ytdTaxCents"),
                priorYearTaxCents = if (i.isNull("priorYearTaxCents")) null else i.getLong("priorYearTaxCents"),
                priorYearHighAgi = i.getBoolean("priorYearHighAgi"),
                payments = i.getJSONArray("payments").objects().map {
                    TaxPayment(
                        id = it.getString("id"),
                        taxYear = it.getInt("taxYear"),
                        quarter = it.getInt("quarter"),
                        amountCents = it.getLong("amountCents"),
                        paidDate = it.getString("paidDate"),
                    )
                },
                today = LocalDate.parse(i.getString("today")),
            )
            val e = c.getJSONObject("expect")
            val id = c.getString("id")
            assertEquals(id, e.getLong("targetCents"), plan.targetCents)
            assertEquals(id, e.getLong("paidCents"), plan.paidCents)
            assertEquals(id, e.getLong("remainingCents"), plan.remainingCents)
            assertEquals(id, e.getBoolean("notRequired"), plan.notRequired)
            assertEquals(id, e.getBoolean("missingPriorYear"), plan.missingPriorYear)
            val qs = e.getJSONArray("quarters").objects()
            qs.forEachIndexed { k, q ->
                val a = plan.quarters[k]
                assertEquals("$id.q${k + 1}", q.getString("dueDate"), a.dueDate.toString())
                assertEquals("$id.q${k + 1}", q.getLong("installmentCents"), a.installmentCents)
                assertEquals("$id.q${k + 1}", q.getLong("paidCents"), a.paidCents)
                assertEquals("$id.q${k + 1}", q.getLong("owedCents"), a.owedCents)
                assertEquals("$id.q${k + 1}", q.getString("status"), a.status.name)
            }
        }
    }

    private fun paycheck(it: JSONObject) = FinPaycheck(
        id = it.getString("id"),
        weekEndDate = it.getString("weekEndDate"),
        netCents = it.getLong("netCents"),
        grossCents = if (it.isNull("grossCents")) null else it.getLong("grossCents"),
        depositDate = it.optStringOrNull("depositDate"),
        settlementDate = it.optStringOrNull("settlementDate"),
    )

    private fun JSONObject.optStringOrNull(key: String): String? = if (isNull(key)) null else getString(key)

    private fun JSONArray.strings(): List<String> = (0 until length()).map { getString(it) }

    private fun JSONArray.objects(): List<JSONObject> = (0 until length()).map { getJSONObject(it) }
}
