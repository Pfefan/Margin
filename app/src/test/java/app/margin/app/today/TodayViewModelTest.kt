package app.margin.app.today

import app.margin.core.data.repo.DayRepository
import app.margin.core.data.repo.KeyRepository
import app.margin.core.data.sync.SyncScheduler
import app.margin.core.data.sync.SyncState
import app.margin.core.domain.key.KeyExpiryState
import app.margin.core.domain.model.BodyBatteryDay
import app.margin.core.domain.model.DayMetrics
import app.margin.core.domain.model.HeartRateDay
import app.margin.core.domain.model.HrvNight
import app.margin.core.domain.model.JournalDay
import app.margin.core.domain.model.LocalDate
import app.margin.core.domain.model.SleepNight
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test

@OptIn(ExperimentalCoroutinesApi::class)
internal class TodayViewModelTest {
    private val testDispatcher = UnconfinedTestDispatcher()
    private val clock = Clock.fixed(Instant.parse("2026-11-23T12:00:00Z"), ZoneOffset.UTC)
    private val todayEpochDay =
        java.time.LocalDate
            .of(2026, 11, 23)
            .toEpochDay()

    @BeforeEach
    fun setMainDispatcher() {
        Dispatchers.setMain(testDispatcher)
    }

    @AfterEach
    fun resetMainDispatcher() {
        Dispatchers.resetMain()
    }

    @Test
    fun `usable row for today leaves the empty state without any explicit load`() {
        val viewModel = viewModel(listOf(batteryOnly(todayEpochDay)))
        assertFalse(viewModel.state.value.emptyDay)
    }

    @Test
    fun `steps only row is not usable data and keeps the empty state`() {
        val viewModel = viewModel(listOf(stepsOnly(todayEpochDay)))
        assertTrue(viewModel.state.value.emptyDay)
    }

    @Test
    fun `state updates when the row for today appears after the screen is open`() {
        val repository = FakeDayRepository(emptyList())
        val viewModel = TodayViewModel(repository, StubKeyRepository, StubSyncScheduler, clock, testDispatcher)
        assertTrue(viewModel.state.value.emptyDay)
        repository.rows.value = listOf(batteryOnly(todayEpochDay))
        assertFalse(viewModel.state.value.emptyDay)
    }

    @Test
    fun `scored night today is shown without fallback`() {
        val history = (1..HISTORY_NIGHTS).map { scoredNight(todayEpochDay - it) }
        val viewModel = viewModel(history + scoredNight(todayEpochDay))
        val state = viewModel.state.value
        assertFalse(state.fallback)
        assertNotNull(state.recovery)
        assertEquals(todayEpochDay, state.stateDateEpochDay)
    }

    @Test
    fun `unscored today falls back to the latest scored day and names what is missing`() {
        val history = (1..HISTORY_NIGHTS).map { scoredNight(todayEpochDay - it) }
        val viewModel = viewModel(history + batteryOnly(todayEpochDay))
        val state = viewModel.state.value
        assertTrue(state.fallback)
        assertNotNull(state.recovery)
        assertEquals(todayEpochDay - 1, state.stateDateEpochDay)
        assertEquals(listOf(MissingInput.SLEEP, MissingInput.HRV, MissingInput.RESTING_HR), state.missing)
    }

    @Test
    fun `previous day shows that day without fallback and next returns to today`() {
        val history = (1..HISTORY_NIGHTS).map { scoredNight(todayEpochDay - it) }
        val viewModel = viewModel(history + scoredNight(todayEpochDay))
        assertTrue(viewModel.state.value.canGoPrevious)
        assertFalse(viewModel.state.value.canGoNext)
        viewModel.showPreviousDay()
        val yesterday = viewModel.state.value
        assertEquals(todayEpochDay - 1, yesterday.selectedEpochDay)
        assertEquals(todayEpochDay - 1, yesterday.stateDateEpochDay)
        assertFalse(yesterday.fallback)
        assertTrue(yesterday.canGoNext)
        viewModel.showNextDay()
        assertEquals(todayEpochDay, viewModel.state.value.selectedEpochDay)
    }

    @Test
    fun `day without stored data shows the empty state for that day only`() {
        val viewModel = viewModel(listOf(scoredNight(todayEpochDay - 2), scoredNight(todayEpochDay)))
        viewModel.showPreviousDay()
        val state = viewModel.state.value
        assertTrue(state.emptyDay)
        assertEquals(todayEpochDay - 1, state.selectedEpochDay)
    }

    @Test
    fun `cannot go back past the earliest stored day`() {
        val viewModel = viewModel(listOf(scoredNight(todayEpochDay - 1), scoredNight(todayEpochDay)))
        viewModel.showPreviousDay()
        assertFalse(viewModel.state.value.canGoPrevious)
        viewModel.showPreviousDay()
        assertEquals(todayEpochDay - 1, viewModel.state.value.selectedEpochDay)
    }

    @Test
    fun `short history reports calibrating with the number of nights`() {
        val history = (1..SHORT_HISTORY_NIGHTS).map { scoredNight(todayEpochDay - it) }
        val viewModel = viewModel(history + scoredNight(todayEpochDay))
        val state = viewModel.state.value
        assertTrue(state.calibrating)
        assertEquals(SHORT_HISTORY_NIGHTS, state.nightsAvailable)
    }

    private fun viewModel(rows: List<DayMetrics>) =
        TodayViewModel(FakeDayRepository(rows), StubKeyRepository, StubSyncScheduler, clock, testDispatcher)

    private fun stepsOnly(epochDay: Long) = emptyDay(epochDay).copy(steps = STEPS)

    private fun batteryOnly(epochDay: Long) =
        emptyDay(epochDay).copy(bodyBattery = BodyBatteryDay(LocalDate(epochDay), 60, null, emptyList()))

    private fun scoredNight(epochDay: Long): DayMetrics {
        val date = LocalDate(epochDay)
        return emptyDay(epochDay).copy(
            sleep =
                SleepNight(
                    calendarDate = date,
                    totalSleepSeconds = SLEEP_SECONDS,
                    deepSleepSeconds = DEEP_SECONDS,
                    remSleepSeconds = REM_SECONDS,
                    lightSleepSeconds = LIGHT_SECONDS,
                    awakeSleepSeconds = AWAKE_SECONDS,
                    sleepNeedSeconds = NEED_SECONDS,
                    overallSleepScore = SLEEP_SCORE,
                    sleepScoreComponents = emptyMap(),
                    averageRespiration = RESPIRATION,
                    averageHeartRate = SLEEP_HEART_RATE,
                    averageSleepStress = SLEEP_STRESS,
                    awakeCount = 2,
                ),
            hrv = HrvNight(date, HRV_MS, HRV_MS, HRV_LOW, HRV_LOW, HRV_UPPER, HRV_UPPER, "BALANCED"),
            heartRate =
                HeartRateDay(
                    date,
                    RESTING_HR,
                    (0 until FULL_DAY_SAMPLES).map { HeartRateDay.TimedHeartRate(it * SAMPLE_MILLIS, SAMPLE_BPM) },
                ),
            bodyBattery = BodyBatteryDay(date, 70, 40, emptyList()),
        )
    }

    private fun emptyDay(epochDay: Long) =
        DayMetrics(
            calendarDate = LocalDate(epochDay),
            sleep = null,
            hrv = null,
            heartRate = null,
            bodyBattery = null,
            workouts = emptyList(),
            heartRateZones = null,
            steps = null,
            averageStress = null,
        )

    private class FakeDayRepository(
        initial: List<DayMetrics>,
    ) : DayRepository {
        val rows = MutableStateFlow(initial)
        val journals = MutableStateFlow<Map<Long, JournalDay>>(emptyMap())

        override fun observeDay(dateEpochDay: Long): Flow<DayMetrics?> =
            rows.map { list -> list.firstOrNull { it.calendarDate.epochDay == dateEpochDay } }

        override suspend fun day(dateEpochDay: Long): DayMetrics? = rows.value.firstOrNull { it.calendarDate.epochDay == dateEpochDay }

        override suspend fun daysBetween(
            fromEpochDay: Long,
            toEpochDay: Long,
        ): List<DayMetrics> =
            rows.value
                .filter { it.calendarDate.epochDay in fromEpochDay..toEpochDay }
                .sortedBy { it.calendarDate.epochDay }

        override fun observeJournal(dateEpochDay: Long): Flow<JournalDay?> = journals.map { it[dateEpochDay] }

        override fun observeJournalsBetween(
            fromEpochDay: Long,
            toEpochDay: Long,
        ): Flow<List<JournalDay>> =
            journals.map { map ->
                map.values.filter { it.calendarDate.epochDay in fromEpochDay..toEpochDay }
            }

        override suspend fun journal(dateEpochDay: Long): JournalDay? = journals.value[dateEpochDay]

        override suspend fun journalsBetween(
            fromEpochDay: Long,
            toEpochDay: Long,
        ): List<JournalDay> = journals.value.values.filter { it.calendarDate.epochDay in fromEpochDay..toEpochDay }

        override suspend fun upsertJournal(entry: JournalDay) {
            journals.value = journals.value + (entry.calendarDate.epochDay to entry)
        }
    }

    private object StubKeyRepository : KeyRepository {
        override suspend fun hasApiKey(): Boolean = true

        override suspend fun storeApiKey(
            apiKey: String,
            expiryEpochDay: Long?,
        ): KeyExpiryState = KeyExpiryState(null, null, false)

        override suspend fun deleteApiKey() = Unit

        override suspend fun keyExpiryState(): KeyExpiryState = KeyExpiryState(null, null, false)
    }

    private object StubSyncScheduler : SyncScheduler {
        override fun schedulePeriodicSync() = Unit

        override fun triggerManualSync() = Unit

        override fun triggerHistoryBackfill() = Unit

        override fun manualSyncState(): Flow<SyncState> = MutableStateFlow(SyncState.IDLE)

        override fun periodicSyncEnabled(): Flow<Boolean> = MutableStateFlow(false)
    }

    private companion object {
        const val STEPS = 4_000
        const val HISTORY_NIGHTS = 20
        const val SHORT_HISTORY_NIGHTS = 8
        const val SLEEP_SECONDS = 27_000
        const val DEEP_SECONDS = 5_000
        const val REM_SECONDS = 6_000
        const val LIGHT_SECONDS = 14_000
        const val AWAKE_SECONDS = 2_000
        const val NEED_SECONDS = 28_800
        const val SLEEP_SCORE = 80
        const val RESPIRATION = 14.0
        const val SLEEP_HEART_RATE = 52.0
        const val SLEEP_STRESS = 20.0
        const val HRV_MS = 55
        const val HRV_LOW = 40
        const val HRV_UPPER = 70
        const val RESTING_HR = 50
        const val FULL_DAY_SAMPLES = 700
        const val SAMPLE_MILLIS = 120_000L
        const val SAMPLE_BPM = 60
    }
}
