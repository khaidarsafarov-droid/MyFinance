package com.truckerload.presentation.screens.add

import com.truckerload.domain.model.StopType
import com.truckerload.domain.parser.DecimalInput
import com.truckerload.domain.parser.LoadCompleteness
import com.truckerload.domain.parser.LoadCompletenessChecker
import com.truckerload.domain.parser.LoadDraftFields

enum class AddLoadInputMode {
    PASTE,
    MANUAL,
    DOCUMENT,
}

data class ManualLoadFields(
    val tripId: String = "",
    val date: String = "",
    val rate: String = "",
    val miles: String = "",
    val pointA: String = "",
    val pointB: String = "",
    /** Extra stops after B: C, D, E, … */
    val extraPoints: List<String> = emptyList(),
    /** Empty miles driven to the pickup (GB-137 area 1 #11), in the display unit. */
    val deadhead: String = "",
    /** Broker and appointment times (GB-137 area 1 #12). */
    val booking: BookingText = BookingText(),
    /** Route point indexes that are pickups; the rest are deliveries (GB-137 area 1 #11). */
    val pickupPoints: Set<Int> = setOf(0),
) {
    fun typeAt(index: Int): StopType = if (index in pickupPoints) StopType.PU else StopType.DEL

    fun toggleType(index: Int): ManualLoadFields =
        copy(pickupPoints = if (index in pickupPoints) pickupPoints - index else pickupPoints + index)

    /** Types of the filled points, matching the stops the factory builds. */
    fun filledPointTypes(): List<StopType> {
        val points = allPoints()
        return points.indices.filter { points[it].isNotBlank() }.map(::typeAt)
    }

    fun parsedRate(): Double? = DecimalInput.parse(rate)

    fun parsedMiles(): Double = DecimalInput.parse(miles) ?: 0.0

    fun parsedDeadhead(): Double = DecimalInput.parse(deadhead)?.coerceAtLeast(0.0) ?: 0.0

    fun allPoints(): List<String> = listOf(pointA, pointB) + extraPoints

    fun filledPoints(): List<String> = allPoints().map { it.trim() }.filter { it.isNotBlank() }

    fun canSave(): Boolean = completeness().canSave

    fun completeness(): LoadCompleteness = LoadCompletenessChecker.of(
        rate = parsedRate(),
        miles = parsedMiles(),
        points = allPoints(),
        tripId = tripId,
        date = date,
    )

    fun canAddPoint(): Boolean = extraPoints.size + MIN_ROUTE_POINTS < MAX_ROUTE_POINTS

    fun nextPointLetter(): String? =
        if (canAddPoint()) pointLetter(MIN_ROUTE_POINTS + extraPoints.size) else null

    fun withPoint(index: Int, value: String): ManualLoadFields = when (index) {
        0 -> copy(pointA = value)
        1 -> copy(pointB = value)
        else -> {
            val extraIndex = index - MIN_ROUTE_POINTS
            if (extraIndex !in extraPoints.indices) this
            else copy(extraPoints = extraPoints.toMutableList().also { it[extraIndex] = value })
        }
    }

    fun addPoint(): ManualLoadFields {
        if (!canAddPoint()) return this
        return copy(extraPoints = extraPoints + "")
    }

    fun removePoint(index: Int): ManualLoadFields {
        val extraIndex = index - MIN_ROUTE_POINTS
        if (extraIndex !in extraPoints.indices) return this
        val shifted = pickupPoints.mapNotNull { point ->
            when {
                point == index -> null
                point > index -> point - 1
                else -> point
            }
        }.toSet()
        return copy(extraPoints = extraPoints.filterIndexed { i, _ -> i != extraIndex }, pickupPoints = shifted)
    }

    companion object {
        const val MIN_ROUTE_POINTS = 2
        const val MAX_ROUTE_POINTS = 26

        fun pointLetter(index: Int): String =
            if (index in 0..25) ('A' + index).toString() else (index + 1).toString()

        fun fromDraft(draft: LoadDraftFields, fallbackDate: String): ManualLoadFields = ManualLoadFields(
            tripId = draft.tripId,
            date = draft.date.ifBlank { fallbackDate },
            rate = draft.rate,
            miles = ManualLoadDraftMiles.forForm(draft.miles),
            pointA = draft.pointA,
            pointB = draft.pointB,
        )
    }
}
