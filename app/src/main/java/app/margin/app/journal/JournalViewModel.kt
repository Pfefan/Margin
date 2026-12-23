package app.margin.app.journal

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.margin.app.di.IoDispatcher
import app.margin.core.data.repo.DayRepository
import app.margin.core.domain.journal.CorrelationState
import app.margin.core.domain.journal.JournalCorrelations
import app.margin.core.domain.journal.MorningRatingCalibration
import app.margin.core.domain.journal.RatingBucket
import app.margin.core.domain.model.CustomHabitDefinition
import app.margin.core.domain.model.HabitEntry
import app.margin.core.domain.model.JournalDay
import app.margin.core.domain.model.JournalHabit
import app.margin.core.domain.model.LocalDate
import app.margin.core.domain.summary.SummaryTexts
import dagger.hilt.android.lifecycle.HiltViewModel
import java.util.Locale
import java.util.UUID
import javax.inject.Inject
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class CorrelationBarUi(
    val habit: JournalHabit,
    val deltaPoints: Int,
    val sampleCount: Int,
)

data class CustomCorrelationBarUi(
    val habitId: String,
    val habitName: String,
    val deltaPoints: Int,
    val sampleCount: Int,
)

data class JournalUiState(
    val date: LocalDate = LocalDate(0L),
    val entries: Map<JournalHabit, HabitEntry> = emptyMap(),
    val customHabits: List<CustomHabitDefinition> = emptyList(),
    val customEntries: Map<String, HabitEntry> = emptyMap(),
    val note: String = "",
    val morningRating: Int? = null,
    val canAutoFillYesterday: Boolean = false,
    val entryCount: Int = 0,
    val correlationsReady: Boolean = false,
    val correlationLines: List<String> = emptyList(),
    val correlationBars: List<CorrelationBarUi> = emptyList(),
    val customCorrelationBars: List<CustomCorrelationBarUi> = emptyList(),
    val calibrationCount: Int = 0,
    val calibrationReady: Boolean = false,
    val calibrationBuckets: List<RatingBucket> = emptyList(),
)

interface JournalEvents {
    fun onToggleHabit(habit: JournalHabit)

    fun onQuantityChanged(
        habit: JournalHabit,
        quantity: Int?,
    )

    fun onTimeChanged(
        habit: JournalHabit,
        minutesOfDay: Int?,
    ) = Unit

    fun onToggleCustomHabit(habitId: String) = Unit

    fun onCustomQuantityChanged(
        habitId: String,
        quantity: Int?,
    ) = Unit

    fun onCustomTimeChanged(
        habitId: String,
        minutesOfDay: Int?,
    ) = Unit

    fun onAddCustomHabit(
        name: String,
        supportsQuantity: Boolean,
        supportsTime: Boolean,
    ) = Unit

    fun onDeleteCustomHabit(habitId: String) = Unit

    fun onNoteChanged(note: String) = Unit

    fun onAutoFillYesterday() = Unit

    fun onMorningRating(rating: Int)

    fun onSave()
}

@HiltViewModel
class JournalViewModel
    @Inject
    constructor(
        private val dayRepository: DayRepository,
        @param:IoDispatcher private val ioDispatcher: CoroutineDispatcher,
    ) : ViewModel(),
        JournalEvents {
        private val _state = MutableStateFlow(JournalUiState())
        val state: StateFlow<JournalUiState> = _state.asStateFlow()
        private var yesterdayJournal: JournalDay? = null

        fun load(date: LocalDate) {
            _state.update { it.copy(date = date) }
            viewModelScope.launch(ioDispatcher) {
                val existing = dayRepository.journal(date.epochDay)
                val yesterday = dayRepository.journal(date.epochDay - 1L)
                yesterdayJournal = yesterday
                val customHabits = dayRepository.customHabits()
                val yesterdayHasHabits =
                    yesterday != null &&
                        (yesterday.entries.values.any { it.logged } || yesterday.customEntries.values.any { it.logged })
                _state.update {
                    it.copy(
                        entries = existing?.entries.orEmpty(),
                        customHabits = customHabits,
                        customEntries = existing?.customEntries.orEmpty(),
                        note = existing?.note.orEmpty(),
                        morningRating = existing?.morningRating,
                        canAutoFillYesterday = yesterdayHasHabits,
                    )
                }
                refreshAnalytics(date, customHabits)
            }
        }

        private suspend fun refreshAnalytics(
            date: LocalDate,
            customHabits: List<CustomHabitDefinition>,
        ) {
            val from = date.epochDay - CORRELATION_HISTORY_DAYS
            val days = dayRepository.daysSummaryBetween(from, date.epochDay)
            val journals = dayRepository.journalsBetween(from, date.epochDay).associateBy { it.calendarDate.epochDay }
            val paired = days.map { it to journals[it.calendarDate.epochDay] }
            val correlations = JournalCorrelations.compute(paired, customHabits)
            val calibration = MorningRatingCalibration.compute(paired)
            _state.update {
                it.copy(
                    entryCount = correlations.entryCount,
                    correlationsReady = correlations.ready,
                    correlationLines = correlationLines(correlations),
                    correlationBars = correlationBars(correlations),
                    customCorrelationBars = customCorrelationBars(correlations),
                    calibrationCount = calibration.ratedCount,
                    calibrationReady = calibration.ready,
                    calibrationBuckets = calibration.buckets,
                )
            }
        }

        private fun correlationLines(state: CorrelationState): List<String> {
            val texts = SummaryTexts.forLanguage(Locale.getDefault().language)
            return state.correlations
                .filter { it.isMeaningful }
                .sortedByDescending { abs(it.delta) }
                .map { texts.correlation(it.habit, abs(it.delta).roundToInt(), it.delta > 0, it.sampleCount) }
        }

        private fun correlationBars(state: CorrelationState): List<CorrelationBarUi> =
            state.correlations
                .filter { it.isMeaningful }
                .sortedByDescending { abs(it.delta) }
                .map { CorrelationBarUi(it.habit, it.delta.roundToInt(), it.sampleCount) }

        private fun customCorrelationBars(state: CorrelationState): List<CustomCorrelationBarUi> =
            state.customCorrelations
                .filter { it.isMeaningful }
                .sortedByDescending { abs(it.delta) }
                .map { CustomCorrelationBarUi(it.habitId, it.habitName, it.delta.roundToInt(), it.sampleCount) }

        override fun onToggleHabit(habit: JournalHabit) {
            _state.update { current ->
                val existing = current.entries[habit] ?: HabitEntry.NotLogged
                val toggled =
                    if (existing.logged) {
                        HabitEntry.NotLogged
                    } else {
                        HabitEntry(
                            logged = true,
                            quantity = existing.quantity,
                            timeMinutesOfDay = existing.timeMinutesOfDay ?: defaultTimeForBuiltIn(habit),
                        )
                    }
                current.copy(entries = current.entries + (habit to toggled))
            }
        }

        override fun onQuantityChanged(
            habit: JournalHabit,
            quantity: Int?,
        ) {
            _state.update { current ->
                val existing = current.entries[habit] ?: return@update current
                current.copy(entries = current.entries + (habit to existing.copy(quantity = quantity)))
            }
        }

        override fun onTimeChanged(
            habit: JournalHabit,
            minutesOfDay: Int?,
        ) {
            _state.update { current ->
                val existing = current.entries[habit] ?: return@update current
                current.copy(entries = current.entries + (habit to existing.copy(timeMinutesOfDay = minutesOfDay)))
            }
        }

        override fun onToggleCustomHabit(habitId: String) {
            _state.update { current ->
                val definition = current.customHabits.firstOrNull { it.id == habitId } ?: return@update current
                val existing = current.customEntries[habitId] ?: HabitEntry.NotLogged
                val toggled =
                    if (existing.logged) {
                        HabitEntry.NotLogged
                    } else {
                        HabitEntry(
                            logged = true,
                            quantity = existing.quantity,
                            timeMinutesOfDay =
                                if (definition.supportsTime) {
                                    existing.timeMinutesOfDay ?: DEFAULT_CUSTOM_TIME_MINUTES
                                } else {
                                    null
                                },
                        )
                    }
                current.copy(customEntries = current.customEntries + (habitId to toggled))
            }
        }

        override fun onCustomQuantityChanged(
            habitId: String,
            quantity: Int?,
        ) {
            _state.update { current ->
                val existing = current.customEntries[habitId] ?: return@update current
                current.copy(customEntries = current.customEntries + (habitId to existing.copy(quantity = quantity)))
            }
        }

        override fun onCustomTimeChanged(
            habitId: String,
            minutesOfDay: Int?,
        ) {
            _state.update { current ->
                val existing = current.customEntries[habitId] ?: return@update current
                current.copy(customEntries = current.customEntries + (habitId to existing.copy(timeMinutesOfDay = minutesOfDay)))
            }
        }

        override fun onAddCustomHabit(
            name: String,
            supportsQuantity: Boolean,
            supportsTime: Boolean,
        ) {
            val trimmed = name.trim()
            if (trimmed.isEmpty()) return
            val habit =
                CustomHabitDefinition(
                    id = UUID.randomUUID().toString(),
                    name = trimmed,
                    supportsQuantity = supportsQuantity,
                    supportsTime = supportsTime,
                )
            _state.update { it.copy(customHabits = it.customHabits + habit) }
            viewModelScope.launch(ioDispatcher) {
                dayRepository.upsertCustomHabit(habit)
            }
        }

        override fun onDeleteCustomHabit(habitId: String) {
            _state.update { current ->
                current.copy(
                    customHabits = current.customHabits.filterNot { it.id == habitId },
                    customEntries = current.customEntries - habitId,
                )
            }
            viewModelScope.launch(ioDispatcher) {
                dayRepository.deleteCustomHabit(habitId)
            }
        }

        override fun onNoteChanged(note: String) {
            _state.update { it.copy(note = note.take(MAX_NOTE_LENGTH)) }
        }

        override fun onAutoFillYesterday() {
            val previous = yesterdayJournal ?: return
            _state.update { current ->
                val activeCustomIds = current.customHabits.map { it.id }.toSet()
                current.copy(
                    entries = previous.entries,
                    customEntries = previous.customEntries.filterKeys { it in activeCustomIds },
                )
            }
        }

        override fun onMorningRating(rating: Int) {
            if (rating in MORNING_RATING_RANGE) {
                _state.update { it.copy(morningRating = rating) }
            }
        }

        override fun onSave() {
            val current = _state.value
            viewModelScope.launch(ioDispatcher) {
                dayRepository.upsertJournal(
                    JournalDay(
                        calendarDate = current.date,
                        entries = current.entries,
                        morningRating = current.morningRating,
                        customEntries = current.customEntries,
                        note = current.note.trim().takeIf { it.isNotEmpty() },
                    ),
                )
            }
        }

        private fun defaultTimeForBuiltIn(habit: JournalHabit): Int? =
            when (habit) {
                JournalHabit.LATE_CAFFEINE -> DEFAULT_CAFFEINE_TIME_MINUTES
                JournalHabit.LATE_MEAL -> DEFAULT_MEAL_TIME_MINUTES
                JournalHabit.ALCOHOL -> DEFAULT_ALCOHOL_TIME_MINUTES
                else -> null
            }

        companion object {
            val MORNING_RATING_RANGE = 1..5
            private const val CORRELATION_HISTORY_DAYS = 120L
            private const val MAX_NOTE_LENGTH = 400
            private const val DEFAULT_CAFFEINE_TIME_MINUTES = 15 * 60
            private const val DEFAULT_MEAL_TIME_MINUTES = 20 * 60 + 30
            private const val DEFAULT_ALCOHOL_TIME_MINUTES = 20 * 60 + 30
            private const val DEFAULT_CUSTOM_TIME_MINUTES = 18 * 60
        }
    }
