package com.truckerload.utils

import java.io.ByteArrayOutputStream
import java.io.InputStream

/** Reads a stream up to [maxBytes], failing instead of silently truncating. */
object BoundedByteRead {
    const val ERROR_TOO_LARGE = "file_too_large"

    private const val BUFFER_SIZE = 8 * 1024

    fun read(stream: InputStream, maxBytes: Int, knownSize: Long? = null): ByteArray {
        if (knownSize != null && knownSize > maxBytes) {
            error(ERROR_TOO_LARGE)
        }
        val out = ByteArrayOutputStream()
        val buf = ByteArray(BUFFER_SIZE)
        var total = 0
        while (true) {
            val n = stream.read(buf)
            if (n <= 0) break
            total += n
            if (total > maxBytes) error(ERROR_TOO_LARGE)
            out.write(buf, 0, n)
        }
        return out.toByteArray()
    }
}
