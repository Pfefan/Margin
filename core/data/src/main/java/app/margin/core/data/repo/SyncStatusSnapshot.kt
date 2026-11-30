package app.margin.core.data.repo

data class SyncStatusSnapshot(
    val lastSyncMillis: Long?,
    val lastResult: String?,
    val daysStored: Int,
    val storedRange: StoredRange?,
    val report: SyncReport,
)
