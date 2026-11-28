@file:Suppress(
    "MagicNumber",
    "ReturnCount",
    "MaxLineLength",
    "CyclomaticComplexMethod",
    "NestedBlockDepth",
    "LoopWithTooManyJumpStatements",
)

package com.truckerload.domain.parser

import com.truckerload.domain.model.Load

/**
 * X12 EDI 204 (motor carrier load tender): `B2` shipment id, `S5` stops (`CL`/`LD` pickup,
 * `CU`/`UL` delivery), `G62` dates, `N4` city/state, `L3` total charge in cents. Segments end with
 * `~` or a newline; elements are separated by `*`. Null when the text is not a 204 tender.
 */
internal object Edi204LoadParser {
    private const val CENTS = 100.0
    private const val MIN_CHARGE = 50.0
    private val marker = Regex("""(?m)(?:^|~)\s*ST\*204\b|(?:^|~)\s*B2\*""")
    private val pickupReasons = setOf("CL", "LD", "PL", "PU")
    private val deliveryReasons = setOf("CU", "UL", "PU2", "DL", "DR")

    private class Stop(val pickup: Boolean, var place: String = "", var date: String = "")

    fun looksLike(text: String): Boolean = marker.containsMatchIn(text)

    fun parseOne(raw: String, referenceMillis: Long = System.currentTimeMillis()): Load? {
        if (!looksLike(raw)) return null
        val segments = raw.split('~', '\n').map { it.trim() }.filter { it.isNotEmpty() }.map { it.split('*') }
        var shipmentId = ""
        var charge: Double? = null
        val stops = mutableListOf<Stop>()
        for (el in segments) {
            when (el.first().uppercase()) {
                "B2" -> shipmentId = el.getOrNull(4).orEmpty().ifBlank { el.getOrNull(2).orEmpty() }.trim()

                "S5" -> el.getOrNull(2)?.uppercase()?.let { reason ->
                    if (reason in pickupReasons || reason in deliveryReasons) stops += Stop(pickup = reason in pickupReasons)
                }

                "N4" -> stops.lastOrNull()?.takeIf { it.place.isBlank() }?.let { stop ->
                    val city = el.getOrNull(1).orEmpty().trim()
                    val state = el.getOrNull(2).orEmpty().trim()
                    if (city.isNotBlank()) stop.place = if (state.length == 2) "$city, $state" else city
                }

                "G62" -> stops.lastOrNull()?.takeIf { it.date.isBlank() }?.let { stop ->
                    el.getOrNull(2)?.takeIf { it.length == 8 && it.all(Char::isDigit) }
                        ?.let { stop.date = "${it.take(4)}-${it.substring(4, 6)}-${it.substring(6)}" }
                }

                "L3" -> charge = chargeOf(el)
            }
        }
        val pickup = stops.firstOrNull { it.pickup } ?: return null
        val delivery = stops.lastOrNull { !it.pickup } ?: return null
        val rate = charge ?: return null
        return ManualLoadFactory.build(
            tripId = shipmentId,
            date = pickup.date,
            rate = rate,
            miles = 0.0,
            pointA = pickup.place,
            pointB = delivery.place,
            rawMessage = raw,
            nowMillis = referenceMillis,
        )
    }

    /** `L3*weight*G*rate*qual*charge…`: the largest money element; whole numbers carry implied cents. */
    private fun chargeOf(el: List<String>): Double? = el.drop(3).mapNotNull { value ->
        when {
            value.contains('.') -> value.toDoubleOrNull()
            value.isNotEmpty() && value.all(Char::isDigit) -> value.toDouble() / CENTS
            else -> null
        }
    }.maxOrNull()?.takeIf { it >= MIN_CHARGE }
}
