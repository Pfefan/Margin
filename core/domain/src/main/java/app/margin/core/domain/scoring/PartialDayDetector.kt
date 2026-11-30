package app.margin.core.domain.scoring

import app.margin.core.domain.model.DayMetrics
import kotlin.math.roundToInt

object PartialDayDetector {
    fun isPartial(day: DayMetrics): Boolean {
        // An empty curve means "no samples stored", not "a nearly empty day": night inputs are checked separately.
        val heartRateSampleCount =
            day.heartRate
                ?.samples
                ?.size
                ?.takeIf { it > 0 }
        if (heartRateSampleCount != null) {
            return heartRateSampleCount <
                ScoreConfig.FULL_DAY_HR_SAMPLES * ScoreConfig.PARTIAL_DAY_HR_SAMPLE_RATIO
        }
        val batteryValues = day.bodyBattery?.series?.size ?: 0
        return batteryValues > 0 &&
            batteryValues < (ScoreConfig.FULL_DAY_BB_VALUES * ScoreConfig.PARTIAL_DAY_HR_SAMPLE_RATIO).toInt()
    }
}

internal fun roundScore(raw: Double): Int = raw.coerceIn(ScoreConfig.SCORE_FLOOR, ScoreConfig.SCORE_CEILING).roundToInt()
