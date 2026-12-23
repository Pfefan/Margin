package app.margin.app.today

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.margin.app.coach.InMemoryLocalAiModelStore
import app.margin.app.coach.LocalAiModelStore
import app.margin.app.di.IoDispatcher
import app.margin.app.notifications.NoOpNotificationControls
import app.margin.app.notifications.NotificationControls
import app.margin.core.data.repo.DayRepository
import app.margin.core.data.repo.KeyRepository
import app.margin.core.data.sync.SyncScheduler
import app.margin.core.data.sync.SyncState
import app.margin.core.domain.insights.BodyBatteryDrainSummary
import app.margin.core.domain.insights.GuidanceItem
import app.margin.core.domain.insights.NocturnalHrSummary
import app.margin.core.domain.insights.SleepGoalMode
import app.margin.core.domain.insights.SleepPlanSummary
import app.margin.core.domain.journal.JournalCorrelations
import app.margin.core.domain.model.CustomHabitDefinition
import app.margin.core.domain.model.DayMetrics
import app.margin.core.domain.model.JournalDay
import app.margin.core.domain.model.LocalDate
import app.margin.core.domain.summary.SummaryTexts
import app.margin.core.domain.summary.TrendAlert
import dagger.hilt.android.lifecycle.HiltViewModel
import java.time.Clock
import java.time.Instant
import javax.inject.Inject
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

enum class MissingInput {
    SLEEP,
    HRV,
    RESTING_HR,
}

enum class DriverInput {
    HRV,
    RESTING_HR,
    SLEEP_DURATION,
    SLEEP_COMPOSITION,
    SLEEP_RESPIRATION,
    BODY_BATTERY,
}

data class RecoveryDriver(
    val input: DriverInput,
    val score: Int,
    val weightPercent: Int = 0,
    val actualText: String? = null,
    val baselineText: String? = null,
)

data class WorkoutSummaryUi(
    val name: String?,
    val durationMinutes: Int,
    val trainingLoad: Int?,
    val aerobicTe: Double?,
    val anaerobicTe: Double? = null,
    val bodyBatteryDrain: Int? = null,
    val zoneSeconds: List<Int>,
    val hrSamples: List<app.margin.core.design.components.IntradayPoint> = emptyList(),
    val avgHrBpm: Int? = null,
    val maxHrBpm: Int? = null,
    val activityStrain21: Double? = null,
)

data class SleepStagesUi(
    val awakeMinutes: Int,
    val lightMinutes: Int,
    val remMinutes: Int,
    val deepMinutes: Int,
    val restorativePercent: Int?,
    val efficiencyPercent: Int?,
    val awakeCount: Int?,
    val averageRespiration: Double?,
    val overallSleepScore: Int? = null,
    val averageSleepStress: Double? = null,
)

data class KeyMetricsUi(
    val hrvMs: Int? = null,
    val hrvDeltaPercent: Int? = null,
    val rhrBpm: Int? = null,
    val rhrDeltaBpm: Int? = null,
    val bodyBatteryAtWake: Int? = null,
    val steps: Int? = null,
)

data class IntradayEnergyUi(
    val bodyBattery: List<app.margin.core.design.components.IntradayPoint> = emptyList(),
    val heartRate: List<app.margin.core.design.components.IntradayPoint> = emptyList(),
    val restingHrBpm: Int? = null,
    val bbPeak: Int? = null,
    val bbLow: Int? = null,
    val hrAvg: Int? = null,
    val hrMax: Int? = null,
) {
    val hasBodyBattery: Boolean get() = bodyBattery.size >= 2
    val hasHeartRate: Boolean get() = heartRate.size >= 2
    val hasAny: Boolean get() = hasBodyBattery || hasHeartRate
}

data class QuickJournalUi(
    val logged: Boolean = false,
    val loggedBuiltInHabits: List<app.margin.core.domain.model.JournalHabit> = emptyList(),
    val loggedCustomNames: List<String> = emptyList(),
    val morningRating: Int? = null,
    val hasNote: Boolean = false,
    val canAutoFillYesterday: Boolean = false,
)

data class TodayUiState(
    val recovery: Int? = null,
    val recoveryState: String = "no_data",
    val strain: Int? = null,
    val strain21: Double? = null,
    val optimalStrainLow: Double? = null,
    val optimalStrainHigh: Double? = null,
    val strainState: String = "no_data",
    val sleepHours: Double? = null,
    val sleepNeedHours: Double? = null,
    val sleepPerformancePercent: Int? = null,
    val sleepStages: SleepStagesUi? = null,
    val sleepPlan: SleepPlanSummary? = null,
    val guidance: List<GuidanceItem> = emptyList(),
    val keyMetrics: KeyMetricsUi = KeyMetricsUi(),
    val summaryLines: List<String> = emptyList(),
    val alerts: List<TrendAlert> = emptyList(),
    val calibrating: Boolean = false,
    val emptyDay: Boolean = true,
    val stateDateEpochDay: Long? = null,
    val fallback: Boolean = false,
    val nightsAvailable: Int = 0,
    val missing: List<MissingInput> = emptyList(),
    val drivers: List<RecoveryDriver> = emptyList(),
    val workouts: List<WorkoutSummaryUi> = emptyList(),
    val intradayEnergy: IntradayEnergyUi? = null,
    val quickJournal: QuickJournalUi? = null,
    val nocturnalHr: NocturnalHrSummary? = null,
    val bodyBatteryDrain: BodyBatteryDrainSummary? = null,
    val recentRecoveryPoints: List<Pair<Long, Int>> = emptyList(),
    val calendarRecoveryByDay: Map<Long, Int> = emptyMap(),
    val selectedEpochDay: Long = 0L,
    val todayEpochDay: Long = 0L,
    val canGoPrevious: Boolean = false,
    val canGoNext: Boolean = false,
    val isLoading: Boolean = true,
    val hasApiKey: Boolean = true,
    val isSyncing: Boolean = false,
    val localAiAvailable: Boolean = false,
)

internal data class TodayActions(
    val onOpenSettings: () -> Unit = {},
    val onOpenJournal: () -> Unit = {},
    val onAutoFillYesterdayJournal: () -> Unit = {},
    val onPreviousDay: () -> Unit = {},
    val onNextDay: () -> Unit = {},
    val onJumpToToday: () -> Unit = {},
    val onSelectDate: (Long) -> Unit = {},
    val onSyncNow: () -> Unit = {},
    val onSelectSleepGoal: (SleepGoalMode) -> Unit = {},
    val onAdjustWakeMinutes: (Int) -> Unit = {},
)

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class TodayViewModel
    @Inject
    constructor(
        private val dayRepository: DayRepository,
        private val keyRepository: KeyRepository,
        private val syncScheduler: SyncScheduler,
        private val clock: Clock,
        @param:IoDispatcher private val ioDispatcher: CoroutineDispatcher,
        private val sleepPlannerStore: SleepPlannerStore = InMemorySleepPlannerStore(),
        private val notificationControls: NotificationControls = NoOpNotificationControls,
        private val localAiModelStore: LocalAiModelStore = InMemoryLocalAiModelStore(),
    ) : ViewModel() {
        private val _state = MutableStateFlow(TodayUiState())
        val state: StateFlow<TodayUiState> = _state.asStateFlow()
        private val refreshTick = MutableStateFlow(0)

        // 0 is today, -1 is yesterday, and so on.
        private val selectedOffset = MutableStateFlow(0)
        private val sleepGoal = MutableStateFlow(sleepPlannerStore.loadGoal())
        private val targetWakeMinutes = MutableStateFlow(sleepPlannerStore.loadWakeMinutes())

        private data class HistorySnapshot(
            val today: LocalDate,
            val days: List<DayMetrics>,
            val journals: Map<Long, JournalDay>,
            val customHabits: List<CustomHabitDefinition>,
            val earliestSignalEpochDay: Long?,
            val hasApiKey: Boolean,
            val calendarScores: Map<Long, Int>,
            val correlations: List<app.margin.core.domain.journal.CorrelationResult>,
        )

        init {
            viewModelScope.launch(ioDispatcher) {
                val historyFlow =
                    refreshTick.flatMapLatest {
                        val today = currentDate()
                        val fromEpochDay = today.epochDay - TodayStateBuilder.HISTORY_DAYS
                        combine(
                            dayRepository.observeDay(today.epochDay),
                            dayRepository.observeJournalsBetween(fromEpochDay, today.epochDay),
                            dayRepository.observeCustomHabits(),
                        ) { _, journalList, customHabits ->
                            val summaryDays = dayRepository.daysSummaryBetween(fromEpochDay, today.epochDay)
                            val recentFull =
                                dayRepository
                                    .daysBetween(today.epochDay - RECENT_FULL_SERIES_DAYS, today.epochDay)
                                    .associateBy { it.calendarDate.epochDay }
                            val days = summaryDays.map { recentFull[it.calendarDate.epochDay] ?: it }
                            val journals = journalList.associateBy { it.calendarDate.epochDay }
                            val earliest = days.filter { it.hasAnySignal }.minOfOrNull { it.calendarDate.epochDay }
                            val hasKey = keyRepository.hasApiKey()
                            val calendar = TodayStateBuilder.calendarScores(days, journals)
                            val correlations =
                                JournalCorrelations
                                    .compute(days.map { it to journals[it.calendarDate.epochDay] }, customHabits)
                                    .correlations
                            HistorySnapshot(today, days, journals, customHabits, earliest, hasKey, calendar, correlations)
                        }
                    }

                val baseStateFlow =
                    combine(
                        historyFlow,
                        selectedOffset,
                        syncScheduler.manualSyncState(),
                        sleepGoal,
                        targetWakeMinutes,
                    ) { snapshot, offset, syncState, goal, wakeMins ->
                        buildState(snapshot, offset, syncState == SyncState.RUNNING, goal, wakeMins)
                    }

                combine(baseStateFlow, localAiModelStore.settings) { uiState, aiSettings ->
                    uiState.copy(localAiAvailable = aiSettings.isReadyForUse)
                }.collect { newState -> _state.value = newState }
            }
        }

        private fun currentDate(): LocalDate =
            LocalDate(
                java.time.LocalDate
                    .now(clock)
                    .toEpochDay(),
            )

        fun refresh() {
            selectedOffset.value = 0
            refreshTick.value += 1
        }

        fun refreshIfDateChanged() {
            val loadedToday = _state.value.todayEpochDay
            if (loadedToday <= 0L || loadedToday != currentDate().epochDay) {
                refresh()
            }
        }

        fun jumpToToday() {
            selectedOffset.value = 0
        }

        fun selectDate(epochDay: Long) {
            val today = _state.value.todayEpochDay
            if (today <= 0L) return
            val offset = (epochDay - today).toInt().coerceAtMost(0)
            selectedOffset.value = offset
        }

        fun syncNow() {
            if (_state.value.isSyncing) return
            syncScheduler.triggerManualSync()
        }

        fun showPreviousDay() {
            if (_state.value.canGoPrevious) selectedOffset.value -= 1
        }

        fun showNextDay() {
            if (selectedOffset.value < 0) selectedOffset.value += 1
        }

        fun selectSleepGoal(goal: SleepGoalMode) {
            sleepGoal.value = goal
            sleepPlannerStore.saveGoal(goal)
            viewModelScope.launch(ioDispatcher) {
                runCatching { notificationControls.refreshBedtimeSchedule() }
            }
        }

        fun adjustWakeMinutes(deltaMinutes: Int) {
            val updated = Math.floorMod(targetWakeMinutes.value + deltaMinutes, MINUTES_PER_DAY)
            targetWakeMinutes.value = updated
            sleepPlannerStore.saveWakeMinutes(updated)
            viewModelScope.launch(ioDispatcher) {
                runCatching { notificationControls.refreshBedtimeSchedule() }
            }
        }

        fun autoFillYesterdayJournal() {
            val targetEpochDay = _state.value.selectedEpochDay
            if (targetEpochDay <= 0L) return
            viewModelScope.launch(ioDispatcher) {
                val yesterday = dayRepository.journal(targetEpochDay - 1L) ?: return@launch
                val activeCustomIds = dayRepository.customHabits().map { it.id }.toSet()
                val existing = dayRepository.journal(targetEpochDay)
                dayRepository.upsertJournal(
                    JournalDay(
                        calendarDate = LocalDate(targetEpochDay),
                        entries = yesterday.entries,
                        morningRating = existing?.morningRating,
                        customEntries = yesterday.customEntries.filterKeys { it in activeCustomIds },
                        note = existing?.note,
                    ),
                )
            }
        }

        private suspend fun buildState(
            snapshot: HistorySnapshot,
            offset: Int,
            isSyncing: Boolean,
            goal: SleepGoalMode,
            wakeMinutes: Int,
        ): TodayUiState {
            val selected = snapshot.today + offset
            val days =
                if (offset < -RECENT_FULL_SERIES_DAYS) {
                    val windowFull =
                        dayRepository
                            .daysBetween(selected.epochDay - RECENT_FULL_SERIES_DAYS, selected.epochDay)
                            .associateBy { it.calendarDate.epochDay }
                    snapshot.days.map { windowFull[it.calendarDate.epochDay] ?: it }
                } else {
                    snapshot.days
                }
            val texts =
                SummaryTexts.forLanguage(
                    java.util.Locale
                        .getDefault()
                        .language,
                )
            val zoneOffsetSeconds =
                clock.zone.rules
                    .getOffset(Instant.now(clock))
                    .totalSeconds
            val options =
                TodayBuildOptions(
                    sleepGoal = goal,
                    targetWakeMinutes = wakeMinutes,
                    zoneOffsetSeconds = zoneOffsetSeconds,
                    correlations = snapshot.correlations,
                )
            val quickJournal =
                buildQuickJournalUi(
                    journal = snapshot.journals[selected.epochDay],
                    yesterdayJournal = snapshot.journals[selected.epochDay - 1L],
                    customHabits = snapshot.customHabits,
                )
            return TodayStateBuilder
                .build(snapshot.today, days, snapshot.journals, texts, selected, snapshot.calendarScores, options)
                .copy(
                    quickJournal = quickJournal,
                    selectedEpochDay = selected.epochDay,
                    todayEpochDay = snapshot.today.epochDay,
                    canGoPrevious = snapshot.earliestSignalEpochDay != null && selected.epochDay > snapshot.earliestSignalEpochDay,
                    canGoNext = offset < 0,
                    isLoading = false,
                    hasApiKey = snapshot.hasApiKey,
                    isSyncing = isSyncing,
                )
        }

        companion object {
            private const val RECENT_FULL_SERIES_DAYS = 7L
            private const val MINUTES_PER_DAY = 1440
        }
    }
