package com.truckerload.domain.ocr

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.IOException
import java.io.InputStream
import java.security.MessageDigest

class TessDataInstallerTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val bytes = "tessdata model bytes".toByteArray()
    private val model = TessDataInstaller.Model("tst", sha(bytes))

    private fun sha(data: ByteArray): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(data)
        return digest.joinToString("") { "%02x".format(it) }
    }

    @Test
    fun copiesVerifiedModelAndLeavesNoTempFile() {
        val dir = folder.newFolder()
        assertTrue(TessDataInstaller.install(model, dir) { bytes.inputStream() })
        assertEquals(String(bytes), dir.resolve("tst.traineddata").readText())
        assertFalse(dir.resolve("tst.traineddata.tmp").exists())
        assertEquals(model.sha256, dir.resolve("tst.traineddata.sha256").readText())
    }

    @Test
    fun rejectsCorruptCopyWithoutTouchingTarget() {
        val dir = folder.newFolder()
        assertFalse(TessDataInstaller.install(model, dir) { "cut off".toByteArray().inputStream() })
        assertFalse(dir.resolve("tst.traineddata").exists())
        assertFalse(dir.resolve("tst.traineddata.tmp").exists())
    }

    @Test
    fun replacesPoisonedFileFromAnOldDownload() {
        val dir = folder.newFolder()
        dir.resolve("tst.traineddata").writeText("x".repeat(60_000))
        assertTrue(TessDataInstaller.install(model, dir) { bytes.inputStream() })
        assertEquals(String(bytes), dir.resolve("tst.traineddata").readText())
    }

    @Test
    fun verifiedMarkerSkipsTheCopy() {
        val dir = folder.newFolder()
        assertTrue(TessDataInstaller.install(model, dir) { bytes.inputStream() })
        val failing = { BrokenStream() }
        assertTrue(TessDataInstaller.install(model, dir, failing))
    }

    @Test
    fun readErrorReportsFailure() {
        val dir = folder.newFolder()
        val failing = { BrokenStream() }
        assertFalse(TessDataInstaller.install(model, dir, failing))
        assertFalse(dir.resolve("tst.traineddata.tmp").exists())
    }

    @Test
    fun bundledModelsAreEngAndRus() {
        assertEquals(listOf("eng", "rus"), TessDataInstaller.MODELS.map { it.lang })
    }

    private class BrokenStream : InputStream() {
        override fun read(): Int = throw IOException("no")
    }
}
