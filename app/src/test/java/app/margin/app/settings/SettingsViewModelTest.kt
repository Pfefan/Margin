package app.margin.app.settings

import app.cash.turbine.test
import app.margin.core.data.db.DatabaseState
import app.margin.core.data.repo.ConnectionStateRepository
import app.margin.core.data.repo.ConnectionStateSnapshot
import app.margin.core.data.repo.ConnectionTestOutcome
import app.margin.core.data.repo.ConnectionTestResult
import app.margin.core.data.repo.ConnectionTester
import app.margin.core.data.repo.DatabaseStateRepository
import app.margin.core.data.repo.KeyRepository
import app.margin.core.data.repo.StoredRange
import app.margin.core.data.repo.SyncMetadataRepository
import app.margin.core.data.repo.SyncReport
import app.margin.core.data.repo.SyncReportEntry
import app.margin.core.data.repo.SyncStatusSnapshot
import app.margin.core.data.sync.SyncScheduler
import app.margin.core.data.sync.SyncState
import app.margin.core.domain.key.KeyExpiryState
import app.margin.core.domain.model.LocalDate
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

@OptIn(ExperimentalCoroutinesApi::class)
internal class SettingsViewModelTest {
    private val testDispatcher = UnconfinedTestDispatcher()

    @org.junit.jupiter.api.BeforeEach
    fun setMainDispatcher() {
        Dispatchers.setMain(testDispatcher)
    }

    @org.junit.jupiter.api.AfterEach
    fun resetMainDispatcher() {
        Dispatchers.resetMain()
    }

    @Test
    fun `loads stored key state and sync metadata on init`() =
        runTest {
            val keyRepo = FakeKeyRepository(hasKey = true, expiry = KeyExpiryState(LocalDate(0L), 30L, false))
            val syncMeta = FakeSyncMetadataRepository(lastSync = 1234L, lastResult = "success", days = 5, range = StoredRange(0L, 4L))
            val vm = newViewModel(keyRepo = keyRepo, syncMeta = syncMeta)
            vm.state.test {
                awaitItem().also { state ->
                    assertEquals(KeyDisplayState.STORED, state.keyDisplayState)
                    assertEquals(30L, state.expiryDaysRemaining)
                    assertEquals(ExpiryBanner.WARN, state.expiryBanner)
                    assertEquals(1234L, state.lastSyncMillis)
                    assertEquals(5, state.daysStored)
                }
                cancelAndIgnoreRemainingEvents()
            }
        }

    @Test
    fun `save key with connected outcome stores key and clears input`() =
        runTest {
            val keyRepo = FakeKeyRepository()
            val tester = FakeConnectionTester(ConnectionTestResult(ConnectionTestOutcome.CONNECTED, null))
            val vm = newViewModel(keyRepo = keyRepo, tester = tester)
            vm.onKeyFieldVisibility(true)
            vm.onKeyInputChanged("KEY123")
            vm.onSaveKey()
            vm.state.test {
                val state = awaitItem()
                assertEquals(KeyDisplayState.STORED, state.keyDisplayState)
                assertEquals("", state.keyInput)
                assertEquals(ConnectionTestOutcome.CONNECTED, state.connectionOutcome)
                assertEquals(ExpiryBanner.NONE, state.expiryBanner)
                assertTrue(keyRepo.storedKey == "KEY123")
            }
        }

    @Test
    fun `save key with key rejected clears input and sets outcome`() =
        runTest {
            val tester = FakeConnectionTester(ConnectionTestResult(ConnectionTestOutcome.KEY_REJECTED, "HTTP 401"))
            val vm = newViewModel(tester = tester)
            vm.onKeyFieldVisibility(true)
            vm.onKeyInputChanged("BADKEY")
            vm.onSaveKey()
            vm.state.test {
                val state = awaitItem()
                assertEquals(ConnectionTestOutcome.KEY_REJECTED, state.connectionOutcome)
                assertEquals("", state.keyInput)
                assertNull(state.expiryDate)
            }
        }

    @Test
    fun `save key with no connection clears input and sets outcome`() =
        runTest {
            val tester = FakeConnectionTester(ConnectionTestResult(ConnectionTestOutcome.NO_CONNECTION, "io"))
            val vm = newViewModel(tester = tester)
            vm.onKeyFieldVisibility(true)
            vm.onKeyInputChanged("KEY")
            vm.onSaveKey()
            vm.state.test {
                val state = awaitItem()
                assertEquals(ConnectionTestOutcome.NO_CONNECTION, state.connectionOutcome)
            }
        }

    @Test
    fun `empty key input shows error and does not submit`() =
        runTest {
            val tester = FakeConnectionTester(ConnectionTestResult(ConnectionTestOutcome.CONNECTED, null))
            val vm = newViewModel(tester = tester)
            vm.onKeyFieldVisibility(true)
            vm.onSaveKey()
            vm.state.test {
                val state = awaitItem()
                assertEquals(SettingsViewModel.ERROR_EMPTY, state.keyError)
                assertFalse(tester.invoked)
            }
        }

    @Test
    fun `expiry banner shows soon when days remaining at threshold`() =
        runTest {
            val keyRepo = FakeKeyRepository(hasKey = true, expiry = KeyExpiryState(LocalDate(7L), 7L, false))
            val vm = newViewModel(keyRepo = keyRepo)
            vm.state.test {
                assertEquals(ExpiryBanner.SOON, awaitItem().expiryBanner)
            }
        }

    @Test
    fun `expiry banner shows warn between soon and warn thresholds`() =
        runTest {
            val keyRepo = FakeKeyRepository(hasKey = true, expiry = KeyExpiryState(LocalDate(20L), 20L, false))
            val vm = newViewModel(keyRepo = keyRepo)
            vm.state.test {
                assertEquals(ExpiryBanner.WARN, awaitItem().expiryBanner)
            }
        }

    @Test
    fun `expiry banner shows expired when expired`() =
        runTest {
            val keyRepo = FakeKeyRepository(hasKey = true, expiry = KeyExpiryState(LocalDate(0L), -1L, true))
            val vm = newViewModel(keyRepo = keyRepo)
            vm.state.test {
                assertEquals(ExpiryBanner.EXPIRED, awaitItem().expiryBanner)
            }
        }

    @Test
    fun `expiry banner shows none above warn threshold`() =
        runTest {
            val keyRepo = FakeKeyRepository(hasKey = true, expiry = KeyExpiryState(LocalDate(100L), 100L, false))
            val vm = newViewModel(keyRepo = keyRepo)
            vm.state.test {
                assertEquals(ExpiryBanner.NONE, awaitItem().expiryBanner)
            }
        }

    @Test
    fun `delete key clears stored state`() =
        runTest {
            val keyRepo = FakeKeyRepository(hasKey = true, expiry = KeyExpiryState(LocalDate(50L), 50L, false))
            val vm = newViewModel(keyRepo = keyRepo)
            vm.onRequestConfirmAction(ConfirmAction.DELETE_KEY)
            vm.onConfirmAction()
            vm.state.test {
                val state = awaitItem()
                assertEquals(KeyDisplayState.NOT_SET, state.keyDisplayState)
                assertEquals(ExpiryBanner.NONE, state.expiryBanner)
                assertNull(state.connectionOutcome)
                assertTrue(keyRepo.deleted)
            }
        }

    @Test
    fun `sync now triggers manual sync`() =
        runTest {
            val scheduler = FakeSyncScheduler()
            val vm = newViewModel(scheduler = scheduler)
            vm.onSyncNow()
            assertTrue(scheduler.manualTriggered)
        }

    @Test
    fun `load history triggers the backfill while no sync runs`() =
        runTest {
            val scheduler = FakeSyncScheduler()
            val vm = newViewModel(scheduler = scheduler)
            vm.onLoadHistory()
            assertTrue(scheduler.historyTriggered)
        }

    @Test
    fun `load history is ignored while a sync runs`() =
        runTest {
            val scheduler = FakeSyncScheduler(running = true)
            val vm = newViewModel(scheduler = scheduler)
            vm.onLoadHistory()
            assertFalse(scheduler.historyTriggered)
        }

    @Test
    fun `sync running state flows through Turbine and re-enables buttons`() =
        runTest {
            val scheduler = FakeSyncScheduler()
            val vm = newViewModel(scheduler = scheduler)
            vm.state.test {
                assertFalse(awaitItem().syncNowRunning)
                scheduler.setRunning(true)
                assertTrue(awaitItem().syncNowRunning)
                scheduler.setRunning(false)
                assertFalse(awaitItem().syncNowRunning)
                cancelAndIgnoreRemainingEvents()
            }
        }

    @Test
    fun `sync now disabled while running`() =
        runTest {
            val scheduler = FakeSyncScheduler(running = true)
            val vm = newViewModel(scheduler = scheduler)
            vm.onSyncNow()
            assertFalse(scheduler.manualTriggered)
        }

    @Test
    fun `sync status snapshot populates days range and last sync`() =
        runTest {
            val report = SyncReport(listOf(SyncReportEntry("sleep", SyncReportEntry.OUTCOME_SUCCESS)))
            val syncMeta =
                FakeSyncMetadataRepository(
                    lastSync = 1234L,
                    lastResult = "success",
                    days = 4,
                    range = StoredRange(0L, 3L),
                    report = report,
                )
            val vm = newViewModel(syncMeta = syncMeta)
            vm.state.test {
                val state = awaitItem()
                assertEquals(1234L, state.lastSyncMillis)
                assertEquals("success", state.lastSyncResult)
                assertEquals(4, state.daysStored)
                assertEquals(0L, state.storedRangeFirst?.toEpochDay())
                assertEquals(3L, state.storedRangeLast?.toEpochDay())
                assertEquals(report, state.syncReport)
                cancelAndIgnoreRemainingEvents()
            }
        }

    @Test
    fun `partial sync report lists failed endpoints`() =
        runTest {
            val report =
                SyncReport(
                    listOf(
                        SyncReportEntry("sleep", SyncReportEntry.OUTCOME_SUCCESS),
                        SyncReportEntry("stress", "http_500"),
                        SyncReportEntry("steps", SyncReportEntry.OUTCOME_PARSE),
                    ),
                )
            val syncMeta =
                FakeSyncMetadataRepository(lastSync = 1L, lastResult = "partial", days = 2, range = null, report = report)
            val vm = newViewModel(syncMeta = syncMeta)
            vm.state.test {
                val state = awaitItem()
                assertEquals(2, state.syncReport.failedEndpoints().size)
                assertTrue(state.syncReport.failedEndpoints().contains("stress"))
                assertTrue(state.syncReport.failedEndpoints().contains("steps"))
                cancelAndIgnoreRemainingEvents()
            }
        }

    @Test
    fun `connection outcome persists across restart`() =
        runTest {
            val syncMeta = FakeSyncMetadataRepository(connectionOutcome = ConnectionTestOutcome.CONNECTED)
            val vm = newViewModel(syncMeta = syncMeta)
            vm.state.test {
                assertEquals(ConnectionTestOutcome.CONNECTED, awaitItem().connectionOutcome)
                cancelAndIgnoreRemainingEvents()
            }
        }

    @Test
    fun `saving a key records the connection check time`() =
        runTest {
            val tester = FakeConnectionTester(ConnectionTestResult(ConnectionTestOutcome.CONNECTED, null))
            val vm = newViewModel(tester = tester)
            vm.onKeyFieldVisibility(true)
            vm.onKeyInputChanged("KEY123")
            vm.onSaveKey()
            vm.state.test {
                assertEquals(0L, awaitItem().connectionMillis)
                cancelAndIgnoreRemainingEvents()
            }
        }

    @Test
    fun `connection transitions not tested connected rejected connected flow through Turbine`() =
        runTest {
            val syncMeta = FakeSyncMetadataRepository()
            val vm =
                newViewModel(
                    syncMeta = syncMeta,
                    tester = FakeConnectionTester(ConnectionTestResult(ConnectionTestOutcome.CONNECTED, null)),
                )
            vm.state.test {
                assertNull(awaitItem().connectionOutcome)
                vm.onKeyFieldVisibility(true)
                vm.onKeyInputChanged("KEY1")
                awaitItem()
                awaitItem()
                vm.onSaveKey()
                awaitItem().also {
                    assertEquals(ConnectionTestOutcome.CONNECTED, it.connectionOutcome)
                    assertFalse(it.connectionTesting)
                }
                cancelAndIgnoreRemainingEvents()
            }
            vm.state.test {
                assertEquals(ConnectionTestOutcome.CONNECTED, awaitItem().connectionOutcome)
                syncMeta.setConnectionOutcome(ConnectionTestOutcome.KEY_REJECTED, 1L)
                assertEquals(ConnectionTestOutcome.KEY_REJECTED, awaitItem().connectionOutcome)
                syncMeta.setConnectionOutcome(ConnectionTestOutcome.CONNECTED, 2L)
                assertEquals(ConnectionTestOutcome.CONNECTED, awaitItem().connectionOutcome)
                cancelAndIgnoreRemainingEvents()
            }
        }

    @Test
    fun `unreadable database surfaces in state and reset clears it`() =
        runTest {
            val dbState = FakeDatabaseStateRepository(state = DatabaseState.UNREADABLE)
            val vm = newViewModel(dbState = dbState)
            vm.state.test {
                val before = awaitItem()
                assertEquals(DatabaseState.UNREADABLE, before.databaseState)
                cancelAndIgnoreRemainingEvents()
            }
            vm.onRequestConfirmAction(ConfirmAction.RESET_DATA)
            vm.onConfirmAction()
            vm.state.test {
                val after = awaitItem()
                assertEquals(DatabaseState.READY, after.databaseState)
                assertEquals(0, after.daysStored)
                assertNull(after.lastSyncMillis)
                assertNull(after.lastSyncResult)
                assertTrue(dbState.resetInvoked)
            }
        }

    private fun newViewModel(
        keyRepo: KeyRepository = FakeKeyRepository(),
        tester: ConnectionTester = FakeConnectionTester(),
        syncMeta: FakeSyncMetadataRepository = FakeSyncMetadataRepository(),
        dbState: DatabaseStateRepository = FakeDatabaseStateRepository(),
        scheduler: SyncScheduler = FakeSyncScheduler(),
        clock: Clock = Clock.fixed(Instant.EPOCH, ZoneOffset.UTC),
    ): SettingsViewModel =
        SettingsViewModel(
            keyRepository = keyRepo,
            connectionTester = tester,
            syncMetadata = syncMeta,
            connectionState = syncMeta,
            databaseStateRepository = dbState,
            syncScheduler = scheduler,
            clock = clock,
            ioDispatcher = testDispatcher,
        )
}

private class FakeKeyRepository(
    var hasKey: Boolean = false,
    var expiry: KeyExpiryState = KeyExpiryState(null, null, false),
) : KeyRepository {
    var storedKey: String? = null
    var deleted: Boolean = false

    override suspend fun hasApiKey(): Boolean = hasKey

    override suspend fun storeApiKey(
        apiKey: String,
        expiryEpochDay: Long?,
    ): KeyExpiryState {
        storedKey = apiKey
        hasKey = true
        return expiry
    }

    override suspend fun deleteApiKey() {
        deleted = true
        hasKey = false
        expiry = KeyExpiryState(null, null, false)
    }

    override suspend fun keyExpiryState(): KeyExpiryState = expiry
}

private class FakeConnectionTester(
    var result: ConnectionTestResult = ConnectionTestResult(ConnectionTestOutcome.CONNECTED, null),
) : ConnectionTester {
    var invoked: Boolean = false

    override suspend fun test(apiKey: String): ConnectionTestResult {
        invoked = true
        return result
    }
}

private class FakeSyncMetadataRepository(
    var lastSync: Long? = null,
    var lastResult: String? = null,
    var days: Int = 0,
    var range: StoredRange? = null,
    var report: SyncReport = SyncReport.EMPTY,
    connectionOutcome: ConnectionTestOutcome? = null,
) : SyncMetadataRepository,
    ConnectionStateRepository {
    private val connectionStateFlow = MutableStateFlow(ConnectionStateSnapshot(connectionOutcome, null))

    var connectionOutcome: ConnectionTestOutcome?
        get() = connectionStateFlow.value.outcome
        set(value) {
            connectionStateFlow.value = ConnectionStateSnapshot(value, connectionStateFlow.value.millis)
        }

    override suspend fun lastSyncMillis(): Long? = lastSync

    override suspend fun setLastSyncMillis(millis: Long) {
        lastSync = millis
    }

    override suspend fun lastSyncResult(): String? = lastResult

    override suspend fun setLastSyncResult(result: String) {
        lastResult = result
    }

    override suspend fun daysStored(): Int = days

    override suspend fun storedRange(): StoredRange? = range

    override fun observeSyncStatus(): Flow<SyncStatusSnapshot> =
        kotlinx.coroutines.flow.flowOf(
            SyncStatusSnapshot(lastSync, lastResult, days, range, report),
        )

    override suspend fun setSyncReport(report: SyncReport) {
        this.report = report
    }

    override suspend fun syncReport(): SyncReport = report

    override fun observeConnectionState(): Flow<ConnectionStateSnapshot> = connectionStateFlow

    override suspend fun setConnectionOutcome(
        outcome: ConnectionTestOutcome?,
        millis: Long,
    ) {
        connectionStateFlow.value = ConnectionStateSnapshot(outcome, millis)
    }

    override suspend fun clearConnectionOutcome() {
        connectionStateFlow.value = ConnectionStateSnapshot(null, null)
    }

    override suspend fun connectionState(): ConnectionStateSnapshot = connectionStateFlow.value
}

private class FakeSyncScheduler(
    running: Boolean = false,
    periodicEnabled: Boolean = false,
) : SyncScheduler {
    var manualTriggered: Boolean = false
    var periodicScheduled: Boolean = false
    var historyTriggered: Boolean = false
    private val state = MutableStateFlow(if (running) SyncState.RUNNING else SyncState.IDLE)
    private val periodic = MutableStateFlow(periodicEnabled)

    override fun schedulePeriodicSync() {
        periodicScheduled = true
        periodic.value = true
    }

    override fun triggerManualSync() {
        manualTriggered = true
    }

    override fun triggerHistoryBackfill() {
        historyTriggered = true
    }

    override fun manualSyncState(): Flow<SyncState> = state

    override fun periodicSyncEnabled(): Flow<Boolean> = periodic

    fun setRunning(value: Boolean) {
        state.value = if (value) SyncState.RUNNING else SyncState.IDLE
    }
}

private class FakeDatabaseStateRepository(
    var state: DatabaseState = DatabaseState.READY,
) : DatabaseStateRepository {
    var resetInvoked: Boolean = false

    override fun state(): DatabaseState = state

    override suspend fun reset() {
        resetInvoked = true
        state = DatabaseState.READY
    }
}
