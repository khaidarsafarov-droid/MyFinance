package com.truckerload

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class ManifestStoragePermissionTest {

    @Test
    fun manifestDoesNotRequestLegacyStorageAndKeepsExactAlarm() {
        val manifest = listOf(
            File("src/main/AndroidManifest.xml"),
            File("app/src/main/AndroidManifest.xml"),
        ).firstOrNull(File::isFile)?.readText() ?: error("missing AndroidManifest.xml")
        assertFalse(manifest.contains("WRITE_EXTERNAL_STORAGE"))
        assertFalse(manifest.contains("READ_EXTERNAL_STORAGE"))
        assertTrue(manifest.contains("SCHEDULE_EXACT_ALARM"))
    }
}
