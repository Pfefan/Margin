package app.margin.app.today

import app.margin.core.design.components.IntradayPoint
import app.margin.core.domain.model.ActivityWorkout
import app.margin.core.domain.model.DayMetrics
import app.margin.core.domain.model.HeartRateZones
import app.margin.core.domain.scoring.StrainScorer
import kotlin.math.roundToInt

internal object IntradaySeriesBuilder {
    fun buildEnergy(day: DayMetrics): IntradayEnergyUi? {
        val rawBb =
            day.bodyBattery
                ?.series
                .orEmpty()
                .sortedBy { it.epochMillis }
                .map { IntradayPoint(it.epochMillis, it.level.toDouble()) }
        val rawHr =
            day.heartRate
                ?.samples
                .orEmpty()
                .filter { it.beatsPerMinute > 0 }
                .sortedBy { it.epochMillis }
                .map { IntradayPoint(it.epochMillis, it.beatsPerMinute.toDouble()) }

        val bbPoints = downsample(rawBb, MAX_INTRADAY_POINTS)
        val hrPoints = downsample(rawHr, MAX_INTRADAY_POINTS)
        if (bbPoints.size < 2 && hrPoints.size < 2) return null

        val bbValues = rawBb.map { it.value.roundToInt() }
        val hrValues = rawHr.map { it.value.roundToInt() }
        return IntradayEnergyUi(
            bodyBattery = bbPoints,
            heartRate = hrPoints,
            restingHrBpm = day.heartRate?.restingHeartRate,
            bbPeak = bbValues.maxOrNull(),
            bbLow = bbValues.minOrNull(),
            hrAvg = hrValues.takeIf { it.isNotEmpty() }?.average()?.roundToInt(),
            hrMax = hrValues.maxOrNull(),
        )
    }

    fun buildWorkouts(
        day: DayMetrics,
        zones: HeartRateZones?,
    ): List<WorkoutSummaryUi> {
        val daySamples =
            day.heartRate
                ?.samples
                .orEmpty()
                .filter { it.beatsPerMinute > 0 }
                .sortedBy { it.epochMillis }
        val restingHr = day.heartRate?.restingHeartRate ?: zones?.restingHeartRate
        val maxHr = zones?.maxHeartRate

        return day.workouts.map { workout ->
            buildSingleWorkout(workout, daySamples, restingHr, maxHr)
        }
    }

    private fun buildSingleWorkout(
        workout: ActivityWorkout,
        daySamples: List<app.margin.core.domain.model.HeartRateDay.TimedHeartRate>,
        restingHr: Int?,
        maxHr: Int?,
    ): WorkoutSummaryUi {
        val seconds = workout.elapsedDurationSeconds ?: workout.durationSeconds ?: 0.0
        val startMs = workout.beginTimestampMillis
        val endMs = startMs + (seconds * MILLIS_PER_SECOND).toLong()
        val sliced =
            if (startMs > 0L && endMs > startMs) {
                daySamples.filter {
                    it.epochMillis in (startMs - WORKOUT_SLICE_PADDING_MS)..(endMs + WORKOUT_SLICE_PADDING_MS)
                }
            } else {
                emptyList()
            }
        val bpmValues = sliced.map { it.beatsPerMinute }
        val activityStrain21 = computeActivityStrain21(bpmValues, restingHr, maxHr)
        val points = downsample(sliced.map { IntradayPoint(it.epochMillis, it.beatsPerMinute.toDouble()) }, MAX_WORKOUT_POINTS)
        return WorkoutSummaryUi(
            name = workout.name,
            durationMinutes = (seconds / SECONDS_PER_MINUTE).roundToInt(),
            trainingLoad = workout.activityTrainingLoad?.roundToInt(),
            aerobicTe = workout.aerobicTrainingEffect,
            anaerobicTe = workout.anaerobicTrainingEffect,
            bodyBatteryDrain = workout.bodyBatteryDrain,
            zoneSeconds = workout.secondsInZone,
            hrSamples = points,
            avgHrBpm = bpmValues.takeIf { it.isNotEmpty() }?.average()?.roundToInt(),
            maxHrBpm = bpmValues.maxOrNull(),
            activityStrain21 = activityStrain21,
        )
    }

    private fun computeActivityStrain21(
        bpmValues: List<Int>,
        restingHr: Int?,
        maxHr: Int?,
    ): Double? {
        if (bpmValues.isEmpty() || restingHr == null || maxHr == null) return null
        if (maxHr <= restingHr) return null
        val load = StrainScorer.trimpLoadFromBpm(bpmValues.asSequence(), restingHr, maxHr) ?: return null
        return (StrainScorer.strainPercentFromTrimp(load) / STRAIN_100) * MAX_STRAIN_21
    }

    private fun downsample(
        points: List<IntradayPoint>,
        maxPoints: Int,
    ): List<IntradayPoint> {
        if (points.size <= maxPoints) return points
        val bucketSize = points.size.toDouble() / maxPoints
        return List(maxPoints) { idx ->
            val from = (idx * bucketSize).toInt().coerceIn(0, points.lastIndex)
            val to = (((idx + 1) * bucketSize).toInt()).coerceIn(from + 1, points.size)
            val slice = points.subList(from, to)
            val avgVal = slice.map { it.value }.average()
            val midTime = slice[slice.size / 2].epochMillis
            IntradayPoint(midTime, avgVal)
        }
    }

    private const val MAX_INTRADAY_POINTS = 180
    private const val MAX_WORKOUT_POINTS = 120
    private const val SECONDS_PER_MINUTE = 60.0
    private const val MILLIS_PER_SECOND = 1000.0
    private const val WORKOUT_SLICE_PADDING_MS = 120_000L
    private const val STRAIN_100 = 100.0
    private const val MAX_STRAIN_21 = 21.0
}
