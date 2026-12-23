package app.margin.core.domain.journal

import app.margin.core.domain.model.CustomHabitDefinition
import app.margin.core.domain.model.DayMetrics
import app.margin.core.domain.model.JournalDay
import app.margin.core.domain.model.JournalHabit
import app.margin.core.domain.scoring.BaselineBuilder
import app.margin.core.domain.scoring.RecoveryScorer
import kotlin.math.abs
import kotlin.math.roundToInt

data class CorrelationResult(
    val habit: JournalHabit,
    val sampleCount: Int,
    val meanWhenLogged: Double,
    val meanWhenNotLogged: Double,
) {
    val delta: Double get() = meanWhenLogged - meanWhenNotLogged

    val isMeaningful: Boolean
        get() = sampleCount >= JournalCorrelations.MIN_SAMPLES_FOR_MEANING && abs(delta) >= JournalCorrelations.MEANINGFUL_DELTA
}

data class CustomCorrelationResult(
    val habitId: String,
    val habitName: String,
    val sampleCount: Int,
    val meanWhenLogged: Double,
    val meanWhenNotLogged: Double,
) {
    val delta: Double get() = meanWhenLogged - meanWhenNotLogged

    val isMeaningful: Boolean
        get() = sampleCount >= JournalCorrelations.MIN_SAMPLES_FOR_MEANING && abs(delta) >= JournalCorrelations.MEANINGFUL_DELTA
}

data class CorrelationState(
    val ready: Boolean,
    val entryCount: Int,
    val correlations: List<CorrelationResult>,
    val customCorrelations: List<CustomCorrelationResult> = emptyList(),
) {
    companion object {
        val NotEnoughData = CorrelationState(ready = false, entryCount = 0, correlations = emptyList())
    }
}

object JournalCorrelations {
    const val MIN_ENTRIES = 21
    const val MIN_LOGGED_PER_GROUP = 5
    const val MIN_SAMPLES_FOR_MEANING = 10
    const val MEANINGFUL_DELTA = 2.0

    fun compute(
        days: List<Pair<DayMetrics, JournalDay?>>,
        customHabits: List<CustomHabitDefinition> = emptyList(),
    ): CorrelationState {
        val entries = days.count { it.second != null }
        if (entries < MIN_ENTRIES) {
            return CorrelationState(ready = false, entryCount = entries, correlations = emptyList())
        }
        val history = days.map { it.first to null }
        val scored =
            days.mapNotNull { (day, journal) ->
                val score = RecoveryScorer.score(day, BaselineBuilder.build(history, day.calendarDate)).value
                if (score != null && journal != null) journal to score else null
            }
        val correlations =
            JournalHabit.entries.mapNotNull { habit ->
                val logged = scored.filter { it.first.entries[habit]?.logged == true }.map { it.second }
                val notLogged = scored.filter { it.first.entries[habit]?.logged != true }.map { it.second }
                if (logged.size < MIN_LOGGED_PER_GROUP || notLogged.size < MIN_LOGGED_PER_GROUP) return@mapNotNull null
                CorrelationResult(
                    habit = habit,
                    sampleCount = logged.size + notLogged.size,
                    meanWhenLogged = logged.average(),
                    meanWhenNotLogged = notLogged.average(),
                )
            }
        val customCorrelations =
            customHabits.mapNotNull { custom ->
                val logged = scored.filter { it.first.customEntries[custom.id]?.logged == true }.map { it.second }
                val notLogged = scored.filter { it.first.customEntries[custom.id]?.logged != true }.map { it.second }
                if (logged.size < MIN_LOGGED_PER_GROUP || notLogged.size < MIN_LOGGED_PER_GROUP) return@mapNotNull null
                CustomCorrelationResult(
                    habitId = custom.id,
                    habitName = custom.name,
                    sampleCount = logged.size + notLogged.size,
                    meanWhenLogged = logged.average(),
                    meanWhenNotLogged = notLogged.average(),
                )
            }
        return CorrelationState(
            ready = true,
            entryCount = entries,
            correlations = correlations,
            customCorrelations = customCorrelations,
        )
    }

    fun describe(result: CorrelationResult): String {
        val direction = if (result.delta > 0) "higher" else "lower"
        val magnitude = abs(result.delta).roundToInt()
        val habitName =
            result.habit.name
                .lowercase()
                .replace('_', ' ')
        return "$habitName: recovery $magnitude pts $direction when logged (n=${result.sampleCount})"
    }
}
