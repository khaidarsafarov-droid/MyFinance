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

        val wasTruncated = raw.length > maxChars
        val bounded = if (wasTruncated) raw.substring(0, maxChars) else raw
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

    fun rejectIfTooLarge(byteCount: Int, maxBytes: Int = MAX_DOCUMENT_BYTES): Boolean =
        byteCount > maxBytes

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
        val sampleLen = minOf(text.length, PRINTABLE_SAMPLE)
        if (sampleLen == 0) return false
        val printable = text.take(sampleLen).count { isAllowedChar(it) }
        return printable.toDouble() / sampleLen < MIN_PRINTABLE_RATIO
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

    private fun isAllowedChar(ch: Char): Boolean {
        if (ch == '\n' || ch == '\r' || ch == '\t') return true
        return !ch.isISOControl()
    }
}
