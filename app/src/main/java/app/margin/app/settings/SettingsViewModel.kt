package app.margin.app.settings

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.margin.app.coach.InMemoryLocalAiModelStore
import app.margin.app.coach.LocalAiEngine
import app.margin.app.coach.LocalAiModelStore
import app.margin.app.coach.NoOpLocalAiEngine
import app.margin.app.di.IoDispatcher
import app.margin.app.notifications.NoOpNotificationControls
import app.margin.app.notifications.NotificationControls
import app.margin.core.data.repo.ConnectionStateRepository
import app.margin.core.data.repo.ConnectionTester
import app.margin.core.data.repo.DatabaseStateRepository
import app.margin.core.data.repo.KeyRepository
import app.margin.core.data.repo.SyncMetadataRepository
import app.margin.core.data.sync.SyncScheduler
import app.margin.core.data.sync.SyncState
import dagger.hilt.android.lifecycle.HiltViewModel
import java.time.Clock
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import javax.inject.Inject
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

@HiltViewModel
class SettingsViewModel
    @Inject
    constructor(
        private val keyRepository: KeyRepository,
        private val connectionTester: ConnectionTester,
        private val syncMetadata: SyncMetadataRepository,
        private val connectionState: ConnectionStateRepository,
        private val databaseStateRepository: DatabaseStateRepository,
        private val syncScheduler: SyncScheduler,
        private val clock: Clock,
        @param:IoDispatcher private val ioDispatcher: CoroutineDispatcher,
        private val notificationControls: NotificationControls = NoOpNotificationControls,
        private val localAiModelStore: LocalAiModelStore = InMemoryLocalAiModelStore(),
        private val localAiEngine: LocalAiEngine = NoOpLocalAiEngine,
    ) : ViewModel(),
        SettingsEvents {
        private val _state =
            MutableStateFlow(
                SettingsUiState(
                    morningRecoveryNotificationsEnabled = notificationControls.isMorningRecoveryEnabled(),
                    bedtimeReminderNotificationsEnabled = notificationControls.isBedtimeReminderEnabled(),
                ),
            )
        val state: StateFlow<SettingsUiState> = _state.asStateFlow()

        private val confirmHandler =
            ConfirmActionHandler(
                state = _state,
                keyRepository = keyRepository,
                connectionState = connectionState,
                databaseStateRepository = databaseStateRepository,
                ioDispatcher = ioDispatcher,
                onReplaceKey = { keySubmitter.submit() },
                scope = viewModelScope,
            )

        private val keySubmitter =
            KeySubmitter(
                state = _state,
                keyRepository = keyRepository,
                connectionTester = connectionTester,
                connectionState = connectionState,
                clock = clock,
                ioDispatcher = ioDispatcher,
                scope = viewModelScope,
            )

        init {
            loadKeyState()
            observeSyncStatus()
            observeSyncSignals()
            observeConnectionOutcome()
            viewModelScope.launch {
                localAiModelStore.settings.collect { ai ->
                    _state.update {
                        it.copy(
                            localAiEnabled = ai.enabled,
                            localAiModelName = ai.modelName,
                            localAiModelSizeBytes = ai.modelSizeBytes,
                        )
                    }
                }
            }
        }

        private fun loadKeyState() {
            viewModelScope.launch(ioDispatcher) {
                val hasKey = keyRepository.hasApiKey()
                val expiry = keyRepository.keyExpiryState()
                _state.update {
                    it.copy(
                        keyDisplayState = if (hasKey) KeyDisplayState.STORED else KeyDisplayState.NOT_SET,
                        expiryDate = expiry.expiryDate?.let { date -> LocalDate.ofEpochDay(date.epochDay) },
                        expiryDaysRemaining = expiry.daysRemaining,
                        expiryBanner = SettingsExpiryCalculator.bannerFromState(expiry),
                        databaseState = databaseStateRepository.state(),
                    )
                }
            }
        }

        private fun observeSyncStatus() {
            viewModelScope.launch(ioDispatcher) {
                syncMetadata.observeSyncStatus().collect { snapshot ->
                    _state.update {
                        it.copy(
                            lastSyncMillis = snapshot.lastSyncMillis,
                            lastSyncResult = snapshot.lastResult,
                            daysStored = snapshot.daysStored,
                            storedRangeFirst = snapshot.storedRange?.firstEpochDay?.let(LocalDate::ofEpochDay),
                            storedRangeLast = snapshot.storedRange?.lastEpochDay?.let(LocalDate::ofEpochDay),
                            syncReport = snapshot.report,
                        )
                    }
                }
            }
        }

        private fun observeSyncSignals() {
            viewModelScope.launch {
                syncScheduler.manualSyncState().collect { sync ->
                    _state.update { it.copy(syncNowRunning = sync == SyncState.RUNNING) }
                }
            }
            viewModelScope.launch {
                syncScheduler.periodicSyncEnabled().collect { enabled ->
                    _state.update {
                        it.copy(periodicSync = if (enabled) PeriodicSyncState.ON else PeriodicSyncState.OFF)
                    }
                }
            }
        }

        private fun observeConnectionOutcome() {
            viewModelScope.launch(ioDispatcher) {
                connectionState.observeConnectionState().collect { snapshot ->
                    _state.update {
                        it.copy(
                            connectionOutcome = snapshot.outcome,
                            connectionMillis = snapshot.millis,
                        )
                    }
                }
            }
        }

        override fun onKeyInputChanged(value: String) {
            _state.update { it.copy(keyInput = value, keyError = null) }
        }

        override fun onKeyFieldVisibility(visible: Boolean) {
            _state.update {
                if (visible) {
                    it.copy(keyFieldVisible = true)
                } else {
                    it.copy(keyFieldVisible = false, keyInput = "", keyError = null)
                }
            }
        }

        override fun onSaveKey() {
            keySubmitter.submit()
        }

        override fun onRequestConfirmAction(action: ConfirmAction) {
            confirmHandler.request(action)
        }

        override fun onConfirmAction() {
            confirmHandler.confirm()
        }

        override fun onCancelConfirm() {
            confirmHandler.cancel()
        }

        override fun onExpiryPicked(date: LocalDate) {
            _state.update {
                it.copy(
                    expiryDate = date,
                    expiryDaysRemaining = SettingsExpiryCalculator.daysFromNow(date, clock),
                    expiryBanner = SettingsExpiryCalculator.bannerFromDate(date, clock),
                )
            }
        }

        override fun onSyncNow() {
            if (_state.value.syncNowRunning) return
            syncScheduler.triggerManualSync()
        }

        override fun onLoadHistory() {
            if (_state.value.syncNowRunning) return
            syncScheduler.triggerHistoryBackfill()
        }

        override fun onSchedulePeriodicSync() {
            syncScheduler.schedulePeriodicSync()
            _state.update { it.copy(periodicSync = PeriodicSyncState.ON) }
        }

        override fun onToggleMorningRecoveryNotifications(enabled: Boolean) {
            _state.update { it.copy(morningRecoveryNotificationsEnabled = enabled) }
            viewModelScope.launch(ioDispatcher) {
                notificationControls.setMorningRecoveryEnabled(enabled)
            }
        }

        override fun onToggleBedtimeReminderNotifications(enabled: Boolean) {
            _state.update { it.copy(bedtimeReminderNotificationsEnabled = enabled) }
            viewModelScope.launch(ioDispatcher) {
                notificationControls.setBedtimeReminderEnabled(enabled)
            }
        }

        override fun onToggleLocalAi(enabled: Boolean) {
            localAiModelStore.setEnabled(enabled)
            if (!enabled) {
                viewModelScope.launch(ioDispatcher) {
                    runCatching { localAiEngine.unload() }
                }
            }
        }

        override fun onImportLocalAiModel(uri: Uri) {
            if (_state.value.localAiImporting) return
            _state.update { it.copy(localAiImporting = true, localAiError = null) }
            viewModelScope.launch(ioDispatcher) {
                val result = localAiModelStore.importModel(uri)
                _state.update {
                    it.copy(
                        localAiImporting = false,
                        localAiError = result.exceptionOrNull()?.message,
                    )
                }
            }
        }

        override fun onDeleteLocalAiModel() {
            viewModelScope.launch(ioDispatcher) {
                localAiModelStore.deleteModel()
                _state.update { it.copy(localAiError = null) }
            }
        }

        companion object {
            const val ERROR_EMPTY = "empty"

            fun syncTimeFormatter(): DateTimeFormatter =
                DateTimeFormatter
                    .ofLocalizedDateTime(FormatStyle.MEDIUM)
                    .withZone(ZoneId.systemDefault())

            fun syncDateFormatter(): DateTimeFormatter = DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM)
        }
    }
