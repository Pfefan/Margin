package app.margin.app.today

import app.margin.core.domain.model.ActivityWorkout
import app.margin.core.domain.model.BodyBatteryDay
import app.margin.core.domain.model.DayMetrics
import app.margin.core.domain.model.HeartRateDay
import app.margin.core.domain.model.HeartRateZones
import app.margin.core.domain.model.LocalDate
import com.google.common.truth.Truth.assertThat
import org.junit.jupiter.api.Test

class IntradaySeriesBuilderTest {
    @Test
    fun `buildEnergy computes body battery and heart rate summaries and downsamples large series`() {
        val date = LocalDate(20_100L)
        val startMs = 1_700_000_000_000L
        val hrSamples =
            (0 until 360).map { idx ->
                HeartRateDay.TimedHeartRate(
                    epochMillis = startMs + idx * 120_000L,
                    beatsPerMinute = if (idx == 180) 150 else 70,
                )
            }
        val bbSeries =
            listOf(
                BodyBatteryDay.TimedLevel(startMs, 92),
                BodyBatteryDay.TimedLevel(startMs + 3_600_000L, 65),
                BodyBatteryDay.TimedLevel(startMs + 7_200_000L, 28),
            )
        val day =
            DayMetrics(
                calendarDate = date,
                sleep = null,
                hrv = null,
                heartRate = HeartRateDay(date, restingHeartRate = 52, samples = hrSamples),
                bodyBattery = BodyBatteryDay(date, levelAtWake = 92, levelAtSleep = 28, series = bbSeries),
                workouts = emptyList(),
                heartRateZones = null,
                steps = 9_500,
                averageStress = 25,
            )

        val energy = IntradaySeriesBuilder.buildEnergy(day)

        assertThat(energy).isNotNull()
        assertThat(energy!!.bbPeak).isEqualTo(92)
        assertThat(energy.bbLow).isEqualTo(28)
        assertThat(energy.hrMax).isEqualTo(150)
        assertThat(energy.restingHrBpm).isEqualTo(52)
        assertThat(energy.heartRate.size).isAtMost(180)
        assertThat(energy.bodyBattery).hasSize(3)
    }

    @Test
    fun `buildWorkouts slices workout HR window and computes avg, max, and activity strain`() {
        val date = LocalDate(20_100L)
        val workoutStart = 1_700_010_000_000L
        val hrSamples =
            listOf(
                HeartRateDay.TimedHeartRate(workoutStart - 3_600_000L, 60),
                HeartRateDay.TimedHeartRate(workoutStart + 60_000L, 140),
                HeartRateDay.TimedHeartRate(workoutStart + 180_000L, 160),
                HeartRateDay.TimedHeartRate(workoutStart + 300_000L, 150),
                HeartRateDay.TimedHeartRate(workoutStart + 7_200_000L, 62),
            )
        val workout =
            ActivityWorkout(
                activityId = 42L,
                calendarDate = date,
                name = "Tempo Run",
                beginTimestampMillis = workoutStart,
                durationSeconds = 600.0,
                elapsedDurationSeconds = 600.0,
                secondsInZone = listOf(60, 120, 240, 180, 0),
                activityTrainingLoad = 85.0,
                aerobicTrainingEffect = 3.4,
                anaerobicTrainingEffect = 1.2,
                bodyBatteryDrain = 14,
            )
        val zones = HeartRateZones(date, listOf(100, 120, 140, 160, 175), maxHeartRate = 190, restingHeartRate = 50)
        val day =
            DayMetrics(
                calendarDate = date,
                sleep = null,
                hrv = null,
                heartRate = HeartRateDay(date, restingHeartRate = 50, samples = hrSamples),
                bodyBattery = null,
                workouts = listOf(workout),
                heartRateZones = zones,
                steps = null,
                averageStress = null,
            )

        val built = IntradaySeriesBuilder.buildWorkouts(day, zones).single()

        assertThat(built.hrSamples).hasSize(3)
        assertThat(built.avgHrBpm).isEqualTo(150)
        assertThat(built.maxHrBpm).isEqualTo(160)
        assertThat(built.activityStrain21).isGreaterThan(0.0)
    }
}
