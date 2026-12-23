package app.margin.app.trends

import app.margin.core.data.repo.DayRepository
import app.margin.core.domain.model.DayMetrics
import app.margin.core.domain.model.HeartRateDay
import app.margin.core.domain.model.HeartRateZones
import app.margin.core.domain.model.HrvNight
import app.margin.core.domain.model.JournalDay
import app.margin.core.domain.model.LocalDate
import app.margin.core.domain.model.SleepNight
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class TrendsViewModelTest {
    private val fixedClock: Clock = Clock.fixed(Instant.parse("2026-06-15T10:00:00Z"), ZoneOffset.UTC)
    private val todayEpochDay: Long =
        java.time.LocalDate
            .now(fixedClock)
            .toEpochDay()

    @Test
    fun `loads summary history without daysBetween and computes strain from precomputedTrimpLoad`() =
        runTest {
            val dispatcher = StandardTestDispatcher(testScheduler)
            val days =
                (0L until 14L).map { offset ->
                    val epoch = todayEpochDay - (13L - offset)
                    val date = LocalDate(epoch)
                    DayMetrics(
                        calendarDate = date,
                        sleep =
                            SleepNight(
                                calendarDate = date,
                                totalSleepSeconds = 27_000,
                                deepSleepSeconds = 5_400,
                                remSleepSeconds = 6_000,
                                lightSleepSeconds = 15_600,
                                awakeSleepSeconds = 600,
                                sleepNeedSeconds = 28_800,
                                overallSleepScore = 82,
                                sleepScoreComponents = emptyMap(),
                                averageRespiration = 14.5,
                                averageHeartRate = 54.0,
                                averageSleepStress = 12.0,
                                awakeCount = 1,
                            ),
                        hrv = HrvNight(date, 65, 63, null, 55, 75, null, "BALANCED"),
                        heartRate =
                            HeartRateDay(
                                calendarDate = date,
                                restingHeartRate = 54,
                                samples = emptyList(),
                                sampleCount = 650,
                                precomputedTrimpLoad = 120.0,
                            ),
                        bodyBattery = null,
                        workouts = emptyList(),
                        heartRateZones = HeartRateZones(date, listOf(100, 120, 140, 160, 180), 190, 54),
                        steps = 8_000,
                        averageStress = 25,
                    )
                }
            val repo = SummaryOnlyRepository(days)
            val vm = TrendsViewModel(repo, fixedClock, dispatcher)
            advanceUntilIdle()

            assertEquals(0, repo.fullSeriesCalls)
            assertTrue(repo.summaryCalls >= 1)
            assertFalse(vm.state.value.isLoading)
            assertNotNull(vm.state.value.weeklyReview)
            assertNotNull(
                vm.state.value.weeklyReview
                    ?.avgStrain21,
            )

            vm.selectMetric(TrendMetric.STRAIN)
            advanceUntilIdle()
            assertEquals(14, vm.state.value.points.size)
            assertTrue(
                vm.state.value.points
                    .all { it.value > 0.0 },
            )
        }

    private class SummaryOnlyRepository(
        private val days: List<DayMetrics>,
    ) : DayRepository {
        var fullSeriesCalls = 0
        var summaryCalls = 0

        override fun observeDay(dateEpochDay: Long): Flow<DayMetrics?> =
            MutableStateFlow(days.firstOrNull { it.calendarDate.epochDay == dateEpochDay })

        override suspend fun day(dateEpochDay: Long): DayMetrics? = days.firstOrNull { it.calendarDate.epochDay == dateEpochDay }

        override suspend fun daysBetween(
            fromEpochDay: Long,
            toEpochDay: Long,
        ): List<DayMetrics> {
            fullSeriesCalls++
            return days.filter { it.calendarDate.epochDay in fromEpochDay..toEpochDay }
        }

        override suspend fun daysSummaryBetween(
            fromEpochDay: Long,
            toEpochDay: Long,
        ): List<DayMetrics> {
            summaryCalls++
            return days.filter { it.calendarDate.epochDay in fromEpochDay..toEpochDay }
        }

        override fun observeJournal(dateEpochDay: Long): Flow<JournalDay?> = MutableStateFlow(null)

        override fun observeJournalsBetween(
            fromEpochDay: Long,
            toEpochDay: Long,
        ): Flow<List<JournalDay>> = MutableStateFlow(emptyList())

        override suspend fun journal(dateEpochDay: Long): JournalDay? = null

        override suspend fun journalsBetween(
            fromEpochDay: Long,
            toEpochDay: Long,
        ): List<JournalDay> = emptyList()

        override suspend fun upsertJournal(entry: JournalDay) = Unit
    }
}
