package com.truckerload.utils

import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale
import java.util.UUID

/**
 * Bare media file names shared with iOS: `img_`, `rcpt_`, `scan_`, `doc_` + `yyyyMMdd_HHmmss_<6hex>`.
 * No folders and no spaces, so backups and the resolver can move files between devices.
 */
object MediaNames {
    private val stamp = DateTimeFormatter.ofPattern("yyyyMMdd_HHmmss", Locale.US)
    private const val HEX_LENGTH = 6

    fun bare(prefix: String, extension: String, now: LocalDateTime = LocalDateTime.now()): String {
        val hex = UUID.randomUUID().toString().replace("-", "").take(HEX_LENGTH)
        val ext = extension.lowercase(Locale.US).filter { it.isLetterOrDigit() }.ifBlank { "bin" }
        return "${prefix}_${stamp.format(now)}_$hex.$ext"
    }

    private val pattern = Regex("""^(img|rcpt|scan|doc)_\d{8}_\d{6}_[0-9a-f]{6}\.[a-z0-9]+$""")

    fun isBare(name: String): Boolean = pattern.matches(name)
}
