package app.margin.core.data.repo

import app.margin.core.data.api.BearerTokenBroker
import app.margin.core.domain.key.KeyExpiryState
import app.margin.core.domain.key.KeyExpiryUseCase
import app.margin.core.domain.model.LocalDate
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
internal class DefaultKeyRepository
    @Inject
    constructor(
        private val broker: BearerTokenBroker,
        private val keyExpiry: KeyExpiryUseCase,
    ) : KeyRepository {
        override suspend fun hasApiKey(): Boolean = broker.hasApiKey()

        override suspend fun storeApiKey(
            apiKey: String,
            expiryEpochDay: Long?,
        ): KeyExpiryState {
            broker.storeApiKey(apiKey, expiryEpochDay)
            return keyExpiry.state(expiryEpochDay?.let { LocalDate(it) })
        }

        override suspend fun keyExpiryState(): KeyExpiryState = keyExpiry.state(broker.keyExpiryEpochDay()?.let { LocalDate(it) })

        override suspend fun deleteApiKey() {
            broker.clearApiKey()
        }
    }
