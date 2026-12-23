package app.margin.core.data.sync

/**
 * Optional hook run after a sync completes with at least one successful endpoint.
 * Implemented in :app for side effects such as refreshing home screen widgets or posting notifications.
 */
fun interface SyncPostProcessor {
    suspend fun onSyncCompleted(isHistoryBackfill: Boolean)
}
