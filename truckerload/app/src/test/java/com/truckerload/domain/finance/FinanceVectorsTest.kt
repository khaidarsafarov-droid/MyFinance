package com.truckerload.domain.finance

import com.google.gson.Gson
import com.google.gson.JsonObject
import com.truckerload.data.backup.BackupMiscExpense
import com.truckerload.data.local.toDomain
import com.truckerload.domain.finance.FinanceVectorJson.assertFields
import com.truckerload.domain.finance.FinanceVectorJson.assertValue
import com.truckerload.domain.finance.FinanceVectorJson.date
import com.truckerload.domain.finance.FinanceVectorJson.dbl
import com.truckerload.domain.finance.FinanceVectorJson.fields
import com.truckerload.domain.finance.FinanceVectorJson.long
import com.truckerload.domain.finance.FinanceVectorJson.obj
import com.truckerload.domain.finance.FinanceVectorJson.objects
import com.truckerload.domain.finance.FinanceVectorJson.records
import com.truckerload.domain.finance.FinanceVectorJson.str
import com.truckerload.domain.finance.FinanceVectorJson.wsd
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.ZoneId

/**
 * Runs every case of the shared `finance_test_vectors.json` (byte-identical to the iOS copy)
 * against the Android finance engine. An unknown op fails the test.
 */
class FinanceVectorsTest {

    private val root = FinanceVectorJson.load()
    private val cases = root.getAsJsonArray("cases").map { it.asJsonObject }

    @Test
    fun schemaAndCaseCount() {
        assertEquals("truckorig.finance-test-vectors.v1", root.str("schema"))
        assertEquals(EXPECTED_CASES, cases.size)
    }

    @Test
    fun everyVectorPasses() {
        val failures = mutableListOf<String>()
        cases.forEach { c ->
            val id = c.str("id").orEmpty()
            runCatching { run(c.str("op").orEmpty(), id, c.obj("input"), c.obj("expected")) }
                .onFailure { failures += "$id: ${it.message}" }
        }
        assertTrue(failures.joinToString("\n"), failures.isEmpty())
    }

    private fun run(op: String, id: String, input: JsonObject, expected: JsonObject) {
        when (op) {
            "periodWindows" -> periodWindows(input, expected)
            "weekBuckets" -> weekBuckets(input, expected)
            "weeklyChart" -> weeklyChart(input, expected)
            "periodTotals" -> periodTotals(id, input, expected)
            "editFuel" -> editFuel(input, expected)
            "expenseSummary" -> expenseSummary(input, expected)
            "netAndKpis" -> netAndKpis(id, input, expected)
            "kpiScenarios" -> kpiScenarios(input, expected)
            "deltaVsPrior" -> deltaVsPrior(input, expected)
            "goalEarned" -> goalEarned(input, expected)
            "taxDeductions" -> taxDeductions(input, expected)
            "localDateStability" -> localDateStability(input, expected)
            "legacyMigration" -> legacyMigration(input, expected)
            "parseBackupDate" -> parseBackupDate(input, expected)
            "receiptName" -> receiptName(input, expected)
            "backupRoundTrip" -> backupRoundTrip(input, expected)
            "expenseCsv" -> expenseCsv(input, expected)
            else -> throw AssertionError("unknown op '$op'")
        }
    }

    private fun window(w: JsonObject, kindKey: String = "kind"): Pair<PeriodKind, DateWindow> {
        val kind = requireNotNull(PeriodKind.fromKey(w.str(kindKey))) { "kind ${w.str(kindKey)}" }
        val window = FinancePeriods.window(
            kind,
            w.date("anchor"),
            (w.long("k") ?: 0L).toInt(),
            w.wsd(),
            w.str("earliestRecord")?.let(FinanceDates::parseIso),
            w.str("latestRecord")?.let(FinanceDates::parseIso),
        )
        return kind to window
    }

    private fun dateWindow(q: JsonObject) = DateWindow(q.date("start"), q.date("end"))

    private fun periodWindows(input: JsonObject, expected: JsonObject) {
        input.objects("windows").forEach { w ->
            val name = w.str("name").orEmpty()
            val (kind, window) = window(w)
            val exp = expected.obj(name)
            assertEquals("$name.start", exp.str("start"), window.startIso)
            assertEquals("$name.end", exp.str("end"), window.endIso)
            val prior = FinancePeriods.prior(kind, window)
            val expPrior = exp.get("prior")
            if (expPrior == null || expPrior.isJsonNull) {
                assertNull("$name.prior", prior)
            } else {
                assertEquals("$name.prior.start", expPrior.asJsonObject.str("start"), prior?.startIso)
                assertEquals("$name.prior.end", expPrior.asJsonObject.str("end"), prior?.endIso)
            }
        }
    }

    private fun weekBuckets(input: JsonObject, expected: JsonObject) {
        val buckets = FinancePeriods.weekBuckets(dateWindow(input), input.wsd())
        val exp = expected.objects("buckets")
        assertEquals("bucketCount", expected.long("bucketCount"), buckets.size.toLong())
        assertEquals("buckets", exp.size, buckets.size)
        exp.zip(buckets).forEachIndexed { i, (e, b) ->
            assertEquals("b$i.weekStart", e.str("weekStart"), b.weekStart.toString())
            assertEquals("b$i.weekEnd", e.str("weekEnd"), b.weekEnd.toString())
            assertEquals("b$i.from", e.str("from"), b.from.toString())
            assertEquals("b$i.to", e.str("to"), b.to.toString())
        }
        val covered = buckets.sumOf { DateWindow(it.from, it.to).dayCount }
        assertEquals("coveredDays", expected.long("coveredDays"), covered)
    }

    private fun weeklyChart(input: JsonObject, expected: JsonObject) {
        val records = records(input.obj("records"))
        val (kind, window) = window(input)
        val buckets = FinancePeriods.chartBuckets(kind, window, input.wsd())
        assertEquals("start", expected.str("start"), window.startIso)
        assertEquals("end", expected.str("end"), window.endIso)
        assertEquals("bucketCount", expected.long("bucketCount"), buckets.size.toLong())
        assertEquals(
            "bucketWeekStarts",
            expected.getAsJsonArray("bucketWeekStarts").map { it.asString },
            buckets.map { it.weekStart.toString() },
        )
        val gross = FinanceMetrics.grossByBucket(records, buckets)
        assertEquals("grossByBucketCents", expected.getAsJsonArray("grossByBucketCents").map { it.asLong }, gross)
        val last = buckets.last()
        assertEquals(
            "lastBucketLoadCount",
            expected.long("lastBucketLoadCount"),
            records.loads.count {
                last.contains(it.businessDate)
            }.toLong(),
        )
        assertEquals("lastBucketGrossCents", expected.long("lastBucketGrossCents"), gross.last())
    }

    private fun periodTotals(id: String, input: JsonObject, expected: JsonObject) {
        val records = records(input.obj("records"))
        input.objects("queries").forEach { q ->
            val name = q.str("name").orEmpty()
            assertFields("$id.$name", expected.obj(name), fields(FinanceMetrics.totals(records, dateWindow(q))))
        }
    }

    private fun editFuel(input: JsonObject, expected: JsonObject) {
        var fill = FinanceVectorJson.fuel(input.obj("initial"))
        input.objects("edits").forEachIndexed { i, edit ->
            fill = FinanceMetrics.editFuel(fill, edit.long("totalCents") ?: 0L, edit.str("fillDate"))
            val n = i + 1
            val exp = expected.obj("afterEdit$n")
            assertEquals("afterEdit$n.id", exp.str("id"), fill.id)
            assertEquals("afterEdit$n.fillDate", exp.str("fillDate"), fill.fillDate)
            assertEquals("afterEdit$n.addedAtMs", exp.long("addedAtMs"), fill.addedAtMs)
            assertEquals("afterEdit$n.totalCents", exp.long("totalCents"), fill.totalCents)
            assertEquals("afterEdit$n.gallons", exp.dbl("gallons"), fill.gallons)
            val periods = expected.obj("afterEdit${n}Periods")
            input.objects("periodQueries").forEach { q ->
                val name = q.str("name").orEmpty()
                val totals = FinanceMetrics.totals(FinanceRecords(fuel = listOf(fill)), dateWindow(q))
                assertFields("afterEdit${n}Periods.$name", periods.obj(name), fields(totals))
            }
        }
    }

    private fun expenseSummary(input: JsonObject, expected: JsonObject) {
        val records = records(input.obj("records"))
        val window = dateWindow(input)
        val summary = FinanceMetrics.expenseSummary(records.expenses.filter { it.date in window })
        val actual = mapOf(
            "myCostCents" to summary.myCostCents,
            "pendingCents" to summary.pendingCents,
            "reimbursedCents" to summary.reimbursedCents,
            "totalLoggedCents" to summary.totalLoggedCents,
            "entryCount" to summary.entryCount.toLong(),
            "estOperatingNetCents" to FinanceMetrics.totals(records, window).estOperatingNetCents,
            "taxDeductibleMiscCents" to FinanceMetrics.taxDeductions(records, window.start.year).miscCents,
        )
        assertFields("summary", JsonObject().also { o -> actual.keys.forEach { o.add(it, expected.get(it)) } }, actual)
        val byCategory = summary.byCategoryAllStatusesCents.mapKeys { it.key.key }
        assertEquals(
            "byCategoryAllStatusesCents",
            expected.obj("byCategoryAllStatusesCents").entrySet().associate { it.key to it.value.asLong },
            byCategory,
        )
    }

    private fun netAndKpis(id: String, input: JsonObject, expected: JsonObject) {
        val records = records(input.obj("records"))
        val window = dateWindow(input)
        val totals = FinanceMetrics.totals(records, window)
        assertFields(id, expected, fields(totals, FinanceMetrics.kpis(records, window, input.wsd())))
    }

    private fun kpiScenarios(input: JsonObject, expected: JsonObject) {
        input.objects("scenarios").forEach { s ->
            val name = s.str("name").orEmpty()
            val records = records(s.obj("records"))
            val window = dateWindow(s)
            val totals = FinanceMetrics.totals(records, window)
            assertFields(name, expected.obj(name), fields(totals, FinanceMetrics.kpis(records, window, input.wsd())))
        }
    }

    private fun deltaVsPrior(input: JsonObject, expected: JsonObject) {
        val records = records(input.obj("records"))
        val (kind, window) = window(input)
        val prior = requireNotNull(FinancePeriods.prior(kind, window))
        val net = FinanceMetrics.totals(records, window).estOperatingNetCents
        val priorNet = FinanceMetrics.totals(records, prior).estOperatingNetCents
        assertEquals("periodStart", expected.str("periodStart"), window.startIso)
        assertEquals("periodEnd", expected.str("periodEnd"), window.endIso)
        assertEquals("priorStart", expected.str("priorStart"), prior.startIso)
        assertEquals("priorEnd", expected.str("priorEnd"), prior.endIso)
        assertEquals("netCents", expected.long("netCents"), net)
        assertEquals("priorNetCents", expected.long("priorNetCents"), priorNet)
        assertValue("deltaTenthsPercent", expected.get("deltaTenthsPercent"), FinanceMetrics.deltaTenthsPercent(net, priorNet))
        input.objects("extra").forEach { x ->
            val name = x.str("name").orEmpty()
            val (xKind, xWindow) = window(
                JsonObject().apply {
                    x.entrySet().forEach { (k, v) -> add(k, v) }
                    addProperty("weekStartDay", input.str("weekStartDay"))
                },
            )
            val xPrior = requireNotNull(FinancePeriods.prior(xKind, xWindow))
            val delta = FinanceMetrics.deltaTenthsPercent(
                FinanceMetrics.totals(records, xWindow).estOperatingNetCents,
                FinanceMetrics.totals(records, xPrior).estOperatingNetCents,
            )
            assertFields("extra.$name", expected.obj("extraResults").obj(name), mapOf("deltaTenthsPercent" to delta))
        }
    }

    private fun goalEarned(input: JsonObject, expected: JsonObject) {
        val g = FinanceMetrics.goalBasis(
            grossCents = input.long("grossCents") ?: 0L,
            dieselCents = input.long("dieselCents") ?: 0L,
            otherExpensesCents = input.long("otherExpensesCents") ?: 0L,
            maintenanceCents = input.long("maintenanceCents") ?: 0L,
            penaltiesCents = input.long("penaltiesCents") ?: 0L,
            fixedCostsCents = input.long("fixedCostsCents") ?: 0L,
        )
        assertEquals("gross", expected.long("gross"), g.gross)
        assertEquals("afterDiesel", expected.long("afterDiesel"), g.afterDiesel)
        assertEquals("afterAllCosts", expected.long("afterAllCosts"), g.afterAllCosts)
        val be = expected.obj("breakevenThresholdCents")
        assertEquals("be.gross", be.long("gross"), g.breakevenGross)
        assertEquals("be.afterDiesel", be.long("afterDiesel"), g.breakevenAfterDiesel)
        assertEquals("be.afterAllCosts", be.long("afterAllCosts"), g.breakevenAfterAllCosts)
    }

    private fun taxDeductions(input: JsonObject, expected: JsonObject) {
        val records = records(input.obj("records"))
        input.getAsJsonArray("years").map { it.asInt }.forEach { year ->
            val t = FinanceMetrics.taxDeductions(records, year)
            assertFields(
                "tax.$year",
                expected.obj(year.toString()),
                mapOf("dieselCents" to t.dieselCents, "miscCents" to t.miscCents, "maintenanceCents" to t.maintenanceCents),
            )
        }
    }

    private fun localDateStability(input: JsonObject, expected: JsonObject) {
        val stored = requireNotNull(input.obj("expense").str("date"))
        val window = DateWindow(input.date("periodStart"), input.date("periodEnd"))
        input.getAsJsonArray("deviceZones").map { it.asString }.forEach { zone ->
            ZoneId.of(zone) // the zone must not matter: the stored date is data, never an instant
            val shown = requireNotNull(FinanceDates.parseIso(stored)).toString()
            assertFields(
                zone,
                expected.obj(zone),
                mapOf(
                    "date" to stored,
                    "inPeriod" to (stored in window),
                    "taxYear" to stored.take(YEAR_LEN).toLong(),
                    "displayIso" to shown,
                ),
            )
        }
    }

    private fun legacyMigration(input: JsonObject, expected: JsonObject) {
        val dates = expected.obj("dates")
        input.objects("dates").forEach { d ->
            val name = d.str("name").orEmpty()
            val actual = FinanceDates.localDateOf(d.long("instantMs") ?: 0L, ZoneId.of(d.str("zone")))
            assertEquals(name, dates.str(name), actual)
        }
        assertEquals(
            "amountsCents",
            expected.getAsJsonArray("amountsCents").map { it.asLong },
            input.objects("amounts").map { FinanceMath.dollarsToCents(it.dbl("legacyDollars") ?: 0.0) },
        )
    }

    private fun parseBackupDate(input: JsonObject, expected: JsonObject) {
        input.objects("rows").forEach { r ->
            val name = r.str("name").orEmpty()
            val actual = FinanceDates.parseBackupDate(
                r.str("rawString"),
                r.long("rawEpochMs"),
                r.long("createdAtMs"),
                ZoneId.of(r.str("zone")),
            )
            assertValue(name, expected.get(name), actual)
        }
    }

    private fun receiptName(input: JsonObject, expected: JsonObject) {
        val names = expected.getAsJsonArray("names")
        input.objects("cases").forEachIndexed { i, c ->
            assertValue("names[$i]", names[i], FinanceDates.receiptName(c.str("path")))
        }
        val p = input.obj("precedence")
        assertEquals(
            "precedence",
            expected.str("precedenceResult"),
            FinanceDates.receiptName(p.str("receiptFileName"), p.str("receiptPhotoPath")),
        )
    }

    private fun backupRoundTrip(input: JsonObject, expected: JsonObject) {
        val gson = Gson()
        val zone = ZoneId.of(input.str("iosDeviceZone"))
        val exportRows = expected.objects("iosExportRows")
        input.objects("androidRows").forEachIndexed { i, row ->
            // Android export (old or new row) -> what the other platform reads.
            val read = gson.fromJson(row, BackupMiscExpense::class.java).normalized(zone)
            val exp = exportRows[i]
            assertFields(
                "export[$i]",
                exp,
                mapOf(
                    "amountCents" to read.amountCents,
                    "description" to read.description,
                    "date" to read.date,
                    "category" to read.category,
                    "reimbStatus" to read.reimbStatus,
                    "loadId" to read.loadId,
                    "receiptFileName" to read.receiptFileName,
                    "receiptPhotoPath" to read.receiptPhotoPath,
                    "createdAt" to read.createdAt,
                    "updatedAt" to read.updatedAt,
                ),
            )
            // iOS export row -> Android model again.
            val model = gson.fromJson(exp, BackupMiscExpense::class.java).toEntity().toDomain()
            assertFields(
                "android[$i]",
                expected.objects("androidModelsAfterRoundTrip")[i],
                mapOf(
                    "amountCents" to model.amount.cents,
                    "description" to model.description,
                    "dateIso" to model.date,
                    "category" to model.category.key,
                    "reimbStatus" to model.reimbStatus.key,
                    "loadId" to model.loadId,
                    "receiptFileName" to model.receiptFileName,
                    "createdAtMs" to model.createdAt,
                    "updatedAtMs" to model.updatedAt,
                ),
            )
            // Older readers still find every key they need in our export.
            val written = gson.toJsonTree(BackupMiscExpense.from(gson.fromJson(row, BackupMiscExpense::class.java).toEntity())).asJsonObject
            expected.getAsJsonArray("oldReaderRequiredKeys").forEach { key ->
                assertTrue("export[$i] keeps '${key.asString}'", written.has(key.asString))
            }
            assertTrue("export[$i].id > 0", written.get("id").asLong > 0L)
        }
    }

    private fun expenseCsv(input: JsonObject, expected: JsonObject) {
        val refs = input.obj("loadRefs").entrySet().associate { it.key to it.value.asString }
        val rows = input.objects("expenses").map { e ->
            ExpenseCsvRow(
                date = e.str("date").orEmpty(),
                createdAtMs = e.long("createdAtMs") ?: 0L,
                category = ExpenseCategory.fromKey(e.str("category")),
                description = e.str("description").orEmpty(),
                amountCents = e.long("amountCents") ?: 0L,
                reimbStatus = ReimbStatus.fromKey(e.str("reimbStatus")),
                loadRef = e.str("loadId")?.let { refs[it] },
                receiptFileName = e.str("receiptFileName"),
            )
        }
        assertEquals("text", expected.str("text"), ExpenseCsv.text(rows))
        val bytes = ExpenseCsv.bytes(rows)
        assertEquals("bom", expected.get("bom").asBoolean, bytes.take(BOM_LEN) == ExpenseCsv.BOM.toList())
        assertArrayEquals("utf8", ExpenseCsv.text(rows).toByteArray(Charsets.UTF_8), bytes.copyOfRange(BOM_LEN, bytes.size))
        val names = input.objects("periodFile").map { p ->
            val kind = requireNotNull(PeriodKind.fromKey(p.str("kind")))
            ExpenseCsv.fileName(kind, DateWindow(p.date("start"), p.date("end")), p.date("today"))
        }
        assertEquals("fileNames", expected.getAsJsonArray("fileNames").map { it.asString }, names)
    }

    private companion object {
        const val EXPECTED_CASES = 19
        const val YEAR_LEN = 4
        const val BOM_LEN = 3
    }
}
