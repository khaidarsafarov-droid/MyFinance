@file:Suppress("ktlint", "ReturnCount", "LoopWithTooManyJumpStatements", "MagicNumber", "ThrowsCount")

package com.truckerload.data.backup

import com.google.gson.Gson
import com.google.gson.GsonBuilder
import com.google.gson.JsonArray
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import com.google.gson.Strictness
import com.google.gson.stream.JsonReader
import com.google.gson.stream.JsonToken
import com.truckerload.domain.money.Money
import com.truckerload.domain.money.UnitPrice
import java.io.StringReader
import java.nio.charset.StandardCharsets

/** Pure JSON codec for [BackupData] — unit-testable without Room/Android. */
object BackupDataCodec {
    val gson: Gson = GsonBuilder()
        .disableHtmlEscaping()
        .registerTypeAdapter(Money::class.java, MoneyBackupAdapter)
        .registerTypeAdapter(UnitPrice::class.java, UnitPriceBackupAdapter)
        .registerTypeAdapterFactory(PaycheckBackupAdapterFactory)
        .create()

    private val utf8Bom = byteArrayOf(0xEF.toByte(), 0xBB.toByte(), 0xBF.toByte())

    fun toJson(data: BackupData): String {
        val normalized = data.copy(
            schemaVersion = BackupSchema.CURRENT,
            version = BackupSchema.CURRENT,
        )
        return gson.toJson(normalized)
    }

    fun toUtf8Bytes(data: BackupData): ByteArray = toJson(data).toByteArray(StandardCharsets.UTF_8)

    fun fromJson(json: String): BackupData? = runCatching { decode(json) }.getOrNull()

    fun decode(json: String): BackupData {
        val stripped = stripBom(json).trim()
        if (stripped.isEmpty()) throw BackupRestoreException.InvalidFormat()
        rejectDeepNesting(stripped)
        val normalized = strictObject(stripped)
        val schemaHint = schemaHint(normalized)
        if (schemaHint != null && schemaHint > BackupSchema.CURRENT) {
            throw BackupRestoreException.SchemaTooNew(schemaHint)
        }
        val parsed = readBackup(normalized)
        ensureListsPresent(parsed)
        val schema = resolveSchemaVersion(parsed)
        if (schema > BackupSchema.CURRENT) {
            throw BackupRestoreException.SchemaTooNew(schema)
        }
        return parsed.copy(schemaVersion = schema, version = schema)
    }

    private fun strictObject(stripped: String): JsonObject {
        val root = parseRoot(stripped)
        if (!root.isJsonObject || FORMAT_KEYS.none { root.asJsonObject.has(it) }) {
            throw BackupRestoreException.InvalidFormat()
        }
        val obj = root.asJsonObject.deepCopy()
        val hinted = schemaHint(obj)
        if (hinted != null && hinted > BackupSchema.CURRENT) {
            throw BackupRestoreException.SchemaTooNew(hinted)
        }
        // A null optional table means the file does not carry it (same as iOS). A null core table stays invalid.
        for (key in LIST_KEYS - REQUIRED_LISTS.toSet()) {
            if (obj.get(key)?.isJsonNull == true) obj.remove(key)
        }
        // A foreign file that only has "version" must not become an empty journal. A null table is not present.
        if (DOMAIN_LIST_KEYS.none { obj.has(it) && !obj.get(it).isJsonNull }) {
            throw BackupRestoreException.InvalidFormat()
        }
        val settings = obj.get("appSettings")
        if (settings != null && !settings.isJsonNull && !settings.isJsonObject) {
            throw BackupRestoreException.InvalidFormat()
        }
        rejectNonArrays(obj, LIST_KEYS)
        return fillMissingLists(obj)
    }

    private fun parseRoot(stripped: String) = runCatching {
        val reader = JsonReader(StringReader(stripped))
        // parseReader turns LEGACY_STRICT into lenient and would accept "not-json".
        reader.setStrictness(Strictness.STRICT)
        val root = JsonParser.parseReader(reader)
        if (reader.peek() != JsonToken.END_DOCUMENT) {
            throw BackupRestoreException.Corrupted()
        }
        root
    }.getOrElse { error ->
        if (error is BackupRestoreException) throw error
        throw BackupRestoreException.Corrupted()
    }

    private fun readBackup(normalized: JsonObject): BackupData =
        runCatching { gson.fromJson(normalized, BackupData::class.java) }
            .getOrElse { throw BackupRestoreException.Corrupted() }
            ?: throw BackupRestoreException.Corrupted()

    /** Gson can leave a Kotlin list null. Fail here instead of crashing the restore screen. */
    private fun ensureListsPresent(parsed: BackupData) {
        try {
            parsed.loads.forEach { load ->
                load.id.length
                load.stops.size
                load.penalties.size
            }
            parsed.paychecks.size
            parsed.diesel.size
            parsed.maintenanceTasks.size
            parsed.maintenanceArchive.size
        } catch (_: NullPointerException) {
            throw BackupRestoreException.Corrupted()
        }
    }

    private fun rejectNonArrays(obj: JsonObject, keys: List<String>) {
        for (key in keys) {
            if (!obj.has(key)) continue
            val value = obj.get(key)
            if (value == null || value.isJsonNull || !value.isJsonArray) {
                throw BackupRestoreException.InvalidFormat()
            }
        }
    }

    private fun fillMissingLists(obj: JsonObject): JsonObject {
        val copy = obj.deepCopy()
        for (key in LIST_KEYS) {
            if (!copy.has(key) && key in REQUIRED_LISTS) copy.add(key, JsonArray())
        }
        val loads = copy.get("loads")
        if (loads != null && loads.isJsonArray) fillLoadLists(loads.asJsonArray)
        return copy
    }

    private fun fillLoadLists(loads: JsonArray) {
        for (element in loads) {
            if (!element.isJsonObject) throw BackupRestoreException.InvalidFormat()
            val load = element.asJsonObject
            rejectNonArrays(load, NESTED_LISTS)
            for (key in NESTED_LISTS) {
                if (!load.has(key)) load.add(key, JsonArray())
            }
            // Load has no no-arg constructor, so Gson (with or without R8) skips Kotlin defaults and
            // leaves a missing String null. Older files and iOS may omit these; give them the default.
            for (key in LOAD_EMPTY_STRING_KEYS) {
                val value = load.get(key)
                if (value == null || value.isJsonNull) load.addProperty(key, "")
            }
        }
    }

    fun resolveSchemaVersion(data: BackupData): Int = when {
        data.schemaVersion > 0 -> data.schemaVersion
        data.version > 0 -> data.version
        else -> BackupSchema.V1
    }

    fun stripBom(text: String): String = text.removePrefix("\uFEFF")

    private fun schemaHint(obj: JsonObject): Int? {
        fun number(key: String): Int? {
            val value = obj.get(key) ?: return null
            if (!value.isJsonPrimitive || !value.asJsonPrimitive.isNumber) return null
            return value.asInt.takeIf { it > 0 }
        }
        return number("schemaVersion") ?: number("version")
    }

    /** Rejects a nested bomb before Gson or deepCopy can overflow the stack. */
    private fun rejectDeepNesting(text: String) {
        var depth = 0
        var inString = false
        var escaped = false
        for (ch in text) {
            if (inString) {
                if (escaped) {
                    escaped = false
                    continue
                }
                when (ch) {
                    '\\' -> escaped = true
                    '"' -> inString = false
                }
                continue
            }
            when (ch) {
                '"' -> inString = true
                '{', '[' -> {
                    depth += 1
                    if (depth > MAX_JSON_DEPTH) throw BackupRestoreException.Corrupted()
                }
                '}', ']' -> if (depth > 0) depth -= 1
            }
        }
    }

    private val FORMAT_KEYS = listOf("schemaVersion", "version", "loads", "paychecks", "diesel")
    private val DOMAIN_LIST_KEYS = listOf(
        "loads",
        "paychecks",
        "diesel",
        "maintenanceTasks",
        "maintenanceArchive",
        "miscExpenses",
        "perDiemOverrides",
    )
    private const val MAX_JSON_DEPTH = 32
    private val LIST_KEYS = listOf(
        "loads",
        "paychecks",
        "diesel",
        "maintenanceTasks",
        "maintenanceArchive",
        "maintenancePhotos",
        "miscExpenses",
        "perDiemOverrides",
        "photos",
        "scans",
        "paycheckOffDutyWeeks",
    )
    private val REQUIRED_LISTS = listOf(
        "loads",
        "paychecks",
        "diesel",
        "maintenanceTasks",
        "maintenanceArchive",
    )
    private val NESTED_LISTS = listOf("stops", "penalties")
    private val LOAD_EMPTY_STRING_KEYS = listOf("route", "firstPuCityState", "lastDelCityState")

    fun stripUtf8Bom(bytes: ByteArray): ByteArray {
        if (bytes.size >= 3 &&
            bytes[0] == utf8Bom[0] &&
            bytes[1] == utf8Bom[1] &&
            bytes[2] == utf8Bom[2]
        ) {
            return bytes.copyOfRange(3, bytes.size)
        }
        return bytes
    }
}
