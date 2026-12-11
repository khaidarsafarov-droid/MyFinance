package com.truckerload.domain.maintenance

/**
 * Photos attached to one shop visit, in the format the iOS app uses.
 *
 * Every row of a visit carries the same `photoPath` text: the paths of all the visit's photos, one
 * per line. Older data holds a single path, which is the same format with one entry.
 */
object MaintenancePhotoPaths {
    private const val SEPARATOR = "\n"

    /** Paths in stored order, without blanks or repeats. */
    fun split(stored: String?): List<String> {
        if (stored.isNullOrEmpty()) return emptyList()
        val seen = LinkedHashSet<String>()
        stored.split('\n', '\r').forEach { part ->
            val path = part.trim()
            if (path.isNotEmpty()) seen.add(path)
        }
        return seen.toList()
    }

    /** Text to store, or null when there is no photo left. */
    fun join(paths: List<String>): String? {
        val clean = split(paths.joinToString(SEPARATOR))
        return clean.takeIf { it.isNotEmpty() }?.joinToString(SEPARATOR)
    }
}
