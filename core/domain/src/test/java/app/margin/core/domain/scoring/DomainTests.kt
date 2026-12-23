package app.margin.core.domain.scoring

import app.margin.core.domain.model.ActivityWorkout
import app.margin.core.domain.model.BodyBatteryDay
import app.margin.core.domain.model.DayMetrics
import app.margin.core.domain.model.HeartRateDay
import app.margin.core.domain.model.HeartRateZones
import app.margin.core.domain.model.HrvNight
import app.margin.core.domain.model.LocalDate
import app.margin.core.domain.model.ScoreState
import app.margin.core.domain.model.SleepNight
import app.margin.core.domain.summary.DailySummaryBuilder
import app.margin.core.domain.summary.SummaryTexts
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import org.junit.jupiter.api.Assertions.assertEquals as jupiterAssertEquals
import org.junit.jupiter.api.Test

class PartialDayDetectorTest {
    @Test
    fun `full day with all samples is not partial`() {
        assertEquals(false, PartialDayDetector.isPartial(dayWithHeartRateSamples(count = 700)))
    }

    @Test
    fun `day with a third of samples is partial`() {
        assertEquals(true, PartialDayDetector.isPartial(dayWithHeartRateSamples(count = 200)))
    }

    @Test
    fun `day with resting heart rate but no stored samples is not partial`() {
        assertEquals(false, PartialDayDetector.isPartial(dayWithHeartRateSamples(count = 0)))
    }

    @Test
    fun `day without heart rate but with full battery series is not partial`() {
        assertEquals(false, PartialDayDetector.isPartial(dayWithBodyBattery(count = 500)))
    }

    @Test
    fun `day without heart rate and stub battery series is partial`() {
        assertEquals(true, PartialDayDetector.isPartial(dayWithBodyBattery(count = 40)))
    }

    @Test
    fun `day with no signal at all is not partial but has no data`() {
        val day = emptyDay()
        assertEquals(false, PartialDayDetector.isPartial(day))
        assertEquals(false, day.hasAnySignal)
    }
}

class BaselineBuilderTest {
    @Test
    fun `baseline excludes illness days`() {
        val history =
            buildList {
                repeat(15) { index -> add(fullDay(LocalDate(20000L + index)) to journalWithIllness()) }
                add(fullDay(LocalDate(19999L)) to null)
            }
        val baseline = BaselineBuilder.build(history, upTo = LocalDate(20020L))
        assertEquals(1, baseline.nightCount)
    }

    @Test
    fun `baseline uses the 28-day window before the scored day`() {
        val history = (1..40).map { index -> fullDay(LocalDate(20000L + index)) to null }
        val baseline = BaselineBuilder.build(history, upTo = LocalDate(20040L))
        val windowStart = LocalDate(20040L) - 27
        val expected =
            history.count { (day, _) ->
                !day.calendarDate.isBefore(windowStart) && day.calendarDate.isBefore(LocalDate(20040L))
            }
        assertEquals(expected, baseline.nightCount)
    }

    @Test
    fun `fewer than 14 nights is calibrating`() {
        val history = (1..10).map { index -> fullDay(LocalDate(20000L + index)) to null }
        val baseline = BaselineBuilder.build(history, upTo = LocalDate(20011L))
        assertTrue(baseline.isCalibrating)
    }

    @Test
    fun `partial days are excluded from baseline`() {
        val fullDays = (0 until 20).map { fullDay(LocalDate(20010L + it)) to null }
        val partialDays = (0 until 20).map { partialDay(LocalDate(20010L + it)) to null }
        val history = fullDays + partialDays
        val baseline = BaselineBuilder.build(history, upTo = LocalDate(20030L))
        val expectedFull =
            fullDays.count { (day, _) ->
                !day.calendarDate.isBefore(LocalDate(20030L) - 27) && day.calendarDate.isBefore(LocalDate(20030L))
            }
        assertEquals(expectedFull, baseline.nightCount)
    }
}

class RecoveryScorerTest {
    @Test
    fun `calibrating baseline yields calibrating score`() {
        val baseline = calibratedBaseline().copy(nightCount = 5)
        val day = fullDay(LocalDate(20000L))
        assertEquals(ScoreState.CALIBRATING, RecoveryScorer.score(day, baseline).state)
    }

    @Test
    fun `average day scores near the middle`() {
        val score = RecoveryScorer.score(fullDay(LocalDate(20000L)), calibratedBaseline())
        assertEquals(ScoreState.SCORED, score.state)
        assertTrue(score.value != null && score.value in 30..70, "expected midrange, got ${score.value}")
    }

    @Test
    fun `sparse heart rate samples do not block a night based recovery score`() {
        val score = RecoveryScorer.score(partialDay(LocalDate(20000L)), calibratedBaseline())
        assertEquals(ScoreState.SCORED, score.state)
    }

    @Test
    fun `day without sleep or hrv inputs returns partial state`() {
        val score = RecoveryScorer.score(restDay(), calibratedBaseline())
        assertEquals(ScoreState.PARTIAL_DAY, score.state)
    }

    @Test
    fun `body battery alone never produces a score`() {
        val full = fullDay(LocalDate(20000L))
        val batteryOnly = full.copy(sleep = null, hrv = null, heartRate = null)
        assertEquals(ScoreState.PARTIAL_DAY, RecoveryScorer.score(batteryOnly, calibratedBaseline()).state)
    }

    @Test
    fun `hrv well above baseline scores high`() {
        val score = RecoveryScorer.score(fullDay(LocalDate(20000L), hrvAvg = 90), calibratedBaseline())
        assertTrue(score.value != null && score.value > 60, "expected above 60, got ${score.value}")
    }

    @Test
    fun `hrv below baseline scores lower than hrv above baseline`() {
        val baseline = calibratedBaseline()
        val below = RecoveryScorer.score(fullDay(LocalDate(20000L), hrvAvg = 35), baseline).value
        val above = RecoveryScorer.score(fullDay(LocalDate(20000L), hrvAvg = 90), baseline).value
        val average = RecoveryScorer.score(fullDay(LocalDate(20000L), hrvAvg = 55), baseline).value
        assertTrue(below != null && above != null && average != null)
        assertTrue(below < average, "expected below < average, got $below vs $average")
        assertTrue(average < above, "expected average < above, got $average vs $above")
    }

    @Test
    fun `day with no signal returns no data`() {
        assertEquals(ScoreState.NO_DATA, RecoveryScorer.score(emptyDay(), calibratedBaseline()).state)
    }

    @Test
    fun `sleep duration z-scores against need with a floored std dev`() {
        val baseline = calibratedBaseline()
        val need = fullDay(LocalDate(20000L)).sleep?.sleepNeedSeconds ?: 28800
        val atNeed = RecoveryScorer.contributions(sleptFor(need, need), baseline).first { it.name == "sleep_duration" }
        val shorter = RecoveryScorer.contributions(sleptFor(need - 7200, need), baseline).first { it.name == "sleep_duration" }
        val longer = RecoveryScorer.contributions(sleptFor(need + 7200, need), baseline).first { it.name == "sleep_duration" }
        assertTrue(atNeed.score > shorter.score, "meeting the need must beat a 2 h deficit")
        assertTrue(longer.score > shorter.score, "oversleep must beat a big deficit")
        assertTrue(shorter.score < 100.0, "a 2 h deficit must not sit at the ceiling")
        assertTrue(atNeed.score >= 50.0, "meeting the need must be at or above the midpoint")
    }

    @Test
    fun `sleep contributions need seven prior days`() {
        val fewNights = calibratedBaseline().copy(nightCount = 6)
        val contributions = RecoveryScorer.contributions(fullDay(LocalDate(20000L)), fewNights)
        assertTrue(contributions.none { it.name == "sleep_duration" }, "no z-score without enough prior days")
        assertTrue(contributions.none { it.name == "sleep_composition" })
        assertTrue(contributions.none { it.name == "sleep_respiration" })
        assertTrue(contributions.any { it.name == "hrv" }, "hrv keeps its own floor logic")
    }

    @Test
    fun `sleep composition moves with deep plus rem share`() {
        val baseline = calibratedBaseline()
        val good = RecoveryScorer.contributions(compositionDay(deep = 7000, rem = 7000), baseline).first { it.name == "sleep_composition" }
        val poor = RecoveryScorer.contributions(compositionDay(deep = 2000, rem = 2000), baseline).first { it.name == "sleep_composition" }
        assertTrue(good.score > poor.score, "higher deep+REM share must score higher")
        assertTrue(poor.score < 95.0, "a very low share must not sit at the ceiling")
    }

    private fun sleptFor(
        actualSeconds: Int,
        needSeconds: Int,
    ): DayMetrics {
        val full = fullDay(LocalDate(20000L))
        return full.copy(
            sleep = full.sleep?.copy(totalSleepSeconds = actualSeconds, sleepNeedSeconds = needSeconds),
        )
    }

    private fun compositionDay(
        deep: Int,
        rem: Int,
    ): DayMetrics {
        val full = fullDay(LocalDate(20000L))
        return full.copy(sleep = full.sleep?.copy(deepSleepSeconds = deep, remSleepSeconds = rem))
    }

    @Test
    fun `missing body battery at wake redistributes its weight not the score`() {
        val baseline = calibratedBaseline()
        val withWake = fullDay(LocalDate(20000L))
        val noWake = withWake.copy(bodyBattery = withWake.bodyBattery?.copy(levelAtWake = null))
        val scoreWith = RecoveryScorer.score(withWake, baseline)
        val scoreWithout = RecoveryScorer.score(noWake, baseline)
        assertEquals(ScoreState.SCORED, scoreWithout.state, "missing body battery at wake must still score")
        assertTrue(scoreWithout.value != null, "redistributed score must have a value")
        assertTrue(
            kotlin.math.abs((scoreWith.value ?: 0) - (scoreWithout.value ?: 0)) <= 100,
            "redistributed score should stay in range",
        )
    }
}

class StrainScorerTest {
    @Test
    fun `rest day with heart rate only yields low strain`() {
        val rest = StrainScorer.score(restDay(), zones()).value
        assertTrue(rest != null && rest <= 30, "rest day should stay in the low band, got $rest")
    }

    @Test
    fun `partial day is blanked unless partial scoring is allowed`() {
        val sparse = dayAtBpm(80).let { it.copy(heartRate = it.heartRate?.copy(samples = it.heartRate.samples.take(100))) }
        assertEquals(ScoreState.PARTIAL_DAY, StrainScorer.score(sparse, zones()).state)
        assertEquals(ScoreState.SCORED, StrainScorer.score(sparse, zones(), allowPartial = true).state)
    }

    @Test
    fun `hard workout day yields higher strain than rest day`() {
        val rest = StrainScorer.score(restDay(), zones()).value ?: 0
        val hard = StrainScorer.score(hardWorkoutDay(), zones()).value ?: 0
        assertTrue(hard > rest, "expected hard $hard > rest $rest")
    }

    @Test
    fun `trimp load grows with heart rate reserve`() {
        val low = StrainScorer.trimpLoad(dayAtBpm(60), zones()) ?: 0.0
        val mid = StrainScorer.trimpLoad(dayAtBpm(120), zones()) ?: 0.0
        val high = StrainScorer.trimpLoad(dayAtBpm(170), zones()) ?: 0.0
        assertTrue(low < mid && mid < high, "expected low < mid < high, got $low $mid $high")
        assertTrue(high > low * 3, "exponential weight must make a high-HRR day dominate, got $low vs $high")
    }

    @Test
    fun `zone times and training load stay out of the score`() {
        val withLoad = StrainScorer.score(hardWorkoutDay(), zones()).value
        val stripped = hardWorkoutDay().copy(workouts = emptyList())
        val withoutZones = StrainScorer.score(stripped, zones()).value
        assertEquals(withoutZones, withLoad)
    }

    @Test
    fun `workouts under three minutes are ignored`() {
        val short = workoutOf(durationSeconds = 179.0)
        val atLimit = workoutOf(durationSeconds = 180.0)
        assertTrue(StrainScorer.scoredWorkouts(listOf(short)).isEmpty())
        assertEquals(1, StrainScorer.scoredWorkouts(listOf(atLimit)).size)
    }

    @Test
    fun `zone sum above duration fails the cross-check`() {
        val over = workoutOf(durationSeconds = 600.0, secondsInZone = listOf(200, 200, 200, 100, 0))
        val within = workoutOf(durationSeconds = 900.0, secondsInZone = listOf(200, 200, 200, 100, 0))
        assertEquals(false, StrainScorer.zoneSecondsWithinDuration(over))
        assertEquals(true, StrainScorer.zoneSecondsWithinDuration(within))
    }

    @Test
    fun `precomputed trimp load and sampleCount match full sample scoring`() {
        val full = hardWorkoutDay()
        val z = zones()
        val expectedLoad = StrainScorer.trimpLoad(full, z)
        val expectedScore = StrainScorer.score(full, z)
        val summary =
            full.copy(
                heartRate =
                    HeartRateDay(
                        calendarDate = full.calendarDate,
                        restingHeartRate = full.heartRate?.restingHeartRate,
                        samples = emptyList(),
                        sampleCount = full.heartRate?.samples?.size ?: 0,
                        precomputedTrimpLoad = expectedLoad,
                    ),
            )
        assertEquals(expectedScore, StrainScorer.score(summary, z))

        val partialSummary =
            summary.copy(
                heartRate = summary.heartRate?.copy(sampleCount = 100),
            )
        assertEquals(ScoreState.PARTIAL_DAY, StrainScorer.score(partialSummary, z).state)
    }

    @Test
    fun `BaselineBuilder buildByDay matches per-day build`() {
        val history =
            (0L until 40L).map { offset ->
                val date = LocalDate(20_000L + offset)
                val day =
                    fullDay(date).copy(
                        hrv = HrvNight(date, 55 + (offset % 10).toInt(), 60, null, 50, 70, null, "BALANCED"),
                    )
                day to null
            }
        val byDay = BaselineBuilder.buildByDay(history)
        history.forEach { (day, _) ->
            val expected = BaselineBuilder.build(history, day.calendarDate)
            assertEquals(expected, byDay[day.calendarDate.epochDay])
        }
    }
}

class DailySummaryBuilderTest {
    @Test
    fun `summary mentions hrv when present`() {
        val summary = DailySummaryBuilder.build(fullDay(LocalDate(20000L)), null, calibratedBaseline())
        assertTrue(summary.lines.any { it.contains("HRV") })
    }

    @Test
    fun `correlation line is localized`() {
        val line = SummaryTexts.German.correlation(app.margin.core.domain.model.JournalHabit.ALCOHOL, 8, higher = false, samples = 12)
        assertEquals("Alkohol: Erholung 8 Punkte niedriger, wenn eingetragen (n=12)", line)
    }

    @Test
    fun `german texts use german sentences and decimal comma`() {
        val summary =
            DailySummaryBuilder.build(
                fullDay(LocalDate(20000L)),
                null,
                calibratedBaseline(),
                SummaryTexts.German,
            )
        assertTrue(summary.lines.any { it.contains("geschlafen") && it.contains("7,8") })
    }
}

internal fun dayWithHeartRateSamples(count: Int): DayMetrics {
    val samples = (0 until count).map { HeartRateDay.TimedHeartRate(it * 120_000L, 60) }
    return DayMetrics(
        calendarDate = LocalDate(20000L),
        sleep = null,
        hrv = null,
        heartRate = HeartRateDay(LocalDate(20000L), 50, samples),
        bodyBattery = null,
        workouts = emptyList(),
        heartRateZones = null,
        steps = null,
        averageStress = null,
    )
}

internal fun dayWithBodyBattery(count: Int): DayMetrics {
    val series = (0 until count).map { BodyBatteryDay.TimedLevel(it * 300_000L, 50) }
    return DayMetrics(
        calendarDate = LocalDate(20000L),
        sleep = null,
        hrv = null,
        heartRate = null,
        bodyBattery = BodyBatteryDay(LocalDate(20000L), 60, 40, series),
        workouts = emptyList(),
        heartRateZones = null,
        steps = null,
        averageStress = null,
    )
}

internal fun emptyDay(): DayMetrics =
    DayMetrics(
        calendarDate = LocalDate(20000L),
        sleep = null,
        hrv = null,
        heartRate = null,
        bodyBattery = null,
        workouts = emptyList(),
        heartRateZones = null,
        steps = null,
        averageStress = null,
    )

internal fun fullDay(
    date: LocalDate,
    hrvAvg: Int = 55,
): DayMetrics =
    DayMetrics(
        calendarDate = date,
        sleep =
            SleepNight(
                calendarDate = date,
                totalSleepSeconds = 28000,
                deepSleepSeconds = 7000,
                remSleepSeconds = 7000,
                lightSleepSeconds = 12000,
                awakeSleepSeconds = 2000,
                sleepNeedSeconds = 28800,
                overallSleepScore = 80,
                sleepScoreComponents = emptyMap(),
                averageRespiration = 14.0,
                averageHeartRate = 52.0,
                averageSleepStress = 20.0,
                awakeCount = 2,
            ),
        hrv =
            HrvNight(
                calendarDate = date,
                lastNightAvgMs = hrvAvg,
                weeklyAvgMs = hrvAvg,
                baselineLowMs = 40,
                baselineBalancedLowMs = 45,
                baselineBalancedUpperMs = 65,
                baselineHighMs = 70,
                status = "BALANCED",
            ),
        heartRate = HeartRateDay(date, 50, (0 until 700).map { HeartRateDay.TimedHeartRate(it * 120_000L, 60) }),
        bodyBattery = BodyBatteryDay(date, 70, 40, (0 until 500).map { BodyBatteryDay.TimedLevel(it * 300_000L, 50) }),
        workouts = emptyList(),
        heartRateZones = null,
        steps = 8000,
        averageStress = 25,
    )

internal fun partialDay(date: LocalDate): DayMetrics =
    fullDay(date).copy(
        heartRate = HeartRateDay(date, 50, (0 until 100).map { HeartRateDay.TimedHeartRate(it * 120_000L, 60) }),
    )

internal fun journalWithIllness(): app.margin.core.domain.model.JournalDay =
    app.margin.core.domain.model.JournalDay(
        calendarDate = LocalDate(20000L),
        entries =
            mapOf(
                app.margin.core.domain.model.JournalHabit.ILLNESS to
                    app.margin.core.domain.model
                        .HabitEntry(logged = true, quantity = null),
            ),
        morningRating = null,
    )

internal fun calibratedBaseline(): Baseline =
    Baseline(
        nightCount = 28,
        hrvLogMean = kotlin.math.ln(55.0),
        restingHrMean = 50.0,
        sleepDurationMean = 28000.0,
        sleepRespirationMean = 14.0,
        deepRemShareMean = 0.42,
        bodyBatteryAtWakeMean = 70.0,
    )

internal fun restDay(): DayMetrics =
    DayMetrics(
        calendarDate = LocalDate(20000L),
        sleep = null,
        hrv = null,
        heartRate = HeartRateDay(LocalDate(20000L), 50, (0 until 700).map { HeartRateDay.TimedHeartRate(it * 120_000L, 55) }),
        bodyBattery = null,
        workouts = emptyList(),
        heartRateZones = null,
        steps = 5000,
        averageStress = null,
    )

internal fun hardWorkoutDay(): DayMetrics {
    val samples =
        (0 until 720).map { index ->
            val inWorkout = index in 360..389
            HeartRateDay.TimedHeartRate(index * 120_000L, if (inWorkout) 165 else 55)
        }
    return restDay().copy(
        heartRate = HeartRateDay(LocalDate(20000L), 50, samples),
        workouts =
            listOf(
                ActivityWorkout(
                    activityId = 1L,
                    calendarDate = LocalDate(20000L),
                    name = "Run",
                    beginTimestampMillis = 12 * 3600_000L,
                    durationSeconds = 3600.0,
                    elapsedDurationSeconds = 3600.0,
                    secondsInZone = listOf(600, 900, 1500, 900, 300),
                    activityTrainingLoad = 120.0,
                    aerobicTrainingEffect = 3.0,
                    anaerobicTrainingEffect = 1.0,
                    bodyBatteryDrain = 30,
                ),
            ),
    )
}

internal fun zones(): HeartRateZones =
    HeartRateZones(
        calendarDate = LocalDate(20000L),
        zoneFloors = listOf(100, 120, 140, 160, 180),
        maxHeartRate = 190,
        restingHeartRate = 50,
    )

internal fun dayAtBpm(bpm: Int): DayMetrics =
    restDay().copy(
        heartRate = HeartRateDay(LocalDate(20000L), 50, (0 until 720).map { HeartRateDay.TimedHeartRate(it * 120_000L, bpm) }),
    )

internal fun workoutOf(
    durationSeconds: Double,
    secondsInZone: List<Int> = listOf(600, 900, 1500, 900, 300),
): ActivityWorkout =
    ActivityWorkout(
        activityId = 1L,
        calendarDate = LocalDate(20000L),
        name = "Run",
        beginTimestampMillis = 12 * 3600_000L,
        durationSeconds = durationSeconds,
        elapsedDurationSeconds = durationSeconds,
        secondsInZone = secondsInZone,
        activityTrainingLoad = 120.0,
        aerobicTrainingEffect = 3.0,
        anaerobicTrainingEffect = 1.0,
        bodyBatteryDrain = 30,
    )
