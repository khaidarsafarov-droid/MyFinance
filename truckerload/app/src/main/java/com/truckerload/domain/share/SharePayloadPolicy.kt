package com.truckerload.domain.share

import java.security.MessageDigest
import java.util.Locale

/**
 * Caps and checks for bytes that arrived from another app.
 * The sender's file name is never used as a path.
 */
sealed class DeclaredMime {
    data class Use(val mime: String) : DeclaredMime()
    data object OctetRejected : DeclaredMime()
    data object Rejected : DeclaredMime()
}

object SharePayloadPolicy {

    const val MAX_FILES = 8
    const val MAX_FILE_BYTES = 20L * 1024 * 1024
    const val MAX_TOTAL_BYTES = 40L * 1024 * 1024

    enum class Sniffed {
        PDF,
        JPEG,
        PNG,
        GIF,
        WEBP,
        HEIC,
        ZIP,
        OLE,
        TEXT,
        UNKNOWN,
    }

    fun isAllowedMime(mime: String?): Boolean {
        val type = mime?.substringBefore(';')?.trim()?.lowercase(Locale.US).orEmpty()
        return type == "text/plain" ||
            type == "application/pdf" ||
            type.startsWith("image/") ||
            type == ShareOctetNames.MIME_XLSX ||
            type == ShareOctetNames.MIME_XLS ||
            type == ShareOctetNames.MIME_CSV ||
            type == ShareOctetNames.MIME_CSV_ALT ||
            type == "application/csv"
    }

    fun extensionFor(mime: String?): String = when (
        mime?.substringBefore(';')?.trim()?.lowercase(Locale.US).orEmpty()
    ) {
        "application/pdf" -> "pdf"
        ShareOctetNames.MIME_XLSX -> "xlsx"
        ShareOctetNames.MIME_XLS -> "xls"
        ShareOctetNames.MIME_CSV, ShareOctetNames.MIME_CSV_ALT, "application/csv" -> "csv"
        "image/png" -> "png"
        "image/gif" -> "gif"
        "image/webp" -> "webp"
        "image/heic", "image/heif" -> "heic"
        "text/plain" -> "txt"
        else -> if (mime.orEmpty().startsWith("image/")) "jpg" else "bin"
    }

    /** Path segment we invent. The argument is only the mime, never the sender's name. */
    fun storageStem(index: Int): String = "share-$index"

    /**
     * Label stored next to the scan. Slashes and traversal are stripped.
     * Empty or hostile names become "shared".
     */
    fun displayLabel(raw: String?): String {
        val base = raw
            ?.substringAfterLast('/')
            ?.substringAfterLast('\\')
            ?.trim()
            .orEmpty()
        val cleaned = base
            .replace(Regex("""[^A-Za-z0-9._ -]"""), "")
            .trim('.', ' ', '-')
            .take(60)
            .trim()
        if (cleaned.isBlank() || cleaned == "." || cleaned == "..") return "shared"
        return cleaned
    }

    fun sniff(header: ByteArray): Sniffed {
        if (startsWith(header, ZIP_MAGIC)) return Sniffed.ZIP
        if (startsWith(header, OLE_MAGIC)) return Sniffed.OLE
        if (header.size >= 5 && header.copyOfRange(0, 5).contentEquals(PDF)) return Sniffed.PDF
        if (header.size >= 3 && header[0] == 0xFF.toByte() && header[1] == 0xD8.toByte() &&
            header[2] == 0xFF.toByte()
        ) {
            return Sniffed.JPEG
        }
        if (header.size >= 8 && header.copyOfRange(0, 8).contentEquals(PNG)) return Sniffed.PNG
        if (header.size >= 6) {
            val gif = header.copyOfRange(0, 6).toString(Charsets.US_ASCII)
            if (gif == "GIF87a" || gif == "GIF89a") return Sniffed.GIF
        }
        if (header.size >= 12 &&
            header.copyOfRange(0, 4).contentEquals(RIFF) &&
            header.copyOfRange(8, 12).contentEquals(WEBP)
        ) {
            return Sniffed.WEBP
        }
        if (isHeic(header)) return Sniffed.HEIC
        if (header.isEmpty()) return Sniffed.UNKNOWN
        if (header.any { it == 0.toByte() }) return Sniffed.UNKNOWN
        return Sniffed.TEXT
    }

    fun mimeAgrees(declared: String?, sniffed: Sniffed): Boolean {
        val mime = declared?.substringBefore(';')?.trim()?.lowercase(Locale.US).orEmpty()
        if (!isAllowedMime(mime)) return false
        return when (sniffed) {
            Sniffed.PDF -> mime == "application/pdf"

            Sniffed.JPEG, Sniffed.PNG, Sniffed.GIF, Sniffed.WEBP, Sniffed.HEIC ->
                mime.startsWith("image/")

            Sniffed.ZIP -> mime == ShareOctetNames.MIME_XLSX || mime == ShareOctetNames.MIME_XLS

            Sniffed.OLE -> mime == ShareOctetNames.MIME_XLS

            Sniffed.TEXT -> textMime(mime)

            Sniffed.UNKNOWN -> false
        }
    }

    /**
     * Picks a concrete type. Octet-stream is accepted only when the display name or URI
     * ends in xlsx, xls, csv, or pdf. Anything else with that type is [DeclaredMime.OctetRejected].
     */
    fun chooseDeclaredMime(intent: String?, resolvedMime: String?, name: String?, uri: String?): DeclaredMime {
        val resolved = clean(resolvedMime)
        val declared = clean(intent)
        val direct = directMime(resolved, declared)
        return if (direct != null) {
            DeclaredMime.Use(direct)
        } else {
            octetChoice(resolved, declared, name, uri)
        }
    }

    private fun directMime(resolved: String, declared: String): String? {
        val specific = when {
            isSpecific(resolved) -> resolved
            isSpecific(declared) -> declared
            else -> null
        }
        if (specific != null) return specific
        val wildcard = isAllowedMime(declared) && declared != ShareOctetNames.MIME_OCTET
        return declared.takeIf { wildcard }
    }

    private fun octetChoice(resolved: String, declared: String, displayName: String?, uri: String?): DeclaredMime {
        if (!treatAsOctet(resolved, declared)) return DeclaredMime.Rejected
        val mapped = ShareOctetNames.mimeForExtension(displayName, uri)
        return if (mapped == null) DeclaredMime.OctetRejected else DeclaredMime.Use(mapped)
    }

    private fun treatAsOctet(resolved: String, declared: String): Boolean {
        if (resolved == ShareOctetNames.MIME_OCTET || declared == ShareOctetNames.MIME_OCTET) return true
        return resolved.isEmpty() && declared.isEmpty()
    }

    private fun textMime(mime: String): Boolean = mime == "text/plain" || csvMime(mime)

    private fun csvMime(mime: String): Boolean =
        mime == ShareOctetNames.MIME_CSV || mime == ShareOctetNames.MIME_CSV_ALT || mime == "application/csv"

    private fun startsWith(header: ByteArray, magic: ByteArray): Boolean {
        if (header.size < magic.size) return false
        return header.copyOfRange(0, magic.size).contentEquals(magic)
    }

    private fun isSpecific(mime: String): Boolean = allowedSpecific(mime)

    private fun allowedSpecific(mime: String): Boolean {
        if (!isAllowedMime(mime) || mime.endsWith("/*")) return false
        return mime != ShareOctetNames.MIME_OCTET
    }

    private fun clean(mime: String?): String = mime?.substringBefore(';')?.trim()?.lowercase(Locale.US).orEmpty()

    fun sha256(bytes: ByteArray): String = MessageDigest.getInstance("SHA-256")
        .digest(bytes)
        .joinToString("") { byte -> "%02x".format(byte) }

    private fun isHeic(header: ByteArray): Boolean {
        if (header.size < 12) return false
        if (!header.copyOfRange(4, 8).contentEquals(FTYP)) return false
        val brand = header.copyOfRange(8, 12).toString(Charsets.US_ASCII).lowercase(Locale.US)
        return brand in HEIC_BRANDS
    }

    private val PDF = "%PDF-".toByteArray(Charsets.US_ASCII)
    private val ZIP_MAGIC = "PK".toByteArray(Charsets.US_ASCII)

    @Suppress("MagicNumber")
    private val OLE_MAGIC = byteArrayOf(0xD0.toByte(), 0xCF.toByte(), 0x11, 0xE0.toByte())
    private val PNG = byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A)
    private val RIFF = "RIFF".toByteArray(Charsets.US_ASCII)
    private val WEBP = "WEBP".toByteArray(Charsets.US_ASCII)
    private val FTYP = "ftyp".toByteArray(Charsets.US_ASCII)
    private val HEIC_BRANDS = setOf("heic", "heix", "heif", "mif1", "msf1")
}
