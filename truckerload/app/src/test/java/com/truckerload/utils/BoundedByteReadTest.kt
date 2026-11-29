package com.truckerload.utils

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream

class BoundedByteReadTest {

    @Test
    fun read_underLimit_returnsAllBytes() {
        val data = "hello-diesel".toByteArray()
        val got = BoundedByteRead.read(ByteArrayInputStream(data), maxBytes = 1024, knownSize = data.size.toLong())
        assertEquals(data.toList(), got.toList())
    }

    @Test
    fun read_knownSizeOverLimit_throwsWithoutConsuming() {
        val data = ByteArray(32) { 1 }
        val error = runCatching {
            BoundedByteRead.read(ByteArrayInputStream(data), maxBytes = 16, knownSize = 32)
        }.exceptionOrNull()
        assertTrue(error is IllegalStateException)
        assertEquals(BoundedByteRead.ERROR_TOO_LARGE, error?.message)
    }

    @Test
    fun read_streamOverLimit_throwsInsteadOfTruncating() {
        val data = ByteArray(40) { 2 }
        val error = runCatching {
            BoundedByteRead.read(ByteArrayInputStream(data), maxBytes = 16)
        }.exceptionOrNull()
        assertTrue(error is IllegalStateException)
        assertEquals(BoundedByteRead.ERROR_TOO_LARGE, error?.message)
    }
}
