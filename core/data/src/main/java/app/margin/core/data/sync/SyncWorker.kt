package app.margin.core.data.sync

import android.content.Context
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import app.margin.core.data.repo.ConnectionStateRepository
import app.margin.core.data.repo.ConnectionTestOutcome
import app.margin.core.data.repo.SyncMetadataRepository
import app.margin.core.data.repo.SyncReport
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import java.time.Clock
import java.time.LocalDate
import java.time.ZoneId

@HiltWorker
internal class SyncWorker
    @AssistedInject
    constructor(
        @Assisted appContext: Context,
        @Assisted params: WorkerParameters,
        private val router: SyncRunnerRouter,
        private val syncMetadata: SyncMetadataRepository,
        private val connectionState: ConnectionStateRepository,
        private val clock: Clock,
        private val postProcessors: Set<@JvmSuppressWildcards SyncPostProcessor>,
    ) : CoroutineWorker(appContext, params) {
        override suspend fun doWork(): Result {
            val isHistory = inputData.getBoolean(KEY_HISTORY_BACKFILL, false)
            val mode = if (isHistory) SyncMode.HISTORY else SyncMode.STANDARD
            val outcome =
                try {
                    router.runForMode(mode, LocalDate.now(clock), ZoneId.systemDefault())
                } catch (dbFailure: RuntimeException) {
                    persist(SYNC_RESULT_DB_UNREADABLE, SyncReport.EMPTY)
                    return Result.failure()
                }
            recordConnection(outcome)
            val result = record(outcome)
            if (outcome is SyncOutcome.Completed && !outcome.report.hasNoSuccessfulEndpoint()) {
                postProcessors.forEach { processor ->
                    runCatching { processor.onSyncCompleted(isHistoryBackfill = isHistory) }
                }
            }
            return result
        }

        private suspend fun recordConnection(outcome: SyncOutcome) {
            when (outcome) {
                is SyncOutcome.Completed -> {
                    if (!outcome.report.hasNoSuccessfulEndpoint()) {
                        connectionState.setConnectionOutcome(ConnectionTestOutcome.CONNECTED, clock.millis())
                    }
                }

                is SyncOutcome.KeyRejected -> {
                    connectionState.setConnectionOutcome(ConnectionTestOutcome.KEY_REJECTED, clock.millis())
                }

                is SyncOutcome.DatabaseUnreadable -> {}
            }
        }

        private suspend fun record(outcome: SyncOutcome): Result =
            when (outcome) {
                is SyncOutcome.Completed -> {
                    val recorded = if (outcome.partial) SYNC_RESULT_PARTIAL else SYNC_RESULT_SUCCESS
                    persist(recorded, outcome.report)
                    if (outcome.report.hasNoSuccessfulEndpoint()) Result.retry() else Result.success()
                }

                is SyncOutcome.KeyRejected -> {
                    persist(SYNC_RESULT_KEY_REJECTED, outcome.report)
                    Result.failure()
                }

                is SyncOutcome.DatabaseUnreadable -> {
                    persist(SYNC_RESULT_DB_UNREADABLE, outcome.report)
                    Result.failure()
                }
            }

        private suspend fun persist(
            recorded: String,
            report: SyncReport,
        ) {
            try {
                syncMetadata.setLastSyncResult(recorded)
                syncMetadata.setSyncReport(report)
            } catch (_: RuntimeException) {
            }
        }

        companion object {
            const val SYNC_RESULT_SUCCESS = "success"
            const val SYNC_RESULT_PARTIAL = "partial"
            const val SYNC_RESULT_KEY_REJECTED = "key_rejected"
            const val SYNC_RESULT_DB_UNREADABLE = "db_unreadable"
            const val KEY_HISTORY_BACKFILL = WorkSyncScheduler.KEY_HISTORY_BACKFILL
        }
    }
