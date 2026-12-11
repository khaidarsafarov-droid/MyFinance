package com.truckerload.domain.parser

import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.TimeoutException

/**
 * Guards parser input: size limits, binary/garbage rejection, and timed I/O
 * so a broken ZIP/PDF cannot hang or blow the heap before strategies run.
 */
object ParseInputSanitizer {
    /** 128 KB of text is enough for a rate confirmation and stays safe for Regex. */
    const val MAX_SINGLE_DOC_CHARS = 128 * 1024
    const val MAX_DOCUMENT_BYTES = 8 * 1024 * 1024
    const val IO_TIMEOUT_MS = 8_000L
    private const val MIN_PRINTABLE_RATIO = 0.70
    private const val PRINTABLE_SAMPLE = 2048

    sealed class SanitizeResult {
        data class Clean(val text: String, val wasTruncated: Boolean) : SanitizeResult()
        data class Rejected(val reason: RejectReason) : SanitizeResult()
    }

    enum class RejectReason {
        EMPTY_OR_BLANK,
        BINARY_GARBAGE,
        TOO_LARGE,
    }

    @Suppress("ReturnCount")
    fun sanitize(raw: String?, maxChars: Int = MAX_SINGLE_DOC_CHARS): SanitizeResult {
        if (raw.isNullOrBlank()) return SanitizeResult.Rejected(RejectReason.EMPTY_OR_BLANK)

        val stripped = stripInvisibles(raw)
        val wasTruncated = stripped.length > maxChars
        val bounded = safePrefix(stripped, maxChars)
        if (isMostlyBinary(bounded)) {
            return SanitizeResult.Rejected(RejectReason.BINARY_GARBAGE)
        }

        val cleaned = scrubControls(bounded).trim()
        return if (cleaned.isBlank()) {
            SanitizeResult.Rejected(RejectReason.EMPTY_OR_BLANK)
        } else {
            SanitizeResult.Clean(cleaned, wasTruncated)
        }
    }

    fun rejectIfTooLarge(byteCount: Int, maxBytes: Int = MAX_DOCUMENT_BYTES): Boolean = byteCount > maxBytes

    /**
     * Runs blocking document I/O with a deadline. Returns null on timeout or any
     * failure so a corrupt ZIP/PDF never bubbles to the caller.
     */
    @Suppress("TooGenericExceptionCaught", "SwallowedException")
    fun <T> runWithTimeout(timeoutMs: Long = IO_TIMEOUT_MS, block: () -> T): T? {
        val executor = Executors.newSingleThreadExecutor { runnable ->
            Thread(runnable, "parse-io-timeout").apply { isDaemon = true }
        }
        return try {
            executor.submit(block).get(timeoutMs, TimeUnit.MILLISECONDS)
        } catch (_: TimeoutException) {
            null
        } catch (e: kotlin.coroutines.cancellation.CancellationException) {
            throw e
        } catch (_: Throwable) {
            null
        } finally {
            executor.shutdownNow()
        }
    }

    private fun isMostlyBinary(text: String): Boolean {
        if (text.isEmpty()) return false
        return sampleWindows(text).any { window ->
            val printable = window.count { isAllowedChar(it) }
            printable.toDouble() / window.length < MIN_PRINTABLE_RATIO
        }
    }

    private fun sampleWindows(text: String): List<String> {
        val size = minOf(text.length, PRINTABLE_SAMPLE)
        if (text.length <= size) return listOf(text)
        val middle = (text.length - size) / 2
        return listOf(
            text.substring(0, size),
            text.substring(middle, middle + size),
            text.substring(text.length - size),
        )
    }

    private fun safePrefix(text: String, maxChars: Int): String {
        if (text.length <= maxChars) return text
        var end = maxChars
        if (end > 0 && text[end - 1].isHighSurrogate()) end -= 1
        return text.substring(0, end)
    }

    /** Zero-width and soft hyphen characters are removed, not turned into spaces. */
    private fun stripInvisibles(text: String): String {
        if (text.none { it in INVISIBLES }) return text
        return buildString(text.length) {
            for (ch in text) {
                if (ch !in INVISIBLES) append(ch)
            }
        }
    }

    private fun scrubControls(text: String): String = buildString(text.length) {
        for (ch in text) {
            when {
                ch == '\u0000' -> continue
                !isAllowedChar(ch) -> append(' ')
                else -> append(ch)
            }
        }
    }

    private val INVISIBLES = setOf('\u200B', '\u200C', '\u200D', '\uFEFF', '\u2060', '\u00AD')

    private fun isAllowedChar(ch: Char): Boolean {
        if (ch == '\n' || ch == '\r' || ch == '\t') return true
        return !ch.isISOControl()
    }
}
