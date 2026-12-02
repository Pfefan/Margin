package app.margin.core.domain.journal

import app.margin.core.domain.model.DayMetrics
import app.margin.core.domain.model.HabitEntry
import app.margin.core.domain.model.HeartRateDay
import app.margin.core.domain.model.HrvNight
import app.margin.core.domain.model.JournalDay
import app.margin.core.domain.model.JournalHabit
import app.margin.core.domain.model.LocalDate
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

internal class JournalCorrelationsTest {
    @Test
    fun `fewer than twenty one entries yields not enough data`() {
        val days = (0 until 10).map { dayWithJournal(it, false) }
        val state = JournalCorrelations.compute(days)
        assertFalse(state.ready)
        assertEquals(10, state.entryCount)
        assertTrue(state.correlations.isEmpty())
    }

    @Test
    fun `thirty alternating entries produces correlations`() {
        val days = (0 until 30).map { index -> dayWithJournal(index, logged = index % 2 == 0) }
        val state = JournalCorrelations.compute(days)
        assertTrue(state.ready)
        assertEquals(30, state.entryCount)
        assertTrue(state.correlations.isNotEmpty())
    }

    @Test
    fun `fewer than five logged days does not produce a correlation`() {
        val days = (0 until 25).map { index -> dayWithJournal(index, logged = index >= 22) }
        val state = JournalCorrelations.compute(days)
        assertTrue(state.ready)
        assertTrue(state.correlations.none { it.habit == JournalHabit.ALCOHOL })
    }

    @Test
    fun `a habit never logged does not produce a correlation`() {
        val days = (0 until 21).map { dayWithJournal(it, logged = false) }
        val state = JournalCorrelations.compute(days)
        assertTrue(state.ready)
        assertTrue(state.correlations.none { it.habit == JournalHabit.ALCOHOL })
    }

    @Test
    fun `describe names the habit and direction`() {
        val result =
            CorrelationResult(
                habit = JournalHabit.ALCOHOL,
                sampleCount = 10,
                meanWhenLogged = 40.0,
                meanWhenNotLogged = 55.0,
            )
        val text = JournalCorrelations.describe(result)
        assertTrue(text.contains("alcohol"))
        assertTrue(text.contains("lower"))
    }

    private fun dayWithJournal(
        index: Int,
        logged: Boolean,
    ): Pair<DayMetrics, JournalDay?> {
        val date = LocalDate(20000L + index)
        val day =
            DayMetrics(
                calendarDate = date,
                sleep = null,
                hrv =
                    HrvNight(
                        calendarDate = date,
                        lastNightAvgMs = if (logged) 45 else 65,
                        weeklyAvgMs = 55,
                        baselineLowMs = null,
                        baselineBalancedLowMs = null,
                        baselineBalancedUpperMs = null,
                        baselineHighMs = null,
                        status = null,
                    ),
                heartRate = HeartRateDay(date, 50, (0 until 700).map { HeartRateDay.TimedHeartRate(it * 120_000L, 55) }),
                bodyBattery = null,
                workouts = emptyList(),
                heartRateZones = null,
                steps = 5000,
                averageStress = null,
            )
        val journal =
            JournalDay(
                calendarDate = date,
                entries = mapOf(JournalHabit.ALCOHOL to HabitEntry(logged = logged, quantity = null)),
                morningRating = null,
            )
        return day to journal
    }
}
