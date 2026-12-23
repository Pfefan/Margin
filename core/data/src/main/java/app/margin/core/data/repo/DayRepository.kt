package app.margin.core.data.repo

import app.margin.core.domain.model.CustomHabitDefinition
import app.margin.core.domain.model.DayMetrics
import app.margin.core.domain.model.JournalDay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf

interface DayRepository {
    fun observeDay(dateEpochDay: Long): Flow<DayMetrics?>

    suspend fun day(dateEpochDay: Long): DayMetrics?

    suspend fun daysBetween(
        fromEpochDay: Long,
        toEpochDay: Long,
    ): List<DayMetrics>

    suspend fun daysSummaryBetween(
        fromEpochDay: Long,
        toEpochDay: Long,
    ): List<DayMetrics> = daysBetween(fromEpochDay, toEpochDay)

    fun observeJournal(dateEpochDay: Long): Flow<JournalDay?>

    fun observeJournalsBetween(
        fromEpochDay: Long,
        toEpochDay: Long,
    ): Flow<List<JournalDay>>

    suspend fun journal(dateEpochDay: Long): JournalDay?

    suspend fun journalsBetween(
        fromEpochDay: Long,
        toEpochDay: Long,
    ): List<JournalDay>

    suspend fun upsertJournal(entry: JournalDay)

    fun observeCustomHabits(): Flow<List<CustomHabitDefinition>> = flowOf(emptyList())

    suspend fun customHabits(): List<CustomHabitDefinition> = emptyList()

    suspend fun upsertCustomHabit(habit: CustomHabitDefinition) = Unit

    suspend fun deleteCustomHabit(id: String) = Unit
}
