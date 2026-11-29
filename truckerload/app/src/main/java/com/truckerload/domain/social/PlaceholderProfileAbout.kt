package com.truckerload.domain.social

/**
 * Detects leftover demo "about" text that used to be hardcoded in Russian
 * (and any later locale copies of the same placeholder).
 */
object PlaceholderProfileAbout {
    private val markers = listOf(
        "Дальнобойщик",
        "открытые дороги",
        "truck driver who loves the open road",
        "conducteur routier",
        "camionero que ama",
    )

    fun isPlaceholder(about: String): Boolean = markers.any { marker -> about.contains(marker, ignoreCase = true) }
}
