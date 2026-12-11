package com.truckerload.domain.finance

import com.google.gson.JsonElement
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import org.junit.Assert.assertEquals
import java.time.DayOfWeek
import java.time.LocalDate

/** JSON helpers for the shared `finance_test_vectors.json` (same file the iOS tests read). */
internal object FinanceVectorJson {
    fun load(): JsonObject {
        val stream = requireNotNull(javaClass.classLoader?.getResourceAsStream("finance_test_vectors.json")) {
            "finance_test_vectors.json missing from test resources"
        }
        return stream.reader(Charsets.UTF_8).use { JsonParser.parseReader(it).asJsonObject }
    }

    fun JsonObject.str(key: String): String? = get(key)?.takeUnless { it.isJsonNull }?.asString
    fun JsonObject.long(key: String): Long? = get(key)?.takeUnless { it.isJsonNull }?.asLong
    fun JsonObject.dbl(key: String): Double? = get(key)?.takeUnless { it.isJsonNull }?.asDouble
    fun JsonObject.obj(key: String): JsonObject = getAsJsonObject(key)
    fun JsonObject.date(key: String): LocalDate = LocalDate.parse(requireNotNull(str(key)) { key })
    fun JsonObject.wsd(): DayOfWeek = DayOfWeek.valueOf(str("weekStartDay") ?: "SUNDAY")
    fun JsonObject.objects(key: String): List<JsonObject> = getAsJsonArray(key)?.map { it.asJsonObject }.orEmpty()

    fun records(json: JsonObject?): FinanceRecords {
        if (json == null) return FinanceRecords()
        return FinanceRecords(
            loads = json.objects("loads").map {
                FinLoad(
                    id = it.str("id").orEmpty(),
                    tripId = it.str("tripId").orEmpty(),
                    loadDate = it.str("loadDate").orEmpty(),
                    deliveryDate = it.str("deliveryDate"),
                    rateCents = it.long("rateCents") ?: 0L,
                    loadedMiles = it.dbl("loadedMiles") ?: 0.0,
                    deadheadMiles = it.dbl("deadheadMiles") ?: 0.0,
                    penaltiesCents = it.long("penaltiesCents") ?: 0L,
                )
            },
            fuel = json.objects("fuel").map(::fuel),
            expenses = json.objects("expenses").map {
                FinExpense(
                    id = it.str("id").orEmpty(),
                    date = it.str("date").orEmpty(),
                    amountCents = it.long("amountCents") ?: 0L,
                    category = ExpenseCategory.fromKey(it.str("category")),
                    reimbStatus = ReimbStatus.fromKey(it.str("reimbStatus")),
                    loadId = it.str("loadId"),
                )
            },
            maintenance = json.objects("maintenance").map {
                FinMaintenance(it.str("id").orEmpty(), it.str("serviceDate").orEmpty(), it.long("amountCents") ?: 0L)
            },
            paychecks = json.objects("paychecks").map {
                FinPaycheck(it.str("id").orEmpty(), it.str("weekEndDate").orEmpty(), it.long("netCents") ?: 0L, it.long("grossCents"))
            },
        )
    }

    fun fuel(it: JsonObject): FinFuel = FinFuel(
        id = it.str("id").orEmpty(),
        fillDate = it.str("fillDate").orEmpty(),
        addedAtMs = it.long("addedAtMs") ?: 0L,
        totalCents = it.long("totalCents") ?: 0L,
        gallons = it.dbl("gallons"),
    )

    /** Every field the engine can report, keyed by the vector names. */
    fun fields(t: PeriodTotals, k: PeriodKpis? = null): Map<String, Any?> = buildMap {
        put("loadCount", t.loadCount.toLong())
        put("grossCents", t.grossCents)
        put("penaltiesCents", t.penaltiesCents)
        put("miles", t.miles)
        put("fuelCents", t.fuelCents)
        put("otherExpensesCents", t.otherExpensesCents)
        put("pendingExcludedCents", t.pendingExcludedCents)
        put("reimbursedExcludedCents", t.reimbursedExcludedCents)
        put("maintenanceCents", t.maintenanceCents)
        put("estOperatingNetCents", t.estOperatingNetCents)
        put("paychecksNetCents", t.paychecksNetCents)
        put("paycheckCount", t.paycheckCount.toLong())
        put("operatingCostsCents", t.operatingCostsCents)
        if (k != null) {
            put("mpgTenths", k.mpgTenths)
            put("fuelPerMileCents", k.fuelPerMileCents)
            put("grossPerMileCents", k.grossPerMileCents)
            put("costPerMileCents", k.costPerMileCents)
            put("netPerMileCents", k.netPerMileCents)
            put("avgPerLoadCents", k.avgPerLoadCents)
            put("bestWeekGrossCents", k.bestWeekGrossCents)
            put("operatingCostsCents", k.operatingCostsCents)
        }
    }

    /** Asserts every key in [expected] against [actual] (numbers compared as numbers). */
    fun assertFields(where: String, expected: JsonObject, actual: Map<String, Any?>) {
        expected.entrySet().forEach { (key, value) ->
            require(actual.containsKey(key)) { "$where: engine has no field '$key'" }
            assertValue("$where.$key", value, actual[key])
        }
    }

    fun assertValue(where: String, expected: JsonElement, actual: Any?) {
        when {
            expected.isJsonNull -> assertEquals(where, null, actual)

            expected.isJsonPrimitive && expected.asJsonPrimitive.isNumber -> when (actual) {
                is Double -> assertEquals(where, expected.asDouble, actual, EPS)
                is Number -> assertEquals(where, expected.asLong, actual.toLong())
                else -> throw AssertionError("$where: expected ${expected.asString}, got $actual")
            }

            expected.isJsonPrimitive && expected.asJsonPrimitive.isBoolean -> assertEquals(where, expected.asBoolean, actual)

            expected.isJsonPrimitive -> assertEquals(where, expected.asString, actual?.toString())

            else -> throw AssertionError("$where: unsupported expected value $expected")
        }
    }

    private const val EPS = 1e-9
}
