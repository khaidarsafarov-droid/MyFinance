package com.truckerload.domain.parser

import com.truckerload.domain.model.Diesel
import com.truckerload.domain.store.DieselStore
import com.truckerload.domain.store.LoadStore
import com.truckerload.domain.store.PaycheckStore
import com.truckerload.domain.model.Load
import com.truckerload.domain.model.Paycheck
import java.util.Locale

data class DuplicateAuditReport(
    val scannedLoads: Int,
    val deletedLoads: Int,
    val deletedPaychecks: Int,
    val deletedDiesel: Int,
    val deletedLoadTripIds: List<String>,
    val durationMs: Long,
)

class DuplicateAuditUseCase(
    private val loads: LoadStore,
    private val paychecks: PaycheckStore,
    private val diesel: DieselStore,
) {
    suspend fun auditAndRemove(): DuplicateAuditReport {
        val startTime = System.currentTimeMillis()
        val allLoads = loads.getAllLoadsOnce()
        val loadIdsToDelete = findDuplicateLoadIds(allLoads)

        loadIdsToDelete.forEach { loadId ->
            loads.deleteLoad(loadId)
        }

        val paycheckIdsToDelete = findDuplicatePaycheckIds(paychecks.getAllPaychecksOnce())
        paycheckIdsToDelete.forEach { paychecks.deletePaycheck(it) }

        val dieselIdsToDelete = findDuplicateDieselIds(diesel.getAllDieselOnce())
        dieselIdsToDelete.forEach { diesel.deleteDiesel(it) }

        val deletedTripIds = allLoads
            .filter { it.id in loadIdsToDelete }
            .map { it.tripId }
            .distinct()

        return DuplicateAuditReport(
            scannedLoads = allLoads.size,
            deletedLoads = loadIdsToDelete.size,
            deletedPaychecks = paycheckIdsToDelete.size,
            deletedDiesel = dieselIdsToDelete.size,
            deletedLoadTripIds = deletedTripIds,
            durationMs = System.currentTimeMillis() - startTime,
        )
    }

    internal fun findDuplicateLoadIds(loads: List<Load>): Set<String> {
        if (loads.size < 2) return emptySet()

        val toDelete = mutableSetOf<String>()
        val sorted = loads.sortedBy { it.parsedAt }

        sorted
            .groupBy { it.tripId.uppercase(Locale.US) }
            .values
            .filter { it.size > 1 }
            .forEach { group ->
                val keeper = pickCanonicalLoad(group)
                group.filter { it.id != keeper.id }.forEach { toDelete += it.id }
            }

        val remaining = sorted.filter { it.id !in toDelete }
        remaining
            .groupBy { loadFingerprint(it) }
            .values
            .filter { it.size > 1 }
            .forEach { group ->
                val keeper = pickCanonicalLoad(group)
                group
                    .filter { it.id != keeper.id }
                    .filter { candidate -> areDuplicateLoads(keeper, candidate) }
                    .forEach { toDelete += it.id }
            }

        val stillRemaining = sorted.filter { it.id !in toDelete }
        stillRemaining
            .groupBy { routeFingerprint(it) }
            .values
            .filter { it.size > 1 }
            .forEach { group ->
                val keeper = pickCanonicalLoad(group)
                group
                    .filter { it.id != keeper.id }
                    .filter { candidate -> areDuplicateLoads(keeper, candidate) }
                    .forEach { toDelete += it.id }
            }

        return toDelete
    }

    internal fun findDuplicatePaycheckIds(paychecks: List<Paycheck>): Set<Int> {
        val toDelete = mutableSetOf<Int>()
        paychecks
            .groupBy(::paycheckFingerprint)
            .values
            .filter { it.size > 1 }
            .forEach { group ->
                val keeper = group.maxBy { it.addedAt }
                group.filter { it.id != keeper.id }.forEach { toDelete += it.id }
            }
        return toDelete
    }

    internal fun findDuplicateDieselIds(dieselEntries: List<Diesel>): Set<Int> {
        val toDelete = mutableSetOf<Int>()
        dieselEntries
            .groupBy { dieselFingerprint(it) }
            .values
            .filter { it.size > 1 }
            .forEach { group ->
                val keeper = group.maxBy { it.addedAt }
                group.filter { it.id != keeper.id }.forEach { toDelete += it.id }
            }
        return toDelete
    }

    private fun pickCanonicalLoad(group: List<Load>): Load =
        group.maxWith(
            compareBy<Load> { it.parsedAt }
                .thenBy { it.updatedAt }
                .thenBy { it.rawMessage.length }
                .thenBy { it.tripId.length },
        )

    /**
     * A week can legitimately contain multiple settlements. Only byte-for-byte
     * equivalent business records are safe to remove automatically.
     */
    private fun paycheckFingerprint(paycheck: Paycheck): String {
        val evidence = paycheck.rawExtractedText.trim().lowercase(Locale.US)
            .ifBlank { paycheck.sourceFileName.orEmpty().trim().lowercase(Locale.US) }
        if (evidence.isBlank()) return "unique:${paycheck.id}"
        return listOf(
            paycheck.weekNumber,
            paycheck.year,
            paycheck.weekStartDate,
            paycheck.weekEndDate,
            paycheck.driverName.orEmpty().trim().lowercase(Locale.US),
            paycheck.grossAmount?.formatPlain().orEmpty(),
            paycheck.netAmount.formatPlain(),
            evidence,
        ).joinToString("|")
    }

    private fun loadFingerprint(load: Load): String {
        if (load.stops.isEmpty() || load.date.isBlank()) return ""
        return "${StopsHasher.calculateStopsHash(load.stops)}|${load.date}"
    }

    private fun routeFingerprint(load: Load): String {
        val origin = load.firstPuCityState.ifBlank { load.pointA }.trim()
        val destination = load.lastDelCityState.ifBlank { load.pointB }.trim()
        if (origin.isBlank() || destination.isBlank() || load.date.isBlank()) return ""
        return "${origin.uppercase(Locale.US)}|${destination.uppercase(Locale.US)}|${load.date}"
    }

    private fun dieselFingerprint(entry: Diesel): String {
        val raw = entry.rawExtractedText.trim().lowercase(Locale.US)
        if (raw.isEmpty()) return "unique:${entry.id}"
        val gallons = entry.gallons?.let { String.format(Locale.US, "%.3f", it) }.orEmpty()
        return listOf(
            entry.weekNumber.toString(),
            entry.year.toString(),
            entry.businessDate,
            gallons,
            raw,
            entry.totalAmount.formatPlain(),
            entry.location.orEmpty().trim().lowercase(Locale.US),
        ).joinToString("|")
    }

    private fun areDuplicateLoads(keeper: Load, candidate: Load): Boolean {
        if (keeper.id == candidate.id) return false
        if (keeper.tripId.equals(candidate.tripId, ignoreCase = true)) return true

        val comparison = compareLoads(keeper, candidate)
        if (comparison.isIdentical()) return true
        if (keeper.date == candidate.date && comparison.stopsHashMatch && comparison.totalRateMatch) return true

        val sameRoute = routeFingerprint(keeper) == routeFingerprint(candidate) && routeFingerprint(keeper).isNotBlank()
        return sameRoute && keeper.date == candidate.date && comparison.totalRateMatch
    }
}
