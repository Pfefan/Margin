package app.margin.core.domain.insights

import app.margin.core.domain.journal.CorrelationResult
import app.margin.core.domain.model.DayMetrics
import app.margin.core.domain.model.HrvNight
import app.margin.core.domain.model.JournalHabit
import app.margin.core.domain.model.LocalDate
import app.margin.core.domain.model.SleepNight
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CoachingInsightsTest {
    @Test
    fun sleepPlannerAccumulatesDebtAndShiftsBedtimeEarlier() {
        val days =
            (1L..4L).map { d ->
                dayWithSleep(
                    epochDay = d,
                    totalSleepSeconds = 6 * 3600,
                    needSeconds = 8 * 3600,
                )
            }
        val peak = SleepPlanner.plan(days, todayStrainScore = 80, goal = SleepGoalMode.PEAK, targetWakeMinutesOfDay = 7 * 60)
        val getBy = SleepPlanner.plan(days, todayStrainScore = 80, goal = SleepGoalMode.GET_BY, targetWakeMinutesOfDay = 7 * 60)

        assertEquals(180, peak.sleepDebtMinutes)
        assertTrue(peak.strainAddMinutes > 0)
        assertTrue(peak.tonightNeedMinutes > getBy.tonightNeedMinutes)
        assertTrue(peak.timeInBedMinutes >= peak.tonightNeedMinutes)
    }

    @Test
    fun sleepPlannerComputesHighConsistencyForSteadyBedtimes() {
        val baseMillis = 1_700_000_000_000L
        val dayMs = 86_400_000L
        val days =
            (0L..3L).map { idx ->
                val start = baseMillis + idx * dayMs
                val end = start + 7 * 3600_000L
                dayWithSleep(
                    epochDay = 100L + idx,
                    totalSleepSeconds = 7 * 3600,
                    needSeconds = 7 * 3600,
                    startMillis = start,
                    endMillis = end,
                )
            }
        val plan = SleepPlanner.plan(days, todayStrainScore = 20)
        assertEquals(100, plan.consistencyPercent)
        assertEquals(0, plan.bedtimeSpreadMinutes)
    }

    @Test
    fun dailyGuidancePrioritizesIllnessAndCapsAtThreeItems() {
        val sleepPlan =
            SleepPlanSummary(
                baseNeedMinutes = 450,
                sleepDebtMinutes = 90,
                strainAddMinutes = 15,
                tonightNeedMinutes = 510,
                timeInBedMinutes = 560,
                targetWakeMinutesOfDay = 7 * 60,
                recommendedBedtimeMinutesOfDay = 21 * 60 + 40,
                consistencyPercent = 60,
                bedtimeSpreadMinutes = 75,
                goal = SleepGoalMode.PEAK,
            )
        val correlations =
            listOf(
                CorrelationResult(
                    habit = JournalHabit.ALCOHOL,
                    sampleCount = 8,
                    meanWhenLogged = 45.0,
                    meanWhenNotLogged = 62.0,
                ),
            )
        val items =
            DailyGuidanceEngine.evaluate(
                DailyGuidanceInput(
                    recovery = 78,
                    strain21 = 6.0,
                    optimalStrainLow = 14.0,
                    optimalStrainHigh = 18.0,
                    sleepPlan = sleepPlan,
                    nocturnalHr = NocturnalHrSummary(lowestBpm = 52, averageBpm = 58, dipFraction = 0.85, timing = HrDipTiming.LATE),
                    hasIllnessSignal = true,
                    correlations = correlations,
                ),
            )

        assertEquals(3, items.size)
        assertEquals(GuidanceItem.IllnessRest, items[0])
        assertTrue(items[1] is GuidanceItem.StrainTarget)
        assertTrue(items[2] is GuidanceItem.SleepDebtAction)
    }

    @Test
    fun weeklyReviewReturnsNullWhenFewerThanThreeDays() {
        val days = listOf(dayWithSleep(10L, 7 * 3600, 8 * 3600), dayWithSleep(11L, 7 * 3600, 8 * 3600))
        assertNull(WeeklyReviewAnalyzer.analyze(days, emptyMap(), todayEpochDay = 11L))
    }

    @Test
    fun weeklyReviewDetectsSleepDebtFocusAndHrvDelta() {
        val prevWeek =
            (1L..7L).map { d ->
                dayWithSleep(d, totalSleepSeconds = 8 * 3600, needSeconds = 8 * 3600, hrvMs = 60)
            }
        val curWeek =
            (8L..14L).map { d ->
                dayWithSleep(d, totalSleepSeconds = 6 * 3600, needSeconds = 8 * 3600, hrvMs = 70)
            }
        val review = WeeklyReviewAnalyzer.analyze(prevWeek + curWeek, emptyMap(), todayEpochDay = 14L)
        assertNotNull(review)
        assertEquals(7, review!!.daysCount)
        assertEquals(70, review.avgHrvMs)
        assertEquals(10, review.hrvDeltaMs)
        assertEquals(WeeklyFocus.REDUCE_SLEEP_DEBT, review.focus)
    }

    private fun dayWithSleep(
        epochDay: Long,
        totalSleepSeconds: Int,
        needSeconds: Int,
        startMillis: Long? = null,
        endMillis: Long? = null,
        hrvMs: Int? = null,
    ): DayMetrics =
        DayMetrics(
            calendarDate = LocalDate(epochDay),
            sleep =
                SleepNight(
                    calendarDate = LocalDate(epochDay),
                    totalSleepSeconds = totalSleepSeconds,
                    deepSleepSeconds = totalSleepSeconds / 4,
                    remSleepSeconds = totalSleepSeconds / 4,
                    lightSleepSeconds = totalSleepSeconds / 2,
                    awakeSleepSeconds = 1800,
                    sleepNeedSeconds = needSeconds,
                    overallSleepScore = 80,
                    sleepScoreComponents = emptyMap(),
                    averageRespiration = 14.0,
                    averageHeartRate = 55.0,
                    averageSleepStress = 15.0,
                    awakeCount = 1,
                    sleepStartEpochMillis = startMillis,
                    sleepEndEpochMillis = endMillis,
                ),
            hrv =
                hrvMs?.let {
                    HrvNight(
                        calendarDate = LocalDate(epochDay),
                        lastNightAvgMs = it,
                        weeklyAvgMs = it,
                        baselineLowMs = null,
                        baselineBalancedLowMs = null,
                        baselineBalancedUpperMs = null,
                        baselineHighMs = null,
                        status = null,
                    )
                },
            heartRate = null,
            bodyBattery = null,
            workouts = emptyList(),
            heartRateZones = null,
            steps = null,
            averageStress = null,
        )
}
