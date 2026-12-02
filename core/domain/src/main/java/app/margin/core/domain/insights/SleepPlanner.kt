package app.margin.core.domain.insights

import app.margin.core.domain.model.DayMetrics
import kotlin.math.abs
import kotlin.math.roundToInt

private const val PEAK_MULTIPLIER = 1.0
private const val PERFORM_MULTIPLIER = 0.85
private const val GET_BY_MULTIPLIER = 0.70

enum class SleepGoalMode(
    val multiplier: Double,
) {
    PEAK(PEAK_MULTIPLIER),
    PERFORM(PERFORM_MULTIPLIER),
    GET_BY(GET_BY_MULTIPLIER),
}

data class SleepPlanSummary(
    val baseNeedMinutes: Int,
    val sleepDebtMinutes: Int,
    val strainAddMinutes: Int,
    val tonightNeedMinutes: Int,
    val timeInBedMinutes: Int,
    val targetWakeMinutesOfDay: Int,
    val recommendedBedtimeMinutesOfDay: Int,
    val consistencyPercent: Int?,
    val bedtimeSpreadMinutes: Int?,
    val goal: SleepGoalMode,
)

object SleepPlanner {
    fun plan(
        historyUpToDay: List<DayMetrics>,
        todayStrainScore: Int?,
        goal: SleepGoalMode = SleepGoalMode.PERFORM,
        targetWakeMinutesOfDay: Int = DEFAULT_WAKE_MINUTES,
        zoneOffsetSeconds: Int = 0,
    ): SleepPlanSummary {
        val recentNights = historyUpToDay.mapNotNull { it.sleep }.filter { (it.totalSleepSeconds ?: 0) > 0 }
        val baseNeedSeconds = resolveBaseNeedSeconds(recentNights)
        val baseNeedMinutes = (baseNeedSeconds / SECONDS_PER_MINUTE).roundToInt()

        val rollingDebtMinutes = computeRollingDebtMinutes(recentNights, baseNeedSeconds)
        val debtPayoffMinutes = (rollingDebtMinutes * DEBT_PAYOFF_FRACTION).roundToInt().coerceAtMost(MAX_DEBT_PAYOFF_MINUTES)
        val strainAddMinutes = computeStrainAddMinutes(todayStrainScore)

        val rawNeed = (baseNeedMinutes + debtPayoffMinutes + strainAddMinutes) * goal.multiplier
        val tonightNeedMinutes = rawNeed.roundToInt().coerceIn(MIN_SLEEP_NEED_MINUTES, MAX_SLEEP_NEED_MINUTES)
        val efficiency = resolveEfficiency(recentNights)
        val timeInBedMinutes = (tonightNeedMinutes / efficiency).roundToInt()
        val bedtimeMinutes = Math.floorMod(targetWakeMinutesOfDay - timeInBedMinutes, MINUTES_PER_DAY)

        val (consistencyPercent, spreadMinutes) = computeConsistency(recentNights, zoneOffsetSeconds)

        return SleepPlanSummary(
            baseNeedMinutes = baseNeedMinutes,
            sleepDebtMinutes = rollingDebtMinutes,
            strainAddMinutes = strainAddMinutes,
            tonightNeedMinutes = tonightNeedMinutes,
            timeInBedMinutes = timeInBedMinutes,
            targetWakeMinutesOfDay = targetWakeMinutesOfDay,
            recommendedBedtimeMinutesOfDay = bedtimeMinutes,
            consistencyPercent = consistencyPercent,
            bedtimeSpreadMinutes = spreadMinutes,
            goal = goal,
        )
    }

    private fun resolveBaseNeedSeconds(nights: List<app.margin.core.domain.model.SleepNight>): Double {
        val explicitNeeds = nights.takeLast(NEED_BASELINE_NIGHTS).mapNotNull { it.sleepNeedSeconds }.filter { it > 0 }
        if (explicitNeeds.isNotEmpty()) return explicitNeeds.average()
        val recentDurations = nights.takeLast(NEED_BASELINE_NIGHTS).mapNotNull { it.totalSleepSeconds }.filter { it > 0 }
        if (recentDurations.size >= MIN_DURATION_BASELINE_NIGHTS) {
            return recentDurations.average().coerceIn(MIN_BASE_NEED_SECONDS, MAX_BASE_NEED_SECONDS)
        }
        return DEFAULT_SLEEP_NEED_SECONDS
    }

    private fun computeRollingDebtMinutes(
        nights: List<app.margin.core.domain.model.SleepNight>,
        baseNeedSeconds: Double,
    ): Int {
        val window = nights.takeLast(DEBT_WINDOW_NIGHTS)
        if (window.isEmpty()) return 0
        val debtSeconds =
            window.sumOf { night ->
                val need = night.sleepNeedSeconds?.toDouble() ?: baseNeedSeconds
                val actual = (night.totalSleepSeconds ?: 0).toDouble()
                (need - actual).coerceAtLeast(-MAX_SURPLUS_CREDIT_SECONDS)
            }
        return (debtSeconds / SECONDS_PER_MINUTE).roundToInt().coerceIn(0, MAX_ROLLING_DEBT_MINUTES)
    }

    private fun computeStrainAddMinutes(strainScore: Int?): Int {
        if (strainScore == null || strainScore <= STRAIN_ADD_THRESHOLD) return 0
        val fraction = (strainScore - STRAIN_ADD_THRESHOLD) / (MAX_STRAIN_SCORE - STRAIN_ADD_THRESHOLD)
        return (fraction.coerceIn(0.0, 1.0) * MAX_STRAIN_ADD_MINUTES).roundToInt()
    }

    private fun resolveEfficiency(nights: List<app.margin.core.domain.model.SleepNight>): Double {
        val efficiencies =
            nights.takeLast(NEED_BASELINE_NIGHTS).mapNotNull { night ->
                val asleep = night.totalSleepSeconds ?: return@mapNotNull null
                val awake = night.awakeSleepSeconds ?: return@mapNotNull null
                val inBed = asleep + awake
                if (inBed <= 0) null else asleep.toDouble() / inBed.toDouble()
            }
        if (efficiencies.isEmpty()) return DEFAULT_EFFICIENCY
        return efficiencies.average().coerceIn(MIN_EFFICIENCY, MAX_EFFICIENCY)
    }

    private fun computeConsistency(
        nights: List<app.margin.core.domain.model.SleepNight>,
        zoneOffsetSeconds: Int,
    ): Pair<Int?, Int?> {
        val timed =
            nights
                .takeLast(CONSISTENCY_WINDOW_NIGHTS)
                .mapNotNull { night ->
                    val start = night.sleepStartEpochMillis ?: return@mapNotNull null
                    val end = night.sleepEndEpochMillis ?: return@mapNotNull null
                    bedtimeSignedMinutes(start, zoneOffsetSeconds) to localMinutesOfDay(end, zoneOffsetSeconds)
                }
        if (timed.size < MIN_CONSISTENCY_NIGHTS) return null to null

        val bedtimes = timed.map { it.first }
        val wakes = timed.map { it.second }
        val bedSpread = (bedtimes.max() - bedtimes.min())
        val bedDev = meanAbsoluteDeviation(bedtimes)
        val wakeDev = meanAbsoluteDeviation(wakes)
        val combinedDev = (bedDev + wakeDev) / 2.0
        val score = ((1.0 - combinedDev / MAX_DEVIATION_MINUTES).coerceIn(0.0, 1.0) * PERCENT_SCALE).roundToInt()
        return score to bedSpread
    }

    private fun localMinutesOfDay(
        epochMillis: Long,
        zoneOffsetSeconds: Int,
    ): Int {
        val localSeconds = (epochMillis / MILLIS_PER_SECOND) + zoneOffsetSeconds
        return Math.floorMod(localSeconds, SECONDS_PER_DAY).toInt() / SECONDS_PER_MINUTE_INT
    }

    private fun bedtimeSignedMinutes(
        epochMillis: Long,
        zoneOffsetSeconds: Int,
    ): Int {
        val mins = localMinutesOfDay(epochMillis, zoneOffsetSeconds)
        return if (mins >= NOON_MINUTES) mins - MINUTES_PER_DAY else mins
    }

    private fun meanAbsoluteDeviation(values: List<Int>): Double {
        val mean = values.average()
        return values.map { abs(it - mean) }.average()
    }

    private const val DEFAULT_WAKE_MINUTES = 7 * 60
    private const val DEFAULT_SLEEP_NEED_SECONDS = 7.5 * 3600.0
    private const val MIN_BASE_NEED_SECONDS = 6.5 * 3600.0
    private const val MAX_BASE_NEED_SECONDS = 9.0 * 3600.0
    private const val MIN_DURATION_BASELINE_NIGHTS = 4
    private const val NEED_BASELINE_NIGHTS = 14
    private const val DEBT_WINDOW_NIGHTS = 4
    private const val MAX_SURPLUS_CREDIT_SECONDS = 30.0 * 60.0
    private const val MAX_ROLLING_DEBT_MINUTES = 180
    private const val DEBT_PAYOFF_FRACTION = 0.5
    private const val MAX_DEBT_PAYOFF_MINUTES = 90
    private const val STRAIN_ADD_THRESHOLD = 40.0
    private const val MAX_STRAIN_SCORE = 100.0
    private const val MAX_STRAIN_ADD_MINUTES = 45.0
    private const val MIN_SLEEP_NEED_MINUTES = 330
    private const val MAX_SLEEP_NEED_MINUTES = 630
    private const val DEFAULT_EFFICIENCY = 0.90
    private const val MIN_EFFICIENCY = 0.82
    private const val MAX_EFFICIENCY = 0.96
    private const val CONSISTENCY_WINDOW_NIGHTS = 4
    private const val MIN_CONSISTENCY_NIGHTS = 2
    private const val MAX_DEVIATION_MINUTES = 90.0
    private const val PERCENT_SCALE = 100.0
    private const val SECONDS_PER_MINUTE = 60.0
    private const val SECONDS_PER_MINUTE_INT = 60
    private const val MILLIS_PER_SECOND = 1000L
    private const val SECONDS_PER_DAY = 86_400L
    private const val MINUTES_PER_DAY = 1440
    private const val NOON_MINUTES = 720
}
