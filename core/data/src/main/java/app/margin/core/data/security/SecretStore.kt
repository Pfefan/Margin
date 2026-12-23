package app.margin.core.data.security

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import dagger.hilt.android.qualifiers.ApplicationContext
import java.security.SecureRandom
import java.util.Base64
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking

private val Context.secureStore: DataStore<Preferences> by preferencesDataStore(name = "secure_settings")

@Singleton
internal class SecretStore
    @Inject
    constructor(
        @param:ApplicationContext private val context: Context,
        private val cipher: SecretCipher,
        private val logger: DiagnosticLogger,
    ) {
        suspend fun readSecret(key: String): String? {
            val stored = context.secureStore.data.first()[stringPreferencesKey(key)] ?: return null
            return String(cipher.decrypt(Base64.getDecoder().decode(stored), key.toByteArray()), Charsets.UTF_8)
        }

        suspend fun writeSecret(
            key: String,
            value: String,
        ) {
            val encrypted = cipher.encrypt(value.toByteArray(Charsets.UTF_8), key.toByteArray())
            context.secureStore.edit { prefs ->
                prefs[stringPreferencesKey(key)] = Base64.getEncoder().encodeToString(encrypted)
            }
        }

        suspend fun readOrCreatePassphrase(
            key: String,
            dbExists: () -> Boolean = { false },
        ): ByteArray {
            val existing = readSecret(key)
            if (existing != null) {
                logger.event(EVENT_KEY_LOADED)
                return existing.toByteArray(Charsets.ISO_8859_1)
            }
            if (dbExists()) {
                throw MissingPassphraseException()
            }
            val fresh =
                ByteArray(PASSPHRASE_BYTES) {
                    PASSPHRASE_ALPHABET[SECURE_RANDOM.nextInt(PASSPHRASE_ALPHABET.size)].code.toByte()
                }
            writeSecret(key, String(fresh, Charsets.ISO_8859_1))
            logger.event(EVENT_KEY_CREATED)
            return fresh
        }

        fun readOrCreatePassphraseBlocking(
            key: String,
            dbExists: () -> Boolean = { false },
        ): ByteArray =
            runBlocking {
                readOrCreatePassphrase(key, dbExists)
            }

        suspend fun clearSecret(key: String) {
            context.secureStore.edit { prefs -> prefs.remove(stringPreferencesKey(key)) }
        }

        companion object {
            const val KEY_API_KEY = "garmin_api_key"
            const val KEY_API_KEY_EXPIRY = "garmin_api_key_expiry_epoch_day"
            const val KEY_DB_PASSPHRASE = "db_passphrase"
            private const val PASSPHRASE_BYTES = 32
            private const val EVENT_KEY_LOADED = "key: loaded"
            private const val EVENT_KEY_CREATED = "key: created"
            private val PASSPHRASE_ALPHABET =
                buildList {
                    addAll('0'..'9')
                    addAll('a'..'z')
                    addAll('A'..'Z')
                }
            private val SECURE_RANDOM = SecureRandom()
        }
    }

internal class MissingPassphraseException : RuntimeException("database exists but no stored passphrase")
