package app.margin.core.domain.insights

import app.margin.core.domain.model.DayMetrics
import kotlin.math.roundToInt

enum class HrDipTiming {
    EARLY,
    MID,
    LATE,
}

data class NocturnalHrSummary(
    val lowestBpm: Int,
    val averageBpm: Int,
    val dipFraction: Double,
    val timing: HrDipTiming,
)

object NocturnalHrAnalyzer {
    private const val MIN_SAMPLES = 10
    private const val EARLY_DIP_CUTOFF = 0.45
    private const val LATE_DIP_CUTOFF = 0.70

    fun analyze(
        day: DayMetrics,
        previousDay: DayMetrics? = null,
    ): NocturnalHrSummary? {
        val start = day.sleep?.sleepStartEpochMillis ?: return null
        val end = day.sleep.sleepEndEpochMillis ?: return null
        if (end <= start) return null

        val allSamples =
            buildList {
                previousDay?.heartRate?.samples?.let { addAll(it) }
                day.heartRate?.samples?.let { addAll(it) }
            }
        val nocturnal =
            allSamples
                .filter { it.epochMillis in start..end && it.beatsPerMinute > 0 }
                .sortedBy { it.epochMillis }
        if (nocturnal.size < MIN_SAMPLES) return null

        val lowest = nocturnal.minBy { it.beatsPerMinute }
        val duration = (end - start).toDouble()
        val dipFraction = ((lowest.epochMillis - start) / duration).coerceIn(0.0, 1.0)
        val timing =
            when {
                dipFraction < EARLY_DIP_CUTOFF -> HrDipTiming.EARLY
                dipFraction > LATE_DIP_CUTOFF -> HrDipTiming.LATE
                else -> HrDipTiming.MID
            }
        val avgBpm = nocturnal.map { it.beatsPerMinute }.average().roundToInt()
        return NocturnalHrSummary(
            lowestBpm = lowest.beatsPerMinute,
            averageBpm = avgBpm,
            dipFraction = dipFraction,
            timing = timing,
        )
    }
}
