package app.margin.core.domain.scoring

import app.margin.core.domain.model.DayMetrics
import app.margin.core.domain.model.Score
import app.margin.core.domain.model.ScoreState
import kotlin.math.ln

object RecoveryScorer {
    fun score(
        day: DayMetrics,
        baseline: Baseline,
    ): Score {
        earlyState(day, baseline)?.let { return it }

        val contributions = contributions(day, baseline)
        if (contributions.isEmpty()) return Score.NoData
        val totalWeight = contributions.sumOf { it.weight }
        if (totalWeight < ScoreConfig.RECOVERY_MIN_WEIGHT_COVERAGE) return Score.PartialDay
        val weighted = contributions.sumOf { it.score * it.weight } / totalWeight
        return Score(ScoreState.SCORED, roundScore(weighted))
    }

    fun contributions(
        day: DayMetrics,
        baseline: Baseline,
    ): List<Contribution> =
        listOfNotNull(
            hrvContribution(day, baseline),
            restingHrContribution(day, baseline),
            sleepDurationContribution(day, baseline),
            sleepCompositionContribution(day, baseline),
            sleepRespirationContribution(day, baseline),
            bodyBatteryContribution(day),
        )

    fun hasNightInputs(day: DayMetrics): Boolean =
        day.hrv?.lastNightAvgMs != null ||
            (day.sleep?.totalSleepSeconds != null && day.heartRate?.restingHeartRate != null)

    data class Contribution(
        val name: String,
        val score: Double,
        val weight: Double,
    )

    private fun earlyState(
        day: DayMetrics,
        baseline: Baseline,
    ): Score? =
        when {
            !day.hasAnySignal -> Score.NoData
            !hasNightInputs(day) -> Score.PartialDay
            baseline.isCalibrating -> Score.Calibrating
            else -> null
        }

    private fun hrvContribution(
        day: DayMetrics,
        baseline: Baseline,
    ): Contribution? {
        val hrv = day.hrv?.lastNightAvgMs ?: return null
        val baselineMean = baseline.hrvLogMean ?: return null
        if (hrv <= 0) return null
        val z = (ln(hrv.toDouble()) - baselineMean) / ScoreConfig.hrvStdDev(baseline.nightCount)
        return Contribution("hrv", zeroCenteredPercent(z), ScoreConfig.RECOVERY_WEIGHT_HRV)
    }

    private fun restingHrContribution(
        day: DayMetrics,
        baseline: Baseline,
    ): Contribution? {
        val resting = day.heartRate?.restingHeartRate ?: return null
        val baselineMean = baseline.restingHrMean ?: return null
        val delta = resting - baselineMean
        return Contribution(
            "resting_hr",
            zeroCenteredPercent(-delta / ScoreConfig.rhrStdDev(baseline.nightCount)),
            ScoreConfig.RECOVERY_WEIGHT_RESTING_HR,
        )
    }

    private fun sleepDurationContribution(
        day: DayMetrics,
        baseline: Baseline,
    ): Contribution? {
        val sleep = day.sleep ?: return null
        val actual = sleep.totalSleepSeconds?.toDouble()
        val need = sleep.sleepNeedSeconds?.toDouble() ?: baseline.sleepDurationMean
        if (baseline.nightCount < ScoreConfig.RECOVERY_Z_MIN_PRIOR_DAYS) return null
        if (actual == null || need == null || need <= 0.0) return null
        val delta = actual - need
        val z =
            (delta / ScoreConfig.SLEEP_DURATION_STD_DEV_FLOOR_SECONDS).coerceIn(
                -ScoreConfig.RECOVERY_Z_CLIP,
                ScoreConfig.RECOVERY_Z_CLIP,
            )
        return Contribution("sleep_duration", zeroCenteredPercent(z), ScoreConfig.RECOVERY_WEIGHT_SLEEP_DURATION)
    }

    private fun sleepCompositionContribution(
        day: DayMetrics,
        baseline: Baseline,
    ): Contribution? {
        val sleep = day.sleep ?: return null
        val total = sleep.totalSleepSeconds?.toDouble()
        val deep = sleep.deepSleepSeconds?.toDouble()
        val rem = sleep.remSleepSeconds?.toDouble()
        if (baseline.nightCount < ScoreConfig.RECOVERY_Z_MIN_PRIOR_DAYS) return null
        if (total == null || total <= 0.0) return null
        if (deep == null || rem == null) return null
        val share = (deep + rem) / total
        val reference = baseline.deepRemShareMean ?: ScoreConfig.SLEEP_DEEP_REM_TARGET_SHARE
        val delta = share - reference
        val z =
            (delta / ScoreConfig.SLEEP_COMPOSITION_STD_DEV_FLOOR).coerceIn(
                -ScoreConfig.RECOVERY_Z_CLIP,
                ScoreConfig.RECOVERY_Z_CLIP,
            )
        return Contribution("sleep_composition", zeroCenteredPercent(z), ScoreConfig.RECOVERY_WEIGHT_SLEEP_COMPOSITION)
    }

    private fun sleepRespirationContribution(
        day: DayMetrics,
        baseline: Baseline,
    ): Contribution? {
        if (baseline.nightCount < ScoreConfig.RECOVERY_Z_MIN_PRIOR_DAYS) return null
        val respiration = day.sleep?.averageRespiration ?: return null
        val baselineMean = baseline.sleepRespirationMean ?: return null
        if (baselineMean <= 0) return null
        val delta = respiration - baselineMean
        val z =
            (delta / ScoreConfig.SLEEP_RESPIRATION_STD_DEV_FLOOR_BREATHS).coerceIn(
                -ScoreConfig.RECOVERY_Z_CLIP,
                ScoreConfig.RECOVERY_Z_CLIP,
            )
        return Contribution("sleep_respiration", zeroCenteredPercent(-z), ScoreConfig.RECOVERY_WEIGHT_SLEEP_RESPIRATION)
    }

    private fun bodyBatteryContribution(day: DayMetrics): Contribution? {
        val atWake = day.bodyBattery?.levelAtWake ?: return null
        return Contribution("body_battery_at_wake", atWake.toDouble(), ScoreConfig.RECOVERY_WEIGHT_BODY_BATTERY)
    }

    private fun zeroCenteredPercent(z: Double): Double =
        ScoreConfig.SCORE_MIDPOINT +
            ScoreConfig.SCORE_MIDPOINT *
            (z / ScoreConfig.RECOVERY_ZSCORE_FULL_SCALE).coerceIn(-1.0, 1.0)
}
