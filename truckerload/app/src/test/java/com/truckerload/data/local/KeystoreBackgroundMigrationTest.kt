package com.truckerload.data.local

import android.security.keystore.UserNotAuthenticatedException
import java.io.File
import java.util.concurrent.Callable
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Moving existing wraps from the unlocked-device-only key to the background key
 * must never lose the journal passphrase or the bot token.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28])
class KeystoreBackgroundMigrationTest {

    private lateinit var dir: File
    private lateinit var legacyKey: SecretKey
    private lateinit var backgroundKey: SecretKey

    @Before
    fun setUp() {
        dir = File(System.getProperty("java.io.tmpdir"), "tl-bg-${System.nanoTime()}").apply { mkdirs() }
        legacyKey = aesKey()
        backgroundKey = aesKey()
    }

    @Test
    fun legacyWrap_isRewrappedOnRead_andKeepsTheSamePassphrase() {
        val wrap = File(dir, "db.wrap")
        val passphrase = writeLegacyPassphrase(wrap)
        val original = wrap.readBytes()

        val read = DatabasePassphraseStore(wrap, cipher()).getOrCreate()

        assertArrayEquals(passphrase, read)
        assertEquals(BackgroundKeyPassphraseCipher.FORMAT_BACKGROUND, wrap.readBytes()[0])
        assertArrayEquals("old wrap is kept next to the new one", original, legacyCopy(wrap).readBytes())
        // Second read uses the new wrap and changes nothing.
        val migrated = wrap.readBytes()
        assertArrayEquals(passphrase, DatabasePassphraseStore(wrap, cipher()).getOrCreate())
        assertArrayEquals(migrated, wrap.readBytes())
    }

    @Test
    fun migratedWrap_readsWithTheBackgroundKeyAlone() {
        val wrap = File(dir, "db.wrap")
        val passphrase = writeLegacyPassphrase(wrap)
        DatabasePassphraseStore(wrap, cipher()).getOrCreate()

        // Locked screen: the old key cannot be used at all.
        val lockedLegacy = cipher(legacy = { throw UserNotAuthenticatedException("locked") })
        assertArrayEquals(passphrase, DatabasePassphraseStore(wrap, lockedLegacy).getOrCreate())
    }

    @Test
    fun lockedRead_beforeMigration_throwsLocked_andChangesNothing() {
        val wrap = File(dir, "db.wrap")
        writeLegacyPassphrase(wrap)
        val original = wrap.readBytes()
        val locked = cipher(legacy = { throw UserNotAuthenticatedException("locked") })

        try {
            DatabasePassphraseStore(wrap, locked).getOrCreate()
            fail("a locked read must not return or create a passphrase")
        } catch (expected: KeystoreLockedException) {
            assertTrue(KeystoreLock.isLockFailure(expected))
        }
        assertArrayEquals(original, wrap.readBytes())
        assertFalse(legacyCopy(wrap).exists())
    }

    @Test
    fun deviceLockedFailure_isReportedAsLocked() {
        val wrap = File(dir, "db.wrap")
        writeLegacyPassphrase(wrap)
        val failing = cipher(legacy = { throw java.security.InvalidKeyException("keystore said no") })

        val result = runCatching { DatabasePassphraseStore(wrap, failing, isDeviceLocked = { true }).getOrCreate() }

        assertTrue(result.exceptionOrNull() is KeystoreLockedException)
    }

    @Test
    fun unlockedUnwrapFailure_keepsTheOldError_andDoesNotReplaceTheWrap() {
        val wrap = File(dir, "db.wrap")
        writeLegacyPassphrase(wrap)
        val original = wrap.readBytes()
        val wrongKey = cipher(legacy = { aesKey() })

        val result = runCatching { DatabasePassphraseStore(wrap, wrongKey).getOrCreate() }

        val error = result.exceptionOrNull()
        assertTrue(error is IllegalStateException && error !is KeystoreLockedException)
        assertTrue(error!!.message!!.contains("could not be unwrapped"))
        assertArrayEquals(original, wrap.readBytes())
    }

    @Test
    fun failedRewrap_leavesTheOldWrap_andTheReadStillSucceeds() {
        val wrap = File(dir, "db.wrap")
        val passphrase = writeLegacyPassphrase(wrap)
        val original = wrap.readBytes()
        val noBackgroundKey = BackgroundKeyPassphraseCipher(
            legacyKey = { legacyKey },
            backgroundKey = { null },
            createBackgroundKey = { throw java.security.ProviderException("keystore full") },
            rewrapLegacy = { true },
        )

        assertArrayEquals(passphrase, DatabasePassphraseStore(wrap, noBackgroundKey).getOrCreate())
        assertArrayEquals(original, wrap.readBytes())
        // Next read with a working Keystore migrates normally.
        assertArrayEquals(passphrase, DatabasePassphraseStore(wrap, cipher()).getOrCreate())
        assertEquals(BackgroundKeyPassphraseCipher.FORMAT_BACKGROUND, wrap.readBytes()[0])
    }

    @Test
    fun rewrapThatDoesNotRoundTrip_isRolledBack() {
        val wrap = File(dir, "db.wrap")
        val passphrase = writeLegacyPassphrase(wrap)
        val original = wrap.readBytes()
        // createBackgroundKey hands out a key the reader never sees: the new wrap cannot decrypt.
        val mismatched = BackgroundKeyPassphraseCipher(
            legacyKey = { legacyKey },
            backgroundKey = { backgroundKey },
            createBackgroundKey = { aesKey() },
            rewrapLegacy = { true },
        )

        assertArrayEquals(passphrase, DatabasePassphraseStore(wrap, mismatched).getOrCreate())
        assertArrayEquals(original, wrap.readBytes())
    }

    @Test
    fun brokenNewWrap_isRecoveredFromTheKeptOldWrap() {
        val wrap = File(dir, "db.wrap")
        val passphrase = writeLegacyPassphrase(wrap)
        DatabasePassphraseStore(wrap, cipher()).getOrCreate()
        // The background key is lost (or the new wrap damaged) after migration.
        val lostBackground = BackgroundKeyPassphraseCipher(
            legacyKey = { legacyKey },
            backgroundKey = { null },
            createBackgroundKey = { backgroundKey },
            rewrapLegacy = { true },
        )

        assertArrayEquals(passphrase, DatabasePassphraseStore(wrap, lostBackground).getOrCreate())
        assertArrayEquals(passphrase, DatabasePassphraseStore(wrap, cipher()).getOrCreate())
    }

    @Test
    fun beforeAndroid15_legacyWrapIsLeftAsIs() {
        val wrap = File(dir, "db.wrap")
        val passphrase = writeLegacyPassphrase(wrap)
        val original = wrap.readBytes()

        assertArrayEquals(passphrase, DatabasePassphraseStore(wrap, cipher(rewrap = false)).getOrCreate())
        assertArrayEquals(original, wrap.readBytes())
        assertFalse(legacyCopy(wrap).exists())
    }

    @Test
    fun newInstall_writesTheBackgroundFormat() {
        val wrap = File(dir, "db.wrap")
        val created = DatabasePassphraseStore(wrap, cipher()).getOrCreate()

        assertEquals(DatabasePassphraseStore.PASSPHRASE_BYTES, created.size)
        assertEquals(BackgroundKeyPassphraseCipher.FORMAT_BACKGROUND, wrap.readBytes()[0])
        assertArrayEquals(created, DatabasePassphraseStore(wrap, cipher()).getOrCreate())
    }

    @Test
    fun concurrentFirstReads_allSeeOnePassphrase() {
        val wrap = File(dir, "db.wrap")
        val passphrase = writeLegacyPassphrase(wrap)
        val pool = Executors.newFixedThreadPool(THREADS)
        val start = CountDownLatch(1)
        try {
            val results = (1..THREADS).map {
                pool.submit(
                    Callable {
                        start.await()
                        DatabasePassphraseStore(wrap, cipher()).getOrCreate()
                    },
                )
            }
            start.countDown()
            results.forEach { assertArrayEquals(passphrase, it.get(10, TimeUnit.SECONDS)) }
        } finally {
            pool.shutdownNow()
        }
        assertArrayEquals(passphrase, DatabasePassphraseStore(wrap, cipher()).getOrCreate())
        assertEquals(BackgroundKeyPassphraseCipher.FORMAT_BACKGROUND, wrap.readBytes()[0])
    }

    @Test
    fun token_rewrapAndReplace_dropsTheStaleOldCopy() {
        val tokenFile = File(dir, "token.bin")
        tokenFile.writeBytes(AesGcmPassphraseCipher(legacyKey).wrap("123:old".toByteArray()))
        val secret = WrappedSecretFile(tokenFile, cipher())

        assertEquals("123:old", secret.read()!!.toString(Charsets.UTF_8))
        assertTrue(legacyCopy(tokenFile).exists())

        secret.write("456:new".toByteArray())
        assertFalse("a replaced token must not come back from the old copy", legacyCopy(tokenFile).exists())
        assertEquals("456:new", WrappedSecretFile(tokenFile, cipher()).read()!!.toString(Charsets.UTF_8))

        secret.delete()
        assertFalse(tokenFile.exists())
        assertEquals(null, WrappedSecretFile(tokenFile, cipher()).read())
    }

    private fun writeLegacyPassphrase(wrap: File): ByteArray {
        val passphrase = ByteArray(DatabasePassphraseStore.PASSPHRASE_BYTES) { (it * 7 + 3).toByte() }
        wrap.writeBytes(AesGcmPassphraseCipher(legacyKey).wrap(passphrase))
        return passphrase
    }

    private fun cipher(
        legacy: () -> SecretKey? = { legacyKey },
        rewrap: Boolean = true,
    ) = BackgroundKeyPassphraseCipher(
        legacyKey = legacy,
        backgroundKey = { backgroundKey },
        createBackgroundKey = { backgroundKey },
        rewrapLegacy = { rewrap },
    )

    private fun legacyCopy(file: File) = File(file.path + WrappedSecretFile.LEGACY_SUFFIX)

    private fun aesKey(): SecretKey = KeyGenerator.getInstance("AES").apply { init(256) }.generateKey()

    private companion object {
        const val THREADS = 8
    }
}
