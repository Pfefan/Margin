package app.margin.app.journal

import app.margin.core.data.repo.DayRepository
import app.margin.core.domain.model.DayMetrics
import app.margin.core.domain.model.HabitEntry
import app.margin.core.domain.model.JournalDay
import app.margin.core.domain.model.JournalHabit
import app.margin.core.domain.model.LocalDate
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

internal class JournalViewModelTest {
    @Test
    fun `toggle moves from not logged to logged and back`() {
        runTest {
            val repo = FakeDayRepository()
            val vm = JournalViewModel(repo, Dispatchers.Unconfined)
            vm.load(LocalDate(20000L))
            vm.onToggleHabit(JournalHabit.ALCOHOL)
            assertEquals(true, habitLogged(vm, JournalHabit.ALCOHOL))
            vm.onToggleHabit(JournalHabit.ALCOHOL)
            val entry = vm.state.value.entries[JournalHabit.ALCOHOL]
            assertTrue(entry == null || entry.logged == false, "toggling off returns to not logged, got $entry")
        }
    }

    @Test
    fun `load without enough entries reports correlations as not ready`() {
        runTest {
            val vm = JournalViewModel(FakeDayRepository(), Dispatchers.Unconfined)
            vm.load(LocalDate(20000L))
            assertEquals(false, vm.state.value.correlationsReady)
            assertTrue(
                vm.state.value.correlationLines
                    .isEmpty(),
            )
        }
    }

    @Test
    fun `quantity applies to alcohol and caffeine`() {
        runTest {
            val repo = FakeDayRepository()
            val vm = JournalViewModel(repo, Dispatchers.Unconfined)
            vm.load(LocalDate(20000L))
            vm.onToggleHabit(JournalHabit.ALCOHOL)
            vm.onQuantityChanged(JournalHabit.ALCOHOL, 3)
            assertEquals(3, habitQuantity(vm, JournalHabit.ALCOHOL))
        }
    }

    @Test
    fun `morning rating clamps to one through five`() {
        runTest {
            val repo = FakeDayRepository()
            val vm = JournalViewModel(repo, Dispatchers.Unconfined)
            vm.onMorningRating(7)
            assertNull(vm.state.value.morningRating)
            vm.onMorningRating(3)
            assertEquals(3, vm.state.value.morningRating)
        }
    }

    @Test
    fun `save writes the entry through the repository`() {
        runTest {
            val repo = FakeDayRepository()
            val vm = JournalViewModel(repo, Dispatchers.Unconfined)
            vm.load(LocalDate(20000L))
            vm.onToggleHabit(JournalHabit.ILLNESS)
            vm.onMorningRating(2)
            vm.onSave()
            assertEquals(1, repo.saved.size)
            val saved = repo.saved.first()
            assertEquals(LocalDate(20000L), saved.calendarDate)
            assertEquals(true, savedHabitLogged(saved, JournalHabit.ILLNESS))
            assertEquals(2, saved.morningRating)
        }
    }

    @Test
    fun `load pulls an existing entry into state`() {
        runTest {
            val existing =
                JournalDay(
                    calendarDate = LocalDate(20000L),
                    entries = mapOf(JournalHabit.ALCOHOL to HabitEntry(logged = true, quantity = 1)),
                    morningRating = 4,
                )
            val repo = FakeDayRepository(journal = existing)
            val vm = JournalViewModel(repo, Dispatchers.Unconfined)
            vm.load(LocalDate(20000L))
            assertEquals(4, vm.state.value.morningRating)
            assertEquals(true, habitLogged(vm, JournalHabit.ALCOHOL))
        }
    }

    private fun habitLogged(
        vm: JournalViewModel,
        habit: JournalHabit,
    ): Boolean? =
        vm.state.value.entries[habit]
            ?.logged

    private fun habitQuantity(
        vm: JournalViewModel,
        habit: JournalHabit,
    ): Int? =
        vm.state.value.entries[habit]
            ?.quantity

    private fun savedHabitLogged(
        saved: JournalDay,
        habit: JournalHabit,
    ): Boolean? =
        saved.entries[habit]
            ?.logged

    private class FakeDayRepository(
        val journal: JournalDay? = null,
    ) : DayRepository {
        val saved = mutableListOf<JournalDay>()

        override fun observeDay(dateEpochDay: Long): Flow<DayMetrics?> = flowOf(null)

        override suspend fun day(dateEpochDay: Long): DayMetrics? = null

        override suspend fun daysBetween(
            fromEpochDay: Long,
            toEpochDay: Long,
        ): List<DayMetrics> = emptyList()

        override fun observeJournal(dateEpochDay: Long): Flow<JournalDay?> = flowOf(journal)

        override fun observeJournalsBetween(
            fromEpochDay: Long,
            toEpochDay: Long,
        ): Flow<List<JournalDay>> = flowOf(listOfNotNull(journal))

        override suspend fun journal(dateEpochDay: Long): JournalDay? = journal

        override suspend fun journalsBetween(
            fromEpochDay: Long,
            toEpochDay: Long,
        ): List<JournalDay> = listOfNotNull(journal)

        override suspend fun upsertJournal(entry: JournalDay) {
            saved.add(entry)
        }
    }
}
