package app.margin.app.today

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.margin.app.di.IoDispatcher
import app.margin.core.data.repo.DayRepository
import app.margin.core.domain.model.LocalDate
import app.margin.core.domain.summary.SummaryTexts
import app.margin.core.domain.summary.TrendAlert
import dagger.hilt.android.lifecycle.HiltViewModel
import java.time.Clock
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
)

data class TodayUiState(
    val recovery: Int? = null,
    val recoveryState: String = "no_data",
    val strain: Int? = null,
    val strainState: String = "no_data",
    val sleepHours: Double? = null,
    val summaryLines: List<String> = emptyList(),
    val alerts: List<TrendAlert> = emptyList(),
    val calibrating: Boolean = false,
    val emptyDay: Boolean = true,
    val stateDateEpochDay: Long? = null,
    val fallback: Boolean = false,
    val nightsAvailable: Int = 0,
    val missing: List<MissingInput> = emptyList(),
    val drivers: List<RecoveryDriver> = emptyList(),
    val selectedEpochDay: Long = 0L,
    val todayEpochDay: Long = 0L,
    val canGoPrevious: Boolean = false,
    val canGoNext: Boolean = false,
)

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class TodayViewModel
    @Inject
    constructor(
        private val dayRepository: DayRepository,
        private val clock: Clock,
        @IoDispatcher private val ioDispatcher: CoroutineDispatcher,
    ) : ViewModel() {
        private val _state = MutableStateFlow(TodayUiState())
        val state: StateFlow<TodayUiState> = _state.asStateFlow()
        private val refreshTick = MutableStateFlow(0)

        // 0 is today, -1 is yesterday, and so on.
        private val selectedOffset = MutableStateFlow(0)

        init {
            viewModelScope.launch(ioDispatcher) {
                combine(refreshTick, selectedOffset) { _, offset -> offset }
                    .flatMapLatest { offset ->
                        val today =
                            LocalDate(
                                java.time.LocalDate
                                    .now(clock)
                                    .toEpochDay(),
                            )
                        combine(
                            dayRepository.observeDay(today.epochDay + offset),
                            dayRepository.observeJournalsBetween(
                                today.epochDay - TodayStateBuilder.HISTORY_DAYS,
                                today.epochDay,
                            ),
                        ) { _, _ -> today to offset }
                    }.collect { (today, offset) -> _state.value = buildState(today, offset) }
            }
        }

        fun refresh() {
            selectedOffset.value = 0
            refreshTick.value += 1
        }

        fun showPreviousDay() {
            if (_state.value.canGoPrevious) selectedOffset.value -= 1
        }

        fun showNextDay() {
            if (selectedOffset.value < 0) selectedOffset.value += 1
        }

        private suspend fun buildState(
            today: LocalDate,
            offset: Int,
        ): TodayUiState {
            val selected = today + offset
            val days = dayRepository.daysBetween(today.epochDay - TodayStateBuilder.HISTORY_DAYS, today.epochDay)
            val journals =
                days
                    .mapNotNull { day -> dayRepository.journal(day.calendarDate.epochDay)?.let { day.calendarDate.epochDay to it } }
                    .toMap()
            val earliest = days.filter { it.hasAnySignal }.minOfOrNull { it.calendarDate.epochDay }
            return TodayStateBuilder
                .build(
                    today,
                    days,
                    journals,
                    SummaryTexts.forLanguage(
                        java.util.Locale
                            .getDefault()
                            .language,
                    ),
                    selected,
                ).copy(
                    selectedEpochDay = selected.epochDay,
                    todayEpochDay = today.epochDay,
                    canGoPrevious = earliest != null && selected.epochDay > earliest,
                    canGoNext = offset < 0,
                )
        }
    }
