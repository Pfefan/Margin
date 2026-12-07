package app.margin.core.data.test

import app.margin.core.domain.insights.BodyBatteryDrainAnalyzer
import app.margin.core.domain.insights.DailyGuidanceEngine
import app.margin.core.domain.insights.DailyGuidanceInput
import app.margin.core.domain.insights.DayWindow
import app.margin.core.domain.insights.HrDipTiming
import app.margin.core.domain.insights.NocturnalHrAnalyzer
import app.margin.core.domain.insights.SleepPlanner
import app.margin.core.domain.insights.WeeklyReviewAnalyzer
import app.margin.core.domain.model.DayMetrics
import app.margin.core.domain.model.HeartRateZones
import app.margin.core.domain.model.LocalDate
import app.margin.core.domain.scoring.BaselineBuilder
import app.margin.core.domain.scoring.RecoveryScorer
import app.margin.core.domain.scoring.StrainScorer
import app.margin.core.domain.summary.SummaryTexts
import app.margin.core.domain.summary.TrendAlert
import app.margin.core.domain.summary.TrendAlerts
import kotlin.math.ln
import kotlin.math.roundToInt
import org.junit.jupiter.api.Assertions.assertTrue

internal object PrivateDumpReplayChecks {
    private const val MAX_STRAIN_21 = 21.0
    private const val SCALE_100 = 100.0
    private const val SECONDS_PER_MINUTE = 60
    private const val RECOVERY_HIGH = 67
    private const val RECOVERY_MED = 34
    private const val OPT_HIGH_LOW = 14.0
    private const val OPT_HIGH_HIGH = 18.0
    private const val OPT_MED_LOW = 10.0
    private const val OPT_MED_HIGH = 14.0
    private const val OPT_LOW_LOW = 4.0
    private const val OPT_LOW_HIGH = 9.0
    private const val MIN_NEED_MINUTES = 330
    private const val MAX_NEED_MINUTES = 630
    private const val MINUTES_PER_DAY = 1440
    private const val MAX_GUIDANCE_ITEMS = 3

    fun strain21Lines(
        days: List<Pair<Long, DayMetrics>>,
        zones: HeartRateZones?,
    ): List<String> {
        if (days.isEmpty() || zones == null) return emptyList()
        val all = mutableListOf<Double>()
        val workoutDays = mutableListOf<Double>()
        val restDays = mutableListOf<Double>()
        days.forEach { (_, day) ->
            val score = StrainScorer.score(day, zones).value ?: return@forEach
            val s21 = (score / SCALE_100) * MAX_STRAIN_21
            all.add(s21)
            if (day.workouts.isNotEmpty()) workoutDays.add(s21) else restDays.add(s21)
        }
        if (all.isEmpty()) return emptyList()
        val sorted = all.sorted()
        val workoutAvg = workoutDays.takeIf { it.isNotEmpty() }?.average()?.let { "%.1f".format(it) } ?: "-"
        val restAvg = restDays.takeIf { it.isNotEmpty() }?.average()?.let { "%.1f".format(it) } ?: "-"
        return listOf(
            "strain21 (0-21) min=${"%.1f".format(sorted.first())} median=${"%.1f".format(sorted[sorted.size / 2])}" +
                " max=${"%.1f".format(sorted.last())} (workout_avg=$workoutAvg vs rest_avg=$restAvg)",
        )
    }

    fun sleepPlannerLines(
        days: List<Pair<Long, DayMetrics>>,
        zones: HeartRateZones?,
    ): List<String> {
        val allDays = days.map { it.second }
        val perfs = mutableListOf<Int>()
        val debts = mutableListOf<Int>()
        val needs = mutableListOf<Int>()
        val consistencies = mutableListOf<Int>()
        days.forEachIndexed { idx, (_, day) ->
            val strain = StrainScorer.score(day, zones).value
            val plan = SleepPlanner.plan(allDays.take(idx + 1), strain)
            debts.add(plan.sleepDebtMinutes)
            needs.add(plan.tonightNeedMinutes)
            plan.consistencyPercent?.let { consistencies.add(it) }
            val sleepTotal = day.sleep?.totalSleepSeconds
            val sleepNeed = day.sleep?.sleepNeedSeconds ?: (plan.baseNeedMinutes * SECONDS_PER_MINUTE)
            if (sleepTotal != null && sleepNeed > 0) {
                perfs.add(((sleepTotal.toDouble() / sleepNeed) * SCALE_100).roundToInt().coerceIn(0, SCALE_100.toInt()))
            }
        }
        return listOf(
            formatIntStats("sleep_performance_pct", perfs),
            formatIntStats("sleep_debt_4d_min", debts),
            formatIntStats("tonight_need_min", needs),
            formatIntStats("sleep_consistency_pct", consistencies),
        )
    }

    fun derivedSignalLines(days: List<Pair<Long, DayMetrics>>): List<String> {
        var early = 0
        var mid = 0
        var late = 0
        var morning = 0
        var afternoon = 0
        var evening = 0
        days.forEachIndexed { idx, (_, day) ->
            val prev = if (idx > 0) days[idx - 1].second else null
            NocturnalHrAnalyzer.analyze(day, prev)?.let {
                when (it.timing) {
                    HrDipTiming.EARLY -> early++
                    HrDipTiming.MID -> mid++
                    HrDipTiming.LATE -> late++
                }
            }
            BodyBatteryDrainAnalyzer.analyze(day.bodyBattery)?.let {
                when (it.peakWindow) {
                    DayWindow.MORNING -> morning++
                    DayWindow.AFTERNOON -> afternoon++
                    DayWindow.EVENING -> evening++
                }
            }
        }
        val hrTotal = early + mid + late
        val bbTotal = morning + afternoon + evening
        return listOf(
            "nocturnal_hr_dip: n=$hrTotal/${days.size} (early=$early, mid=$mid, late=$late)",
            "bb_drain_peak: n=$bbTotal/${days.size} (morning=$morning, afternoon=$afternoon, evening=$evening)",
        )
    }

    fun coachingAndWeeklyLines(
        days: List<Pair<Long, DayMetrics>>,
        zones: HeartRateZones?,
    ): List<String> {
        val allDays = days.map { it.second }
        val history = allDays.map { it to null }
        val kindCounts = mutableMapOf<String, Int>()
        var scoredDays = 0
        var totalItems = 0
        days.forEachIndexed { idx, (epochDay, day) ->
            val baseline = BaselineBuilder.build(history, LocalDate(epochDay))
            val recovery = RecoveryScorer.score(day, baseline).value ?: return@forEachIndexed
            scoredDays++
            val strain = StrainScorer.score(day, zones).value
            val strain21 = strain?.let { (it / SCALE_100) * MAX_STRAIN_21 }
            val (optLow, optHigh) = optimalStrain(recovery)
            val prev = if (idx > 0) days[idx - 1].second else null
            val upTo = allDays.take(idx + 1)
            val alerts = TrendAlerts.compute(upTo.map { it.calendarDate to it }, zones, SummaryTexts.English, baseline)
            val items =
                DailyGuidanceEngine.evaluate(
                    DailyGuidanceInput(
                        recovery = recovery,
                        strain21 = strain21,
                        optimalStrainLow = optLow,
                        optimalStrainHigh = optHigh,
                        sleepPlan = SleepPlanner.plan(upTo, strain),
                        nocturnalHr = NocturnalHrAnalyzer.analyze(day, prev),
                        hasIllnessSignal = alerts.any { it.kind == TrendAlert.Kind.ILLNESS_SIGNAL },
                    ),
                )
            totalItems += items.size
            items.forEach { item -> kindCounts.merge(item::class.simpleName ?: "Unknown", 1, Int::plus) }
        }
        val avgItems = if (scoredDays > 0) "%.1f".format(totalItems.toDouble() / scoredDays) else "-"
        val kindsText = kindCounts.entries.sortedByDescending { it.value }.joinToString(", ") { "${it.key}=${it.value}" }
        val latestEpoch = days.maxOfOrNull { it.first } ?: return listOf("guidance: none")
        return listOf(
            "daily_guidance: scored_days=$scoredDays avg_items=$avgItems ($kindsText)",
            weeklyReviewLine(allDays, latestEpoch),
        )
    }

    private fun weeklyReviewLine(
        allDays: List<DayMetrics>,
        latestEpoch: Long,
    ): String {
        val review = WeeklyReviewAnalyzer.analyze(allDays, emptyMap(), latestEpoch) ?: return "weekly_review: not enough days"
        val s21 = review.avgStrain21?.let { "%.1f".format(it) } ?: "-"
        return "weekly_review: days=${review.daysCount} zones=${review.greenDays}G/${review.yellowDays}Y/${review.redDays}R" +
            " avg_rec=${review.avgRecovery ?: "-"} avg_strain21=$s21 debt_min=${review.sleepDebtMinutes}" +
            " consistency=${review.sleepConsistencyPercent ?: "-"}% focus=${review.focus}"
    }

    fun assertAll(
        days: List<Pair<Long, DayMetrics>>,
        zones: HeartRateZones?,
    ) {
        assertHrvDirection(days)
        assertStrain21Plausibility(days, zones)
        assertSleepPlannerBounds(days, zones)
        assertGuidanceAndWeeklyBounds(days, zones)
    }

    private fun assertHrvDirection(days: List<Pair<Long, DayMetrics>>) {
        val history = days.map { it.second to null }
        val withBaseline =
            days.mapNotNull { (_, day) ->
                val baseline = BaselineBuilder.build(history, day.calendarDate)
                val hrv = day.hrv?.lastNightAvgMs?.takeIf { it > 0 } ?: return@mapNotNull null
                val mean = baseline.hrvLogMean ?: return@mapNotNull null
                day to (ln(hrv.toDouble()) to mean)
            }
        val above = withBaseline.filter { it.second.first > it.second.second }.map { it.first }
        val below = withBaseline.filter { it.second.first < it.second.second }.map { it.first }
        if (above.isEmpty() || below.isEmpty()) return
        val aboveAvg =
            above
                .mapNotNull { day ->
                    val b = BaselineBuilder.build(history, day.calendarDate)
                    RecoveryScorer.contributions(day, b).firstOrNull { it.name == "hrv" }?.score
                }.average()
        val belowAvg =
            below
                .mapNotNull { day ->
                    val b = BaselineBuilder.build(history, day.calendarDate)
                    RecoveryScorer.contributions(day, b).firstOrNull { it.name == "hrv" }?.score
                }.average()
        assertTrue(aboveAvg >= belowAvg, "HRV above baseline should contribute >= below (above=$aboveAvg, below=$belowAvg)")
    }

    private fun assertStrain21Plausibility(
        days: List<Pair<Long, DayMetrics>>,
        zones: HeartRateZones?,
    ) {
        if (zones == null) return
        val workoutStrains = mutableListOf<Double>()
        val restStrains = mutableListOf<Double>()
        days.forEach { (_, day) ->
            val score = StrainScorer.score(day, zones).value ?: return@forEach
            val s21 = (score / SCALE_100) * MAX_STRAIN_21
            assertTrue(s21 in 0.0..MAX_STRAIN_21, "strain21 $s21 out of 0..21")
            if (day.workouts.isNotEmpty()) workoutStrains.add(s21) else restStrains.add(s21)
        }
        if (workoutStrains.isNotEmpty() && restStrains.isNotEmpty()) {
            assertTrue(
                workoutStrains.average() >= restStrains.average(),
                "workout days (${workoutStrains.average()}) should average >= rest days (${restStrains.average()})",
            )
        }
    }

    private fun assertSleepPlannerBounds(
        days: List<Pair<Long, DayMetrics>>,
        zones: HeartRateZones?,
    ) {
        val allDays = days.map { it.second }
        days.forEachIndexed { idx, (_, day) ->
            val plan = SleepPlanner.plan(allDays.take(idx + 1), StrainScorer.score(day, zones).value)
            assertTrue(plan.tonightNeedMinutes in MIN_NEED_MINUTES..MAX_NEED_MINUTES, "need out of bounds: ${plan.tonightNeedMinutes}")
            assertTrue(plan.recommendedBedtimeMinutesOfDay in 0 until MINUTES_PER_DAY, "bedtime out of bounds")
            plan.consistencyPercent?.let { assertTrue(it in 0..SCALE_100.toInt(), "consistency out of bounds: $it") }
        }
    }

    private fun assertGuidanceAndWeeklyBounds(
        days: List<Pair<Long, DayMetrics>>,
        zones: HeartRateZones?,
    ) {
        val allDays = days.map { it.second }
        val history = allDays.map { it to null }
        days.forEachIndexed { idx, (epochDay, day) ->
            val baseline = BaselineBuilder.build(history, LocalDate(epochDay))
            val recovery = RecoveryScorer.score(day, baseline).value ?: return@forEachIndexed
            val strain = StrainScorer.score(day, zones).value
            val (optLow, optHigh) = optimalStrain(recovery)
            val items =
                DailyGuidanceEngine.evaluate(
                    DailyGuidanceInput(
                        recovery = recovery,
                        strain21 = strain?.let { (it / SCALE_100) * MAX_STRAIN_21 },
                        optimalStrainLow = optLow,
                        optimalStrainHigh = optHigh,
                        sleepPlan = SleepPlanner.plan(allDays.take(idx + 1), strain),
                        nocturnalHr = NocturnalHrAnalyzer.analyze(day, if (idx > 0) days[idx - 1].second else null),
                        hasIllnessSignal = false,
                    ),
                )
            assertTrue(items.size in 1..MAX_GUIDANCE_ITEMS, "expected 1..3 guidance items, got ${items.size}")
        }
    }

    private fun optimalStrain(recovery: Int): Pair<Double, Double> =
        when {
            recovery >= RECOVERY_HIGH -> OPT_HIGH_LOW to OPT_HIGH_HIGH
            recovery >= RECOVERY_MED -> OPT_MED_LOW to OPT_MED_HIGH
            else -> OPT_LOW_LOW to OPT_LOW_HIGH
        }

    private fun formatIntStats(
        name: String,
        values: List<Int>,
    ): String {
        if (values.isEmpty()) return "$name: n=0"
        val sorted = values.sorted()
        return "$name: n=${sorted.size} min=${sorted.first()} median=${sorted[sorted.size / 2]} max=${sorted.last()}"
    }
}
