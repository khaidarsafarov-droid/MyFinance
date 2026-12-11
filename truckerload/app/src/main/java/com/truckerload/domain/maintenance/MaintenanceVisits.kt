package com.truckerload.domain.maintenance

import com.truckerload.domain.model.MaintenanceArchiveEntry
import com.truckerload.domain.model.MaintenanceVisitPhoto
import com.truckerload.domain.money.sum

/** One shop visit: the items entered together, each with its own price, plus any attached photos. */
data class MaintenanceVisit(
    val shopName: String,
    val serviceDate: String,
    val photoPath: String?,
    val createdAt: Long,
    val lines: List<MaintenanceArchiveEntry>,
    val photos: List<MaintenanceVisitPhoto> = emptyList(),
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
                val legacy = ordered.mapNotNull { it.photoPath?.takeIf { path -> path.isNotBlank() } }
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
                )
            }
            .sortedWith(compareByDescending<MaintenanceVisit> { it.serviceDate }.thenByDescending { it.createdAt })
    }

    private data class VisitKey(
        val date: String,
        val createdAt: Long,
    )
}
