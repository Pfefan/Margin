package app.margin.app.journal

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.margin.app.di.IoDispatcher
import app.margin.core.data.repo.DayRepository
import app.margin.core.domain.journal.CorrelationState
import app.margin.core.domain.journal.JournalCorrelations
import app.margin.core.domain.model.HabitEntry
import app.margin.core.domain.model.JournalDay
import app.margin.core.domain.model.JournalHabit
import app.margin.core.domain.model.LocalDate
import app.margin.core.domain.summary.SummaryTexts
import dagger.hilt.android.lifecycle.HiltViewModel
import java.util.Locale
import javax.inject.Inject
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class JournalUiState(
    val date: LocalDate = LocalDate(0L),
    val entries: Map<JournalHabit, HabitEntry> = emptyMap(),
    val morningRating: Int? = null,
    val entryCount: Int = 0,
    val correlationsReady: Boolean = false,
    val correlationLines: List<String> = emptyList(),
)

interface JournalEvents {
    fun onToggleHabit(habit: JournalHabit)

    fun onQuantityChanged(
        habit: JournalHabit,
        quantity: Int?,
    )

    fun onMorningRating(rating: Int)

    fun onSave()
}

@HiltViewModel
class JournalViewModel
    @Inject
    constructor(
        private val dayRepository: DayRepository,
        @IoDispatcher private val ioDispatcher: CoroutineDispatcher,
    ) : ViewModel(),
        JournalEvents {
        private val _state = MutableStateFlow(JournalUiState())
        val state: StateFlow<JournalUiState> = _state.asStateFlow()

        fun load(date: LocalDate) {
            _state.update { it.copy(date = date) }
            viewModelScope.launch(ioDispatcher) {
                val existing = dayRepository.journal(date.epochDay)
                _state.update {
                    it.copy(
                        entries = existing?.entries.orEmpty(),
                        morningRating = existing?.morningRating,
                    )
                }
                val correlations = correlationState(date)
                _state.update {
                    it.copy(
                        entryCount = correlations.entryCount,
                        correlationsReady = correlations.ready,
                        correlationLines = correlationLines(correlations),
                    )
                }
            }
        }

        private suspend fun correlationState(today: LocalDate): CorrelationState {
            val from = today.epochDay - CORRELATION_HISTORY_DAYS
            val days = dayRepository.daysBetween(from, today.epochDay)
            val journals = dayRepository.journalsBetween(from, today.epochDay).associateBy { it.calendarDate.epochDay }
            return JournalCorrelations.compute(days.map { it to journals[it.calendarDate.epochDay] })
        }

        private fun correlationLines(state: CorrelationState): List<String> {
            val texts = SummaryTexts.forLanguage(Locale.getDefault().language)
            return state.correlations
                .filter { it.isMeaningful }
                .sortedByDescending { abs(it.delta) }
                .map { texts.correlation(it.habit, abs(it.delta).roundToInt(), it.delta > 0, it.sampleCount) }
        }

        override fun onToggleHabit(habit: JournalHabit) {
            _state.update { current ->
                val existing = current.entries[habit] ?: HabitEntry.NotLogged
                val toggled =
                    if (existing.logged) {
                        HabitEntry.NotLogged
                    } else {
                        HabitEntry(logged = true, quantity = existing.quantity)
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
                    ),
                )
            }
        }

        companion object {
            val MORNING_RATING_RANGE = 1..5
            private const val CORRELATION_HISTORY_DAYS = 120L
        }
    }
