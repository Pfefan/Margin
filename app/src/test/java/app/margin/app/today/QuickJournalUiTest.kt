package app.margin.app.today

import app.margin.core.domain.model.CustomHabitDefinition
import app.margin.core.domain.model.HabitEntry
import app.margin.core.domain.model.JournalDay
import app.margin.core.domain.model.JournalHabit
import app.margin.core.domain.model.LocalDate
import com.google.common.truth.Truth.assertThat
import org.junit.jupiter.api.Test

class QuickJournalUiTest {
    @Test
    fun `enables auto-fill when today is unlogged and yesterday had habits`() {
        val yesterday =
            JournalDay(
                calendarDate = LocalDate(19_999L),
                entries = mapOf(JournalHabit.LATE_CAFFEINE to HabitEntry(logged = true, quantity = 2, timeMinutesOfDay = 16 * 60)),
                morningRating = 4,
            )
        val ui = buildQuickJournalUi(journal = null, yesterdayJournal = yesterday, customHabits = emptyList())

        assertThat(ui.logged).isFalse()
        assertThat(ui.canAutoFillYesterday).isTrue()
    }

    @Test
    fun `summarizes logged built-in habits, custom habits, note, and morning rating`() {
        val magnesium = CustomHabitDefinition(id = "mag", name = "Magnesium")
        val today =
            JournalDay(
                calendarDate = LocalDate(20_000L),
                entries = mapOf(JournalHabit.ALCOHOL to HabitEntry(logged = true, quantity = 1)),
                morningRating = 5,
                customEntries = mapOf("mag" to HabitEntry(logged = true)),
                note = "Felt rested",
            )
        val ui = buildQuickJournalUi(journal = today, yesterdayJournal = null, customHabits = listOf(magnesium))

        assertThat(ui.logged).isTrue()
        assertThat(ui.canAutoFillYesterday).isFalse()
        assertThat(ui.loggedBuiltInHabits).containsExactly(JournalHabit.ALCOHOL)
        assertThat(ui.loggedCustomNames).containsExactly("Magnesium")
        assertThat(ui.morningRating).isEqualTo(5)
        assertThat(ui.hasNote).isTrue()
    }
}
