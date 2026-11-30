package app.margin.core.data.sync

import kotlinx.coroutines.flow.Flow

enum class SyncState {
    IDLE,
    RUNNING,
}

interface SyncScheduler {
    fun schedulePeriodicSync()

    fun triggerManualSync()

    fun triggerHistoryBackfill()

    fun manualSyncState(): Flow<SyncState>

    fun periodicSyncEnabled(): Flow<Boolean>
}
