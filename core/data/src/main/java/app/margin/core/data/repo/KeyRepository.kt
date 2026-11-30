package app.margin.core.data.repo

import app.margin.core.domain.key.KeyExpiryState

interface KeyRepository {
    suspend fun hasApiKey(): Boolean

    suspend fun storeApiKey(
        apiKey: String,
        expiryEpochDay: Long?,
    ): KeyExpiryState

    suspend fun deleteApiKey()

    suspend fun keyExpiryState(): KeyExpiryState
}
