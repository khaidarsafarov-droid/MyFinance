package com.truckerload.sync

import android.content.Context
import java.io.File
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class TelegramMessageArchiveIndexTest {

    private lateinit var context: Context
    private lateinit var userId: String

    @Before
    fun setUp() {
        context = RuntimeEnvironment.getApplication()
        userId = "archive_${System.nanoTime()}"
        TelegramMessageArchive.clearIndexForTests()
    }

    @After
    fun tearDown() {
        archiveFile().delete()
        TelegramMessageArchive.clearIndexForTests()
    }

    @Test
    fun duplicatesAreSkipped_andTheFileIsNotReReadPerMessage() {
        val archive = TelegramMessageArchive(context, userId)
        val started = System.nanoTime()
        repeat(MESSAGES) { i -> archive.append("Load $i Dallas TX to Memphis TN", 1_700_000_000L + i, updateId = i.toLong()) }
        repeat(MESSAGES) { i -> archive.append("Load $i Dallas TX to Memphis TN", 1_700_000_000L + i) }
        repeat(MESSAGES) { i -> archive.append("different text $i", null, updateId = i.toLong()) }
        val elapsedMs = (System.nanoTime() - started) / 1_000_000

        assertEquals(MESSAGES, archive.count())
        assertEquals(MESSAGES, archiveFile().readLines().count { it.isNotBlank() })
        // The old code re-read the whole file per message (quadratic). Generous bound for CI.
        assertTrue("append took ${elapsedMs}ms", elapsedMs < 5_000)
    }

    @Test
    fun indexIsLoadedFromAnExistingFile() {
        TelegramMessageArchive(context, userId).append("rate 2500 Chicago", 1L, updateId = 77L)
        TelegramMessageArchive.clearIndexForTests()

        val reopened = TelegramMessageArchive(context, userId)
        reopened.append("rate 2500 Chicago", 2L)
        reopened.append("other text", 3L, updateId = 77L)

        assertEquals(1, reopened.count())
    }

    @Test
    fun outsideChangesToTheFileRebuildTheIndex() {
        val archive = TelegramMessageArchive(context, userId)
        archive.append("first message", 1L, updateId = 1L)

        // Account copy / restore replaced the file behind the cached index.
        archiveFile().delete()
        archive.append("first message", 1L, updateId = 1L)
        assertEquals(1, archive.count())

        val copied = org.json.JSONObject()
            .put("text", "copied from another account")
            .put("hash", "copied from another account".hashCode())
            .put("dateSeconds", 5L)
            .put("updateId", 9L)
        archiveFile().appendText(copied.toString() + "\n" + "{broken json\n")
        archive.append("copied from another account", 5L)
        archive.append("anything", 6L, updateId = 9L)

        assertEquals(listOf("first message", "copied from another account"), archive.getAll().map { it.text })
    }

    private fun archiveFile(): File =
        File(context.filesDir, "telegram_message_archive_${com.truckerload.data.preferences.AccountIds.sanitizeFilePart(userId)}.jsonl")

    private companion object {
        const val MESSAGES = 1000
    }
}
