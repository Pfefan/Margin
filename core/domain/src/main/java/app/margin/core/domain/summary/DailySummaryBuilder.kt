package app.margin.core.domain.summary

import app.margin.core.domain.model.DayMetrics
import app.margin.core.domain.model.JournalDay
import app.margin.core.domain.scoring.Baseline
import app.margin.core.domain.scoring.ScoreConfig
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.roundToInt

data class DailySummary(
    val lines: List<String>,
)

object DailySummaryBuilder {
    fun build(
        day: DayMetrics,
        journal: JournalDay?,
        baseline: Baseline,
        texts: SummaryTexts = SummaryTexts.English,
    ): DailySummary {
        val lines =
            buildList {
                addAll(hrvLines(day, baseline, texts))
                addAll(sleepLines(day, texts))
                addAll(journalLines(journal, texts))
                if (isEmpty()) add(texts.noData)
            }
        return DailySummary(lines)
    }

    private fun hrvLines(
        day: DayMetrics,
        baseline: Baseline,
        texts: SummaryTexts,
    ): List<String> {
        val hrv = day.hrv?.lastNightAvgMs ?: return emptyList()
        val baselineMean = baseline.hrvLogMean ?: return listOf(texts.hrvBuilding(hrv))
        val baselineMs = exp(baselineMean)
        val percentVsBaseline = ((hrv - baselineMs) / baselineMs * ScoreConfig.PERCENT_SCALE).roundToInt()
        return when {
            percentVsBaseline <= -ScoreConfig.HRV_NOTABLE_CHANGE_PERCENT -> listOf(texts.hrvBelow(abs(percentVsBaseline)))
            percentVsBaseline >= ScoreConfig.HRV_NOTABLE_CHANGE_PERCENT -> listOf(texts.hrvAbove(percentVsBaseline))
            else -> listOf(texts.hrvClose)
        }
    }

    private fun sleepLines(
        day: DayMetrics,
        texts: SummaryTexts,
    ): List<String> {
        val sleep = day.sleep ?: return emptyList()
        val total = sleep.totalSleepSeconds ?: return emptyList()
        val need = sleep.sleepNeedSeconds
        val hours = total / ScoreConfig.SECONDS_PER_HOUR
        return when {
            need != null && total < need - ScoreConfig.SLEEP_NEED_TOLERANCE_SECONDS -> {
                listOf(texts.sleptShort(hours, (need - total) / ScoreConfig.SECONDS_PER_HOUR))
            }

            need != null && total > need + ScoreConfig.SLEEP_NEED_TOLERANCE_SECONDS -> {
                listOf(texts.sleptLong(hours))
            }

            else -> {
                listOf(texts.sleptClose(hours))
            }
        }
    }

    private fun journalLines(
        journal: JournalDay?,
        texts: SummaryTexts,
    ): List<String> {
        val logged =
            journal
                ?.entries
                ?.filterValues { it.logged }
                ?.keys
                .orEmpty()
        if (logged.isEmpty()) return emptyList()
        return listOf(texts.logged(logged.toList()))
    }
}
