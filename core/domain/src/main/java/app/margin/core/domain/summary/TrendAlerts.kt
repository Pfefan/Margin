package app.margin.core.domain.summary

import app.margin.core.domain.model.DayMetrics
import app.margin.core.domain.model.HeartRateZones
import app.margin.core.domain.model.LocalDate
import app.margin.core.domain.scoring.ScoreConfig
import app.margin.core.domain.scoring.StrainScorer
import kotlin.math.abs
import kotlin.math.roundToInt

data class TrendAlert(
    val kind: Kind,
    val message: String,
) {
    enum class Kind {
        SLEEP_DEBT,
        FALLING_HRV,
        HARD_DAYS,
    }
}

object TrendAlerts {
    private const val RECENT_DAYS = 7
    private const val SLEEP_DEBT_SECONDS_THRESHOLD = 3600
    private const val HARD_DAY_STRAIN = 60
    private const val HARD_STREAK = 3
    private const val HRV_FALL_PERCENT = 10
    private const val HRV_TREND_WINDOW = 3

    fun compute(
        days: List<Pair<LocalDate, DayMetrics>>,
        zones: HeartRateZones?,
        texts: SummaryTexts = SummaryTexts.English,
    ): List<TrendAlert> {
        if (days.isEmpty()) return emptyList()
        val alerts = mutableListOf<TrendAlert?>()
        alerts.add(sleepDebtAlert(days, texts))
        alerts.add(fallingHrvAlert(days, texts))
        alerts.add(hardDaysAlert(days, zones, texts))
        return alerts.filterNotNull()
    }

    private fun sleepDebtAlert(
        days: List<Pair<LocalDate, DayMetrics>>,
        texts: SummaryTexts,
    ): TrendAlert? {
        val recent = days.takeLast(RECENT_DAYS)
        val debt =
            recent.sumOf { (_, day) ->
                val total = day.sleep?.totalSleepSeconds ?: return@sumOf 0
                val need = day.sleep?.sleepNeedSeconds ?: return@sumOf 0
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
