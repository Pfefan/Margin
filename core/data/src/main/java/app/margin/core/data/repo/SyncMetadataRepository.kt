package app.margin.core.data.repo

import kotlinx.coroutines.flow.Flow

interface SyncMetadataRepository {
    suspend fun lastSyncMillis(): Long?

    suspend fun setLastSyncMillis(millis: Long)

    suspend fun lastSyncResult(): String?

    suspend fun setLastSyncResult(result: String)

    suspend fun daysStored(): Int

    suspend fun storedRange(): StoredRange?

    fun observeSyncStatus(): Flow<SyncStatusSnapshot>

    suspend fun setSyncReport(report: SyncReport)

    suspend fun syncReport(): SyncReport
}
