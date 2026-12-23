package app.margin.core.domain.scoring

import app.margin.core.domain.model.ActivityWorkout
import app.margin.core.domain.model.DayMetrics
import app.margin.core.domain.model.HeartRateZones
import app.margin.core.domain.model.Score
import app.margin.core.domain.model.ScoreState
import kotlin.math.exp
import kotlin.math.ln

object StrainScorer {
    fun score(
        day: DayMetrics,
        zones: HeartRateZones?,
        allowPartial: Boolean = false,
    ): Score {
        if (!day.hasAnySignal) return Score.NoData
        if (!allowPartial && PartialDayDetector.isPartial(day)) return Score.PartialDay

        val load = trimpLoad(day, zones) ?: return Score.NoData
        return Score(ScoreState.SCORED, roundScore(strainPercentFromTrimp(load)))
    }

    fun strainPercentFromTrimp(load: Double): Double {
        if (load <= 0.0) return 0.0
        val scaled =
            ScoreConfig.STRAIN_LOG_SCORE_CEILING *
                ln(1.0 + load / ScoreConfig.STRAIN_LOG_SCALE) /
                ln(1.0 + ScoreConfig.STRAIN_LOG_REFERENCE_LOAD / ScoreConfig.STRAIN_LOG_SCALE)
        return scaled.coerceIn(0.0, ScoreConfig.STRAIN_LOG_SCORE_CEILING)
    }

    fun trimpLoad(
        day: DayMetrics,
        zones: HeartRateZones?,
    ): Double? {
        val hr = day.heartRate ?: return null
        if (hr.samples.isEmpty()) return hr.precomputedTrimpLoad
        val resting = hr.restingHeartRate ?: zones?.restingHeartRate ?: return null
        val maxHr = zones?.maxHeartRate ?: return null
        return trimpLoadFromBpm(hr.samples.asSequence().map { it.beatsPerMinute }, resting, maxHr)
    }

    fun trimpLoadFromBpm(
        beatsPerMinute: Sequence<Int>,
        restingHeartRate: Int,
        maxHeartRate: Int,
    ): Double? {
        val reserve = (maxHeartRate - restingHeartRate).toDouble()
        if (reserve <= 0.0) return null
        var hasSamples = false
        var load = 0.0
        beatsPerMinute.forEach { bpm ->
            hasSamples = true
            val hrr = ((bpm - restingHeartRate) / reserve).coerceIn(0.0, 1.0)
            load += hrr * exp(ScoreConfig.STRAIN_TRIMP_EXPONENT * hrr) * ScoreConfig.STRAIN_SAMPLE_INTERVAL_MINUTES
        }
        return if (hasSamples) load else null
    }

    fun scoredWorkouts(workouts: List<ActivityWorkout>): List<ActivityWorkout> =
        workouts.filter { workout ->
            val duration = workout.elapsedDurationSeconds ?: workout.durationSeconds
            duration != null && duration >= ScoreConfig.STRAIN_MIN_WORKOUT_SECONDS
        }

    fun zoneSecondsWithinDuration(workout: ActivityWorkout): Boolean {
        val duration = workout.elapsedDurationSeconds ?: workout.durationSeconds ?: return false
        val zoneSum = workout.secondsInZone.sum().toDouble()
        return zoneSum <= duration
    }
}
