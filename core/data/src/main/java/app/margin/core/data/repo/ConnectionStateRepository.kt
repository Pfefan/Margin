package app.margin.core.data.repo

import kotlinx.coroutines.flow.Flow

data class ConnectionStateSnapshot(
    val outcome: ConnectionTestOutcome?,
    val millis: Long?,
)

interface ConnectionStateRepository {
    fun observeConnectionState(): Flow<ConnectionStateSnapshot>

    suspend fun setConnectionOutcome(
        outcome: ConnectionTestOutcome?,
        millis: Long,
    )

    suspend fun clearConnectionOutcome()

    suspend fun connectionState(): ConnectionStateSnapshot
}
