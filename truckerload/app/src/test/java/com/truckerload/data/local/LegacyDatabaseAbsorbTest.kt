package com.truckerload.data.local

import android.content.Context
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28])
class LegacyDatabaseAbsorbTest {

    private lateinit var context: Context

    @Before
    fun setUp() {
        context = RuntimeEnvironment.getApplication()
        context.getSharedPreferences(LegacyDatabaseAbsorb.META_PREFS, Context.MODE_PRIVATE)
            .edit()
            .clear()
            .apply()
        // Clean leftover DB files from prior tests.
        listOf("local_dev", "cloud-user-1", "cloud-user-2").forEach { id ->
            val f = context.getDatabasePath(AppDatabase.databaseNameFor(id))
            DatabaseFileCopy.deleteDbTree(f)
        }
        DatabaseFileCopy.deleteDbTree(context.getDatabasePath(LegacyDatabaseAbsorb.LEGACY_SINGLE_FILE))
    }

    @Test
    fun notePending_setsPromptWhenLocalDevDbExists() {
        val source = context.getDatabasePath(AppDatabase.databaseNameFor("local_dev"))
        source.parentFile?.mkdirs()
        source.writeBytes(ByteArray(64))

        assertEquals("local_dev", LegacyDatabaseAbsorb.findCandidateSourceId(context, "cloud-user-1"))
        LegacyDatabaseAbsorb.notePendingIfNeeded(context, "cloud-user-1")
        assertTrue(LegacyDatabaseAbsorb.hasPendingPrompt(context, "cloud-user-1"))
        assertEquals("local_dev", LegacyDatabaseAbsorb.pendingSourceLabel(context))
    }

    @Test
    fun decline_clearsPendingAndDoesNotAskAgain() {
        val source = context.getDatabasePath(AppDatabase.databaseNameFor("local_dev"))
        source.parentFile?.mkdirs()
        source.writeBytes(ByteArray(64))

        LegacyDatabaseAbsorb.notePendingIfNeeded(context, "cloud-user-2")
        assertTrue(LegacyDatabaseAbsorb.hasPendingPrompt(context, "cloud-user-2"))

        LegacyDatabaseAbsorb.decline(context, "cloud-user-2")
        assertFalse(LegacyDatabaseAbsorb.hasPendingPrompt(context, "cloud-user-2"))

        LegacyDatabaseAbsorb.notePendingIfNeeded(context, "cloud-user-2")
        assertFalse(
            "Declined absorb must not re-prompt",
            LegacyDatabaseAbsorb.hasPendingPrompt(context, "cloud-user-2"),
        )
    }

    @Test
    fun notePending_setsPromptWhenLegacySingleFileExists() {
        val source = context.getDatabasePath(LegacyDatabaseAbsorb.LEGACY_SINGLE_FILE)
        source.parentFile?.mkdirs()
        source.writeBytes(ByteArray(64))

        assertEquals(
            LegacyDatabaseAbsorb.LEGACY_SINGLE_FILE,
            LegacyDatabaseAbsorb.findCandidateSourceId(context, "cloud-user-1"),
        )
        LegacyDatabaseAbsorb.notePendingIfNeeded(context, "cloud-user-1")
        assertTrue(LegacyDatabaseAbsorb.hasPendingPrompt(context, "cloud-user-1"))
        assertEquals(
            LegacyDatabaseAbsorb.LEGACY_SINGLE_FILE,
            LegacyDatabaseAbsorb.pendingSourceLabel(context),
        )
    }

    @Test
    fun acceptAndCopy_copiesEncryptedJournalAndWrapKeyByteForByte() {
        val sourceName = AppDatabase.databaseNameFor("local_dev")
        val source = context.getDatabasePath(sourceName)
        source.parentFile?.mkdirs()
        // Not a plain SQLite header: a SQLCipher file must not be validated (and deleted) as SQLite.
        val cipherBytes = ByteArray(4096) { (it * 31 + 7).toByte() }
        source.writeBytes(cipherBytes)
        val wrapDir = File(context.filesDir, "room-passphrases").apply { mkdirs() }
        val wrapBytes = byteArrayOf(1, 2, 3, 4, 5)
        File(wrapDir, "$sourceName.wrap").writeBytes(wrapBytes)

        LegacyDatabaseAbsorb.notePendingIfNeeded(context, "cloud-user-1")
        assertTrue(LegacyDatabaseAbsorb.acceptAndCopy(context, "cloud-user-1"))

        val targetName = AppDatabase.databaseNameFor("cloud-user-1")
        assertArrayEquals(cipherBytes, context.getDatabasePath(targetName).readBytes())
        assertArrayEquals(wrapBytes, File(wrapDir, "$targetName.wrap").readBytes())
        assertFalse(File(context.getDatabasePath(targetName).path + ".absorb-staging").exists())
        assertFalse(LegacyDatabaseAbsorb.hasPendingPrompt(context, "cloud-user-1"))
    }

    @Test
    fun copyJournal_failedCopyLeavesExistingTargetUntouched() {
        val targetName = AppDatabase.databaseNameFor("cloud-user-2")
        val target = context.getDatabasePath(targetName)
        target.parentFile?.mkdirs()
        val existing = byteArrayOf(9, 9, 9)
        target.writeBytes(existing)
        val missing = File(context.cacheDir, "no-such-journal.db")

        runCatching { LegacyDatabaseAbsorb.copyJournal(context, missing, targetName) }

        assertArrayEquals(existing, target.readBytes())
    }
}
