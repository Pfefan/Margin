package app.margin.core.domain.insights

import app.margin.core.domain.model.DayMetrics
import app.margin.core.domain.model.JournalDay
import app.margin.core.domain.scoring.BaselineBuilder
import app.margin.core.domain.scoring.RecoveryScorer
import app.margin.core.domain.scoring.StrainScorer
import kotlin.math.roundToInt

enum class WeeklyFocus {
    REDUCE_SLEEP_DEBT,
    STABILIZE_BEDTIME,
    EASE_LOAD,
    BUILD_LOAD,
    MAINTAIN_MOMENTUM,
}

data class WeeklyReviewSummary(
    val daysCount: Int,
    val avgRecovery: Int?,
    val recoveryDelta: Int?,
    val avgStrain21: Double?,
    val strainDelta21: Double?,
    val avgSleepHours: Double?,
    val sleepDeltaMinutes: Int?,
    val avgHrvMs: Int?,
    val hrvDeltaMs: Int?,
    val sleepConsistencyPercent: Int?,
    val sleepDebtMinutes: Int,
    val greenDays: Int,
    val yellowDays: Int,
    val redDays: Int,
    val focus: WeeklyFocus,
)

data class PrecomputedDailyScores(
    val recoveryByEpochDay: Map<Long, Int> = emptyMap(),
    val strain21ByEpochDay: Map<Long, Double> = emptyMap(),
)

object WeeklyReviewAnalyzer {
    fun analyze(
        days: List<DayMetrics>,
        journals: Map<Long, JournalDay>,
        todayEpochDay: Long,
        zoneOffsetSeconds: Int = 0,
        precomputed: PrecomputedDailyScores? = null,
    ): WeeklyReviewSummary? {
        val currentStart = todayEpochDay - (WEEK_DAYS - 1)
        val previousStart = todayEpochDay - (2 * WEEK_DAYS - 1)
        val currentDays = days.filter { it.calendarDate.epochDay in currentStart..todayEpochDay }
        if (currentDays.size < MIN_WEEK_DAYS) return null

        val previousDays = days.filter { it.calendarDate.epochDay in previousStart until currentStart }
        val pairs = if (precomputed == null) days.map { it to journals[it.calendarDate.epochDay] } else emptyList()
        val zones = if (precomputed == null) days.lastOrNull { it.heartRateZones != null }?.heartRateZones else null

        val cur = summarizeWindow(currentDays, pairs, zones, todayEpochDay, precomputed)
        val prev = summarizeWindow(previousDays, pairs, zones, todayEpochDay, precomputed)
        val sleepPlan = SleepPlanner.plan(currentDays, todayStrainScore = null, zoneOffsetSeconds = zoneOffsetSeconds)

        val focus =
            selectFocus(
                avgRecovery = cur.avgRecovery,
                avgStrain21 = cur.avgStrain21,
                sleepDebtMinutes = sleepPlan.sleepDebtMinutes,
                consistencyPercent = sleepPlan.consistencyPercent,
            )

        return WeeklyReviewSummary(
            daysCount = currentDays.size,
            avgRecovery = cur.avgRecovery,
            recoveryDelta = diffInt(cur.avgRecovery, prev.avgRecovery),
            avgStrain21 = cur.avgStrain21,
            strainDelta21 = diffDouble(cur.avgStrain21, prev.avgStrain21),
            avgSleepHours = cur.avgSleepHours,
            sleepDeltaMinutes = diffSleepMinutes(cur.avgSleepHours, prev.avgSleepHours),
            avgHrvMs = cur.avgHrvMs,
            hrvDeltaMs = diffInt(cur.avgHrvMs, prev.avgHrvMs),
            sleepConsistencyPercent = sleepPlan.consistencyPercent,
            sleepDebtMinutes = sleepPlan.sleepDebtMinutes,
            greenDays = cur.greenDays,
            yellowDays = cur.yellowDays,
            redDays = cur.redDays,
            focus = focus,
        )
    }

    private data class WindowStats(
        val avgRecovery: Int?,
        val avgStrain21: Double?,
        val avgSleepHours: Double?,
        val avgHrvMs: Int?,
        val greenDays: Int,
        val yellowDays: Int,
        val redDays: Int,
    )

    private fun summarizeWindow(
        window: List<DayMetrics>,
        allPairs: List<Pair<DayMetrics, JournalDay?>>,
        zones: app.margin.core.domain.model.HeartRateZones?,
        todayEpochDay: Long,
        precomputed: PrecomputedDailyScores?,
    ): WindowStats {
        val recoveries =
            window.mapNotNull { day ->
                if (precomputed != null) {
                    precomputed.recoveryByEpochDay[day.calendarDate.epochDay]
                } else {
                    val baseline = BaselineBuilder.build(allPairs, day.calendarDate)
                    RecoveryScorer.score(day, baseline).value
                }
            }
        val strains21 =
            window.mapNotNull { day ->
                if (precomputed != null) {
                    precomputed.strain21ByEpochDay[day.calendarDate.epochDay]
                } else {
                    val isToday = day.calendarDate.epochDay == todayEpochDay
                    StrainScorer.score(day, zones, allowPartial = isToday).value?.let { it * MAX_STRAIN_21 / SCALE_100 }
                }
            }
        val sleeps = window.mapNotNull { it.sleep?.totalSleepSeconds?.let { s -> s / SECONDS_PER_HOUR } }
        val hrvs = window.mapNotNull { it.hrv?.lastNightAvgMs?.toDouble() }
        return WindowStats(
            avgRecovery = recoveries.takeIf { it.isNotEmpty() }?.average()?.roundToInt(),
            avgStrain21 = strains21.takeIf { it.isNotEmpty() }?.average(),
            avgSleepHours = sleeps.takeIf { it.isNotEmpty() }?.average(),
            avgHrvMs = hrvs.takeIf { it.isNotEmpty() }?.average()?.roundToInt(),
            greenDays = recoveries.count { it >= GREEN_THRESHOLD },
            yellowDays = recoveries.count { it in YELLOW_THRESHOLD until GREEN_THRESHOLD },
            redDays = recoveries.count { it < YELLOW_THRESHOLD },
        )
    }

    private fun selectFocus(
        avgRecovery: Int?,
        avgStrain21: Double?,
        sleepDebtMinutes: Int,
        consistencyPercent: Int?,
    ): WeeklyFocus =
        when {
            sleepDebtMinutes >= HIGH_DEBT_MINUTES -> {
                WeeklyFocus.REDUCE_SLEEP_DEBT
            }

            consistencyPercent != null && consistencyPercent < LOW_CONSISTENCY -> {
                WeeklyFocus.STABILIZE_BEDTIME
            }

            avgRecovery != null && avgRecovery < LOW_WEEKLY_RECOVERY -> {
                WeeklyFocus.EASE_LOAD
            }

            avgRecovery != null && avgRecovery >= HIGH_WEEKLY_RECOVERY && (avgStrain21 ?: 0.0) < LOW_WEEKLY_STRAIN -> {
                WeeklyFocus.BUILD_LOAD
            }

            else -> {
                WeeklyFocus.MAINTAIN_MOMENTUM
            }
        }

    private fun diffInt(
        current: Int?,
        previous: Int?,
    ): Int? = if (current != null && previous != null) current - previous else null

    private fun diffDouble(
        current: Double?,
        previous: Double?,
    ): Double? = if (current != null && previous != null) current - previous else null

    private fun diffSleepMinutes(
        currentHours: Double?,
        previousHours: Double?,
    ): Int? =
        if (currentHours != null && previousHours != null) {
            ((currentHours - previousHours) * MINUTES_PER_HOUR).roundToInt()
        } else {
            null
        }

    private const val WEEK_DAYS = 7L
    private const val MIN_WEEK_DAYS = 3
    private const val MAX_STRAIN_21 = 21.0
    private const val SCALE_100 = 100.0
    private const val SECONDS_PER_HOUR = 3600.0
    private const val MINUTES_PER_HOUR = 60.0
    private const val GREEN_THRESHOLD = 67
    private const val YELLOW_THRESHOLD = 34
    private const val HIGH_DEBT_MINUTES = 60
    private const val LOW_CONSISTENCY = 70
    private const val LOW_WEEKLY_RECOVERY = 50
    private const val HIGH_WEEKLY_RECOVERY = 70
    private const val LOW_WEEKLY_STRAIN = 10.0
}
