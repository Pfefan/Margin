package app.margin.core.data.api

import app.margin.core.data.security.SecretStore
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

@Singleton
internal class BearerTokenBroker
    @Inject
    constructor(
        private val tokenExchange: TokenExchangeClient,
        private val secretStore: SecretStore,
    ) : BearerTokenSource {
        private val mutex = Mutex()
        private var cachedToken: String? = null

        override suspend fun bearerToken(): String? = cachedToken ?: refresh()

        override suspend fun refresh(): String? =
            mutex.withLock {
                val apiKey = secretStore.readSecret(SecretStore.KEY_API_KEY) ?: return@withLock null
                when (val result = tokenExchange.exchange(apiKey)) {
                    is ApiResult.Success -> {
                        cachedToken = result.value
                        result.value
                    }

                    else -> {
                        null
                    }
                }
            }

        suspend fun hasApiKey(): Boolean = secretStore.readSecret(SecretStore.KEY_API_KEY) != null

        suspend fun storeApiKey(
            apiKey: String,
            expiryEpochDay: Long?,
        ) {
            cachedToken = null
            secretStore.writeSecret(SecretStore.KEY_API_KEY, apiKey)
            if (expiryEpochDay != null) {
                secretStore.writeSecret(SecretStore.KEY_API_KEY_EXPIRY, expiryEpochDay.toString())
            } else {
                secretStore.clearSecret(SecretStore.KEY_API_KEY_EXPIRY)
            }
        }

        suspend fun keyExpiryEpochDay(): Long? = secretStore.readSecret(SecretStore.KEY_API_KEY_EXPIRY)?.toLongOrNull()

        suspend fun clearApiKey() {
            cachedToken = null
            secretStore.clearSecret(SecretStore.KEY_API_KEY)
            secretStore.clearSecret(SecretStore.KEY_API_KEY_EXPIRY)
        }
    }
