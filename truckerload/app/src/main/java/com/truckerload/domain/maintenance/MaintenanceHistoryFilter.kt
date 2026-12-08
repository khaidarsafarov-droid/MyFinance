package com.truckerload.domain.maintenance

import com.truckerload.domain.model.MaintenanceArchiveEntry

/** Same rules as [com.truckerload.data.local.dao.MaintenanceDao.searchArchive]. */
object MaintenanceHistoryFilter {

    fun apply(
        entries: List<MaintenanceArchiveEntry>,
        year: Int?,
        category: String,
        query: String,
    ): List<MaintenanceArchiveEntry> {
        val yearPrefix = year?.toString()?.plus("-")
        val categoryKey = category.trim()
        val needle = query.trim()
        return entries.filter { entry ->
            (yearPrefix == null || entry.serviceDate.startsWith(yearPrefix)) &&
                (categoryKey.isEmpty() || entry.category == categoryKey) &&
                (needle.isEmpty() || entry.matches(needle))
        }
    }

    private fun MaintenanceArchiveEntry.matches(needle: String): Boolean =
        serviceName.contains(needle, ignoreCase = true) ||
            description.contains(needle, ignoreCase = true) ||
            notes.orEmpty().contains(needle, ignoreCase = true) ||
            category.orEmpty().contains(needle, ignoreCase = true)
}
