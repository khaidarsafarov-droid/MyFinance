@file:Suppress("ReturnCount", "MaxLineLength")

package com.truckerload.domain.parser

import org.json.JSONObject
import java.util.Locale

/** Typed `stops` arrays in JSON loads: `[{type: PICKUP, city, state, apptStart}, {type: STOP}, {type: DELIVERY}]`. */
internal object JsonStops {
    private val stopDateKeys = setOf("apptstart", "appointment", "appointmentstart", "earliest", "windowstart", "date", "datetime")
    private val typeKeys = setOf("type", "stoptype", "kind")
    private val pickupType = Regex("(?i)^(?:pick\\s*-?\\s*up|pu|shipper|origin|load(?:ing)?)$")
    private val deliveryType = Regex("(?i)^(?:deliver(?:y)?|del|drop(?:off)?|consignee|destination|unload(?:ing)?)$")

    private fun normalize(key: String) = key.lowercase(Locale.US).replace(Regex("[^a-z0-9]"), "")

    private fun stops(node: JSONObject): List<JSONObject> {
        val array = node.optJSONArray("stops") ?: return emptyList()
        return (0 until array.length()).mapNotNull { array.optJSONObject(it) }
    }

    private fun field(stop: JSONObject, keys: Set<String>): String =
        stop.keys().asSequence().firstOrNull { normalize(it) in keys }?.let { stop.optString(it).trim() }.orEmpty()

    /** First pickup to last delivery, as `City, ST`; null when the stops carry no pickup / delivery type. */
    fun typed(node: JSONObject, addressOf: (Any?) -> String): Pair<String, String>? {
        val all = stops(node)
        val pickup = all.firstOrNull { pickupType.matches(field(it, typeKeys)) } ?: return null
        val delivery = all.lastOrNull { deliveryType.matches(field(it, typeKeys)) } ?: return null
        return cityState(pickup, addressOf) to cityState(delivery, addressOf)
    }

    private fun cityState(stop: JSONObject, addressOf: (Any?) -> String): String {
        val city = field(stop, setOf("city"))
        val state = field(stop, setOf("state"))
        return if (city.isNotBlank() && state.isNotBlank()) "$city, $state" else addressOf(stop)
    }

    /** Appointment of the first pickup stop (or the first stop) when the load has no top-level date. */
    fun firstStopDate(node: JSONObject): String? {
        val all = stops(node)
        val stop = all.firstOrNull { pickupType.matches(field(it, typeKeys)) } ?: all.firstOrNull() ?: return null
        return field(stop, stopDateKeys).takeIf { it.isNotBlank() }
    }
}
