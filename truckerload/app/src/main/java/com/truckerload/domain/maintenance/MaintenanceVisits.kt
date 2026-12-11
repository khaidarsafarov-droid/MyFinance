package com.truckerload.domain.maintenance

import com.truckerload.domain.model.MaintenanceArchiveEntry
import com.truckerload.domain.model.MaintenanceVisitPhoto
import com.truckerload.domain.money.Money
import com.truckerload.domain.money.sum

/** One shop visit: the items entered together, each with its own price, plus any attached photos. */
data class MaintenanceVisit(
    val shopName: String,
    val serviceDate: String,
    val photoPath: String?,
    val createdAt: Long,
    val lines: List<MaintenanceArchiveEntry>,
    val photos: List<MaintenanceVisitPhoto> = emptyList(),
    /** Truck odometer at the visit, miles. */
    val odometer: Long? = null,
    val category: MaintenanceCategory = MaintenanceCategory.OTHER,
) {
    /** The visit cost: exact sum of every item price, in cents. */
    val total: Double get() = lines.map { it.amount }.sum().cents / 100.0
    val ids: List<Long> get() = lines.map { it.id }
}

object MaintenanceVisits {
    /**
     * Groups saved rows into visits. [photos] are the files attached through the visit card; the
     * single photoPath that older builds stored on the rows shows up as the visit's first photo.
     */
    fun group(
        entries: List<MaintenanceArchiveEntry>,
        photos: List<MaintenanceVisitPhoto> = emptyList(),
    ): List<MaintenanceVisit> {
        val photosByVisit = photos.groupBy { it.visitCreatedAt }
        return entries
            .groupBy { VisitKey(it.serviceDate, it.createdAt) }
            .map { (key, lines) ->
                val ordered = lines.sortedBy { it.id }
                val legacy = ordered.flatMap { MaintenancePhotoPaths.split(it.photoPath) }
                    .distinct()
                    .map { path -> MaintenanceVisitPhoto(id = null, visitCreatedAt = key.createdAt, path = path) }
                val attached = photosByVisit[key.createdAt].orEmpty()
                val all = (legacy + attached).distinctBy { it.path }
                MaintenanceVisit(
                    shopName = ordered.firstOrNull { it.serviceName.isNotBlank() }?.serviceName.orEmpty(),
                    serviceDate = key.date,
                    photoPath = all.firstOrNull()?.path,
                    createdAt = key.createdAt,
                    lines = ordered,
                    photos = all,
                    odometer = ordered.firstNotNullOfOrNull { it.odometer?.takeIf { odo -> odo > 0L } },
                    category = MaintenanceCategory.fromKey(ordered.firstOrNull()?.category),
                )
            }
            .sortedWith(compareByDescending<MaintenanceVisit> { it.serviceDate }.thenByDescending { it.createdAt })
    }

    /** Spend for [year]: exact sum of the visits' items and the number of visits. */
    fun yearToDate(visits: List<MaintenanceVisit>, year: Int): YearSpend {
        val prefix = "%04d-".format(year)
        val inYear = visits.filter { it.serviceDate.startsWith(prefix) }
        val money = inYear.flatMap { visit -> visit.lines.map { it.amount } }.sum()
        return YearSpend(year = year, total = money, visitCount = inYear.size)
    }

    /**
     * Miles since the previous visit that has an odometer (older by date, then by entry time).
     * Null when this visit or every older one has no odometer.
     */
    @Suppress("ReturnCount")
    fun milesSincePrevious(visit: MaintenanceVisit, all: List<MaintenanceVisit>): Long? {
        val odo = visit.odometer ?: return null
        val older = all.filter { other ->
            other.createdAt != visit.createdAt && other.odometer != null &&
                isOlder(other, visit)
        }
        val previous = older.maxWithOrNull(chronological) ?: return null
        return odo - (previous.odometer ?: return null)
    }

    fun filter(visits: List<MaintenanceVisit>, category: MaintenanceCategory?): List<MaintenanceVisit> =
        if (category == null) visits else visits.filter { it.category == category }

    private val chronological = compareBy<MaintenanceVisit> { it.serviceDate }.thenBy { it.createdAt }

    private fun isOlder(other: MaintenanceVisit, visit: MaintenanceVisit): Boolean =
        other.serviceDate < visit.serviceDate ||
            (other.serviceDate == visit.serviceDate && other.createdAt < visit.createdAt)

    data class YearSpend(val year: Int, val total: Money, val visitCount: Int)

    private data class VisitKey(val date: String, val createdAt: Long)
}
