package app.margin.core.data.sync

import android.content.Context
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.Data
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkInfo
import androidx.work.WorkManager
import dagger.hilt.android.qualifiers.ApplicationContext
import java.time.Duration
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

@Singleton
internal class WorkSyncScheduler
    @Inject
    constructor(
        @param:ApplicationContext private val context: Context,
    ) : SyncScheduler {
        private val workManager: WorkManager get() = WorkManager.getInstance(context)

        override fun schedulePeriodicSync() {
            val request =
                PeriodicWorkRequestBuilder<SyncWorker>(PERIODIC_SYNC_INTERVAL)
                    .setConstraints(networkConstraint())
                    .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, BACKOFF_DELAY)
                    .build()
            workManager.enqueueUniquePeriodicWork(PERIODIC_SYNC_NAME, ExistingPeriodicWorkPolicy.KEEP, request)
        }

        override fun triggerManualSync() {
            val request =
                OneTimeWorkRequestBuilder<SyncWorker>()
                    .setConstraints(networkConstraint())
                    .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, BACKOFF_DELAY)
                    .build()
            workManager.enqueueUniqueWork(MANUAL_SYNC_NAME, ExistingWorkPolicy.REPLACE, request)
        }

        override fun triggerHistoryBackfill() {
            val request =
                OneTimeWorkRequestBuilder<SyncWorker>()
                    .setConstraints(networkConstraint())
                    .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, BACKOFF_DELAY)
                    .setInputData(Data.Builder().putBoolean(KEY_HISTORY_BACKFILL, true).build())
                    .build()
            workManager.enqueueUniqueWork(MANUAL_SYNC_NAME, ExistingWorkPolicy.REPLACE, request)
        }

        override fun manualSyncState(): Flow<SyncState> =
            workManager
                .getWorkInfosForUniqueWorkFlow(MANUAL_SYNC_NAME)
                .map { infos -> mapState(infos) }

        override fun periodicSyncEnabled(): Flow<Boolean> =
            workManager
                .getWorkInfosForUniqueWorkFlow(PERIODIC_SYNC_NAME)
                .map { infos -> infos.any { !it.state.isFinished } }

        private fun mapState(infos: List<WorkInfo>): SyncState =
            if (infos.any { it.state == WorkInfo.State.RUNNING || it.state == WorkInfo.State.ENQUEUED }) {
                SyncState.RUNNING
            } else {
                SyncState.IDLE
            }

        private fun networkConstraint() =
            Constraints
                .Builder()
                .setRequiredNetworkType(NetworkType.CONNECTED)
                .build()

        companion object {
            private val PERIODIC_SYNC_INTERVAL = Duration.ofHours(12)
            private val BACKOFF_DELAY = Duration.ofMinutes(1)
            private const val PERIODIC_SYNC_NAME = "margin_periodic_sync"
            private const val MANUAL_SYNC_NAME = "margin_manual_sync"
            const val KEY_HISTORY_BACKFILL = "history_backfill"
        }
    }
