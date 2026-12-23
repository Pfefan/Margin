package app.margin.core.data.sync

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.work.ListenableWorker
import androidx.work.WorkerFactory
import androidx.work.WorkerParameters
import androidx.work.testing.TestListenableWorkerBuilder
import app.margin.core.data.db.DayStatsDao
import app.margin.core.data.db.MarginDatabase
import app.margin.core.data.db.MetaKeys
import app.margin.core.data.repo.ConnectionStateRepository
import app.margin.core.data.repo.ConnectionStateSnapshot
import app.margin.core.data.repo.ConnectionTestOutcome
import app.margin.core.data.repo.DefaultSyncMetadataRepository
import app.margin.core.data.repo.SyncMetadataRepository
import app.margin.core.data.repo.SyncReport
import app.margin.core.data.repo.SyncReportEntry
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
internal class SyncWorkerTest {
    private lateinit var db: MarginDatabase
    private lateinit var syncMetadata: SyncMetadataRepository
    private val clock = Clock.fixed(Instant.parse("2026-11-21T08:00:00Z"), ZoneId.of("UTC"))

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        db =
            Room
                .inMemoryDatabaseBuilder(context, MarginDatabase::class.java)
                .allowMainThreadQueries()
                .build()
        syncMetadata = DefaultSyncMetadataRepository(db.metaDao(), db.dayStatsDao())
    }

    @After
    fun tearDown() {
        db.close()
    }

    private fun worker(runner: SyncRunner): SyncWorker = worker(stubRouter(runner), FakeConnectionState())

    private fun stubRouter(runner: SyncRunner): SyncRunnerRouter =
        SyncRunnerRouter(
            standard = runner,
            history = runner,
            dayStatsDao = StubDayStatsDao(0),
        )

    private fun worker(
        router: SyncRunnerRouter,
        connection: ConnectionStateRepository,
    ): SyncWorker {
        val context = ApplicationProvider.getApplicationContext<Context>()
        return TestListenableWorkerBuilder<SyncWorker>(context)
            .setWorkerFactory(
                object : WorkerFactory() {
                    override fun createWorker(
                        appContext: Context,
                        workerClassName: String,
                        workerParameters: WorkerParameters,
                    ): ListenableWorker =
                        SyncWorker(
                            appContext,
                            workerParameters,
                            router,
                            syncMetadata,
                            connection,
                            clock,
                            emptySet(),
                        )
                },
            ).build() as SyncWorker
    }

    @Test
    fun successfulSyncReturnsSuccessAndRecordsResult() =
        runTest {
            val result = worker(completedRunner(partial = false)).doWork()
            assertEquals(ListenableWorker.Result.success(), result)
            assertEquals(SyncWorker.SYNC_RESULT_SUCCESS, syncMetadata.lastSyncResult())
        }

    @Test
    fun partialSyncReturnsSuccessAndRecordsPartial() =
        runTest {
            val report =
                SyncReport(
                    listOf(
                        SyncReportEntry(SyncCoordinator.ENDPOINT_SLEEP, SyncReportEntry.OUTCOME_SUCCESS),
                        SyncReportEntry(SyncCoordinator.ENDPOINT_STRESS, "http_500"),
                    ),
                )
            val result = worker(StubRunner(SyncOutcome.Completed(partial = true, report = report))).doWork()
            assertEquals(ListenableWorker.Result.success(), result)
            assertEquals(SyncWorker.SYNC_RESULT_PARTIAL, syncMetadata.lastSyncResult())
            val stored = syncMetadata.syncReport()
            assertEquals("http_500", stored.outcomeFor(SyncCoordinator.ENDPOINT_STRESS))
        }

    @Test
    fun runWhereEveryEndpointFailedRetriesAndIsNotConnected() =
        runTest {
            val report =
                SyncReport(
                    listOf(
                        SyncReportEntry(SyncCoordinator.ENDPOINT_SLEEP, SyncReportEntry.OUTCOME_NETWORK),
                        SyncReportEntry(SyncCoordinator.ENDPOINT_STRESS, SyncReportEntry.OUTCOME_NETWORK),
                    ),
                )
            val result = worker(StubRunner(SyncOutcome.Completed(partial = true, report = report))).doWork()
            assertEquals(ListenableWorker.Result.retry(), result)
            assertEquals(SyncWorker.SYNC_RESULT_PARTIAL, syncMetadata.lastSyncResult())
        }

    @Test
    fun keyRejectedReturnsFailureAndRecordsReason() =
        runTest {
            val report = SyncReport(listOf(SyncReportEntry(SyncCoordinator.ENDPOINT_HEART_RATE, SyncReportEntry.OUTCOME_KEY_REJECTED)))
            val result = worker(StubRunner(SyncOutcome.KeyRejected(report))).doWork()
            assertEquals(ListenableWorker.Result.failure(), result)
            assertEquals(SyncWorker.SYNC_RESULT_KEY_REJECTED, syncMetadata.lastSyncResult())
        }

    @Test
    fun databaseFailureReturnsFailureAndRecordsUnreadable() =
        runTest {
            val result = worker(ThrowingRunner(RuntimeException("sqlcipher hmac check failed"))).doWork()
            assertEquals(ListenableWorker.Result.failure(), result)
            assertEquals(SyncWorker.SYNC_RESULT_DB_UNREADABLE, syncMetadata.lastSyncResult())
        }

    @Test
    fun successfulRunPersistsReport() =
        runTest {
            val report =
                SyncReport(
                    listOf(
                        SyncReportEntry(SyncCoordinator.ENDPOINT_SLEEP, SyncReportEntry.OUTCOME_SUCCESS),
                        SyncReportEntry(SyncCoordinator.ENDPOINT_STRESS, SyncReportEntry.OUTCOME_PARSE),
                    ),
                )
            worker(StubRunner(SyncOutcome.Completed(partial = true, report = report))).doWork()
            val stored = syncMetadata.syncReport()
            assertEquals(2, stored.entries.size)
            assertTrue(stored.failedEndpoints().contains(SyncCoordinator.ENDPOINT_STRESS))
        }

    private fun completedRunner(partial: Boolean): SyncRunner {
        val report = SyncReport(listOf(SyncReportEntry("sleep", SyncReportEntry.OUTCOME_SUCCESS)))
        return StubRunner(SyncOutcome.Completed(partial = partial, report = report))
    }

    private class StubRunner(
        private val outcome: SyncOutcome,
    ) : SyncRunner {
        override suspend fun run(
            today: LocalDate,
            zone: ZoneId,
        ): SyncOutcome = outcome
    }

    private class StubDayStatsDao(
        private val count: Int,
    ) : DayStatsDao {
        override suspend fun dayCount(): Int = count

        override suspend fun earliestDay(): Long? = null

        override suspend fun latestDay(): Long? = null

        override fun dayCountFlow(): Flow<Int> = throw UnsupportedOperationException()

        override fun earliestDayFlow(): Flow<Long?> = throw UnsupportedOperationException()

        override fun latestDayFlow(): Flow<Long?> = throw UnsupportedOperationException()
    }

    private class ThrowingRunner(
        private val failure: RuntimeException,
    ) : SyncRunner {
        override suspend fun run(
            today: LocalDate,
            zone: ZoneId,
        ): SyncOutcome = throw failure
    }

    private class FakeConnectionState : ConnectionStateRepository {
        val outcomes = MutableStateFlow(ConnectionStateSnapshot(null, null))

        override fun observeConnectionState(): Flow<ConnectionStateSnapshot> = outcomes

        override suspend fun setConnectionOutcome(
            outcome: ConnectionTestOutcome?,
            millis: Long,
        ) {
            outcomes.value = ConnectionStateSnapshot(outcome, millis)
        }

        override suspend fun clearConnectionOutcome() {
            outcomes.value = ConnectionStateSnapshot(null, null)
        }

        override suspend fun connectionState(): ConnectionStateSnapshot = outcomes.value
    }

    @Test
    fun completedSyncPersistsConnectedOutcomeWithTime() =
        runTest {
            val connection = FakeConnectionState()
            worker(stubRouter(completedRunner(partial = false)), connection).doWork()
            assertEquals(ConnectionTestOutcome.CONNECTED, connection.connectionState().outcome)
            assertEquals(clock.millis(), connection.connectionState().millis)
        }

    @Test
    fun keyRejectedSyncPersistsKeyRejectedOutcomeWithTime() =
        runTest {
            val connection = FakeConnectionState()
            val report = SyncReport(listOf(SyncReportEntry(SyncCoordinator.ENDPOINT_HRV, SyncReportEntry.OUTCOME_KEY_REJECTED)))
            worker(stubRouter(StubRunner(SyncOutcome.KeyRejected(report))), connection).doWork()
            assertEquals(ConnectionTestOutcome.KEY_REJECTED, connection.connectionState().outcome)
            assertEquals(clock.millis(), connection.connectionState().millis)
        }

    @Test
    fun databaseFailureLeavesConnectionOutcomeUntouched() =
        runTest {
            val connection = FakeConnectionState()
            worker(stubRouter(ThrowingRunner(RuntimeException("hmac"))), connection).doWork()
            assertEquals(null, connection.connectionState().outcome)
        }
}
