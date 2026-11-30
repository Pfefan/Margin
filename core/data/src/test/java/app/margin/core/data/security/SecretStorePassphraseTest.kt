package app.margin.core.data.security

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import java.io.File
import java.security.SecureRandom
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
internal class SecretStorePassphraseTest {
    private lateinit var context: Context
    private val events = mutableListOf<String>()

    private val passThroughCipher =
        object : SecretCipher {
            override fun encrypt(
                plaintext: ByteArray,
                associatedData: ByteArray,
            ): ByteArray = plaintext

            override fun decrypt(
                ciphertext: ByteArray,
                associatedData: ByteArray,
            ): ByteArray = ciphertext
        }

    private val recordingLogger = DiagnosticLogger { events.add(it) }

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
    }

    @After
    fun tearDown() {
        File(context.filesDir, "datastore").deleteRecursively()
    }

    private fun newStore(): SecretStore = SecretStore(context, passThroughCipher, recordingLogger)

    @Test
    fun `passphrase is identical when read back by a second store instance`() {
        val key = uniqueKey("stable")
        val first = runBlocking { newStore().readOrCreatePassphrase(key) }
        events.clear()
        val second = runBlocking { newStore().readOrCreatePassphrase(key) }
        assertArrayEquals(first, second)
        assertTrue(events.contains("key: loaded"))
    }

    @Test
    fun `passphrase does not survive clear and recreate`() {
        val key = uniqueKey("clear")
        val first = runBlocking { newStore().readOrCreatePassphrase(key) }
        runBlocking { newStore().clearSecret(key) }
        val second = runBlocking { newStore().readOrCreatePassphrase(key) }
        assertFalse(first.contentEquals(second))
    }

    @Test
    fun `generated passphrase is printable ascii`() {
        val key = uniqueKey("ascii")
        val passphrase = runBlocking { newStore().readOrCreatePassphrase(key) }
        passphrase.forEach { byte -> assertFalse(byte < ASCII_MIN || byte > ASCII_MAX) }
        assertTrue(events.contains("key: created"))
    }

    @Test
    fun `passphrase written by the previous release is recovered`() {
        val key = uniqueKey("legacy")
        val legacyRaw = ByteArray(LEGACY_BYTES).also { SecureRandom().nextBytes(it) }
        runBlocking {
            newStore().writeSecret(key, String(legacyRaw, Charsets.ISO_8859_1))
        }
        events.clear()
        val recovered = runBlocking { newStore().readOrCreatePassphrase(key) }
        assertArrayEquals(legacyRaw, recovered)
        assertTrue(events.contains("key: loaded"))
    }

    @Test
    fun `readOrCreatePassphrase refuses to regenerate when the database already exists`() {
        val key = uniqueKey("refuse")
        runBlocking { newStore().readOrCreatePassphrase(key) }
        runBlocking { newStore().clearSecret(key) }
        events.clear()
        assertThrows(MissingPassphraseException::class.java) {
            runBlocking { newStore().readOrCreatePassphrase(key) { true } }
        }
        assertEquals(emptyList<String>(), events)
    }

    @Test
    fun `api key round-trips as utf-8 text`() {
        val key = uniqueKey("apikey")
        runBlocking { newStore().writeSecret(key, SAMPLE_API_KEY) }
        val read = runBlocking { newStore().readSecret(key) }
        assertEquals(SAMPLE_API_KEY, read)
    }

    private fun uniqueKey(tag: String): String = "test_passphrase_$tag"

    companion object {
        private const val LEGACY_BYTES = 32
        private const val ASCII_MIN = 0x30
        private const val ASCII_MAX = 0x7a
        private const val SAMPLE_API_KEY = "ci-4f9b2e7d8a1c0d3f6b5a4e2c1d0f8a9b"
    }
}
