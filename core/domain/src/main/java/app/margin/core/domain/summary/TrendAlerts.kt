package app.margin.core.domain.summary

import app.margin.core.domain.model.DayMetrics
import app.margin.core.domain.model.HeartRateZones
import app.margin.core.domain.model.LocalDate
import app.margin.core.domain.scoring.Baseline
import app.margin.core.domain.scoring.ScoreConfig
import app.margin.core.domain.scoring.StrainScorer
import kotlin.math.abs
import kotlin.math.ln
import kotlin.math.roundToInt

data class TrendAlert(
    val kind: Kind,
    val message: String,
) {
    enum class Kind {
        SLEEP_DEBT,
        FALLING_HRV,
        HARD_DAYS,
        ILLNESS_SIGNAL,
    }
}

object TrendAlerts {
    private const val RECENT_DAYS = 7
    private const val SLEEP_DEBT_SECONDS_THRESHOLD = 3600
    private const val HARD_DAY_STRAIN = 60
    private const val HARD_STREAK = 3
    private const val HRV_FALL_PERCENT = 10
    private const val HRV_TREND_WINDOW = 3
    private const val ILLNESS_Z_THRESHOLD = 1.5
    private const val ILLNESS_MIN_SIGNALS = 2

    fun compute(
        days: List<Pair<LocalDate, DayMetrics>>,
        zones: HeartRateZones?,
        texts: SummaryTexts = SummaryTexts.English,
        baseline: Baseline? = null,
    ): List<TrendAlert> {
        if (days.isEmpty()) return emptyList()
        val alerts = mutableListOf<TrendAlert?>()
        alerts.add(illnessSignalAlert(days.last().second, baseline, texts))
        alerts.add(sleepDebtAlert(days, texts))
        alerts.add(fallingHrvAlert(days, texts))
        alerts.add(hardDaysAlert(days, zones, texts))
        return alerts.filterNotNull()
    }

    private fun illnessSignalAlert(
        latest: DayMetrics,
        baseline: Baseline?,
        texts: SummaryTexts,
    ): TrendAlert? {
        if (baseline == null || baseline.nightCount < ScoreConfig.RECOVERY_Z_MIN_PRIOR_DAYS) return null
        val signals =
            listOf(
                hrvDropped(latest, baseline),
                rhrSpiked(latest, baseline),
                respirationElevated(latest, baseline),
            ).count { it }
        if (signals < ILLNESS_MIN_SIGNALS) return null
        return TrendAlert(TrendAlert.Kind.ILLNESS_SIGNAL, texts.alertIllnessSignal(signals))
    }

    private fun hrvDropped(
        day: DayMetrics,
        baseline: Baseline,
    ): Boolean {
        val hrv = day.hrv?.lastNightAvgMs?.takeIf { it > 0 } ?: return false
        val mean = baseline.hrvLogMean ?: return false
        return (ln(hrv.toDouble()) - mean) / ScoreConfig.hrvStdDev(baseline.nightCount) <= -ILLNESS_Z_THRESHOLD
    }

    private fun rhrSpiked(
        day: DayMetrics,
        baseline: Baseline,
    ): Boolean {
        val rhr = day.heartRate?.restingHeartRate ?: return false
        val mean = baseline.restingHrMean ?: return false
        return (rhr - mean) / ScoreConfig.rhrStdDev(baseline.nightCount) >= ILLNESS_Z_THRESHOLD
    }

    private fun respirationElevated(
        day: DayMetrics,
        baseline: Baseline,
    ): Boolean {
        val resp = day.sleep?.averageRespiration ?: return false
        val mean = baseline.sleepRespirationMean?.takeIf { it > 0.0 } ?: return false
        return (resp - mean) / ScoreConfig.SLEEP_RESPIRATION_STD_DEV_FLOOR_BREATHS >= ILLNESS_Z_THRESHOLD
    }

    private fun sleepDebtAlert(
        days: List<Pair<LocalDate, DayMetrics>>,
        texts: SummaryTexts,
    ): TrendAlert? {
        val recent = days.takeLast(RECENT_DAYS)
        val debt =
            recent.sumOf { (_, day) ->
                val sleep = day.sleep ?: return@sumOf 0
                val total = sleep.totalSleepSeconds ?: return@sumOf 0
                val need = sleep.sleepNeedSeconds ?: return@sumOf 0
                (need - total).coerceAtLeast(0)
            }
        if (debt < SLEEP_DEBT_SECONDS_THRESHOLD) return null
        val hours = (debt / ScoreConfig.SECONDS_PER_HOUR).roundToInt()
        return TrendAlert(TrendAlert.Kind.SLEEP_DEBT, texts.alertSleepDebt(hours))
    }

    private fun fallingHrvAlert(
        days: List<Pair<LocalDate, DayMetrics>>,
        texts: SummaryTexts,
    ): TrendAlert? {
        val hrv = days.takeLast(RECENT_DAYS).mapNotNull { (_, day) -> day.hrv?.lastNightAvgMs }
        if (hrv.size < HRV_TREND_WINDOW) return null
        val recent = hrv.takeLast(HRV_TREND_WINDOW).average()
        val prior = hrv.dropLast(HRV_TREND_WINDOW).takeLast(HRV_TREND_WINDOW)
        if (prior.isEmpty()) return null
        val priorAvg = prior.average()
        val drop = ((priorAvg - recent) / priorAvg * ScoreConfig.PERCENT_SCALE).roundToInt()
        if (drop < HRV_FALL_PERCENT) return null
        return TrendAlert(TrendAlert.Kind.FALLING_HRV, texts.alertFallingHrv(abs(drop)))
    }

    private fun hardDaysAlert(
        days: List<Pair<LocalDate, DayMetrics>>,
        zones: HeartRateZones?,
        texts: SummaryTexts,
    ): TrendAlert? {
        val strains = days.takeLast(RECENT_DAYS).mapNotNull { (_, day) -> StrainScorer.score(day, zones).value }
        if (strains.size < HARD_STREAK) return null
        var streak = 0
        for (score in strains.asReversed()) {
            if (score < HARD_DAY_STRAIN) break
            streak++
        }
        if (streak < HARD_STREAK) return null
        return TrendAlert(TrendAlert.Kind.HARD_DAYS, texts.alertHardDays(streak))
    }
}
