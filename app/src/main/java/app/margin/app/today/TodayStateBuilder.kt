package app.margin.app.today

import app.margin.core.domain.insights.BodyBatteryDrainAnalyzer
import app.margin.core.domain.insights.DailyGuidanceEngine
import app.margin.core.domain.insights.DailyGuidanceInput
import app.margin.core.domain.insights.NocturnalHrAnalyzer
import app.margin.core.domain.insights.SleepGoalMode
import app.margin.core.domain.insights.SleepPlanner
import app.margin.core.domain.journal.JournalCorrelations
import app.margin.core.domain.model.DayMetrics
import app.margin.core.domain.model.JournalDay
import app.margin.core.domain.model.LocalDate
import app.margin.core.domain.model.Score
import app.margin.core.domain.model.ScoreState
import app.margin.core.domain.scoring.Baseline
import app.margin.core.domain.scoring.BaselineBuilder
import app.margin.core.domain.scoring.RecoveryScorer
import app.margin.core.domain.scoring.StrainScorer
import app.margin.core.domain.summary.DailySummaryBuilder
import app.margin.core.domain.summary.SummaryTexts
import app.margin.core.domain.summary.TrendAlert
import app.margin.core.domain.summary.TrendAlerts
import kotlin.math.exp
import kotlin.math.roundToInt

internal data class TodayBuildOptions(
    val sleepGoal: SleepGoalMode = SleepGoalMode.PERFORM,
    val targetWakeMinutes: Int = DEFAULT_WAKE_MINUTES,
    val zoneOffsetSeconds: Int = 0,
    val correlations: List<app.margin.core.domain.journal.CorrelationResult> = emptyList(),
) {
    companion object {
        private const val DEFAULT_WAKE_MINUTES = 7 * 60
    }
}

internal object TodayStateBuilder {
    const val HISTORY_DAYS = 365L
    private const val CANDIDATE_DAYS = 10
    private const val RECENT_TREND_DAYS = 7
    private const val SECONDS_PER_MINUTE = 60.0
    private const val SECONDS_PER_HOUR = 3600.0
    private const val MAX_DRIVER_SCORE = 100.0
    private const val MAX_STRAIN_21 = 21.0
    private const val STRAIN_100 = 100.0
    private const val RECOVERY_HIGH_CUTOFF = 67
    private const val RECOVERY_MED_CUTOFF = 34
    private const val OPTIMAL_HIGH_LOW = 14.0
    private const val OPTIMAL_HIGH_HIGH = 18.0
    private const val OPTIMAL_MED_LOW = 10.0
    private const val OPTIMAL_MED_HIGH = 14.0
    private const val OPTIMAL_LOW_LOW = 4.0
    private const val OPTIMAL_LOW_HIGH = 9.0
    private const val PERCENT_SCALE = 100.0

    private class Selection(
        val day: DayMetrics,
        val baseline: Baseline,
        val recovery: Score,
    )

    fun calendarScores(
        days: List<DayMetrics>,
        journals: Map<Long, JournalDay>,
    ): Map<Long, Int> {
        val usable = days.filter { it.hasAnySignal }
        val history = usable.map { it to journals[it.calendarDate.epochDay] }
        return usable
            .mapNotNull { day ->
                val baseline = BaselineBuilder.build(history, day.calendarDate)
                val score = RecoveryScorer.score(day, baseline).value ?: return@mapNotNull null
                day.calendarDate.epochDay to score
            }.toMap()
    }

    @Suppress("LongParameterList")
    fun build(
        today: LocalDate,
        days: List<DayMetrics>,
        journals: Map<Long, JournalDay>,
        texts: SummaryTexts = SummaryTexts.English,
        selected: LocalDate = today,
        precomputedCalendar: Map<Long, Int>? = null,
        options: TodayBuildOptions = TodayBuildOptions(),
    ): TodayUiState {
        val usable = days.filter { it.hasAnySignal && !it.calendarDate.isAfter(today) }
        val calendar = precomputedCalendar ?: calendarScores(usable, journals)
        if (selected != today) return buildPastDay(selected, usable, journals, texts, calendar, options)
        if (usable.isEmpty()) return TodayUiState(emptyDay = true, calendarRecoveryByDay = calendar)
        val history = usable.map { it to journals[it.calendarDate.epochDay] }
        val todayRow = usable.firstOrNull { it.calendarDate == today }
        val candidates = usable.takeLast(CANDIDATE_DAYS).asReversed()
        val shown =
            candidates
                .asSequence()
                .map { select(it, history) }
                .firstOrNull { it.recovery.state == ScoreState.SCORED }
                ?: select(todayRow ?: candidates.first(), history)
        val todayBaseline = BaselineBuilder.build(history, today)
        val todayScored = shown.day.calendarDate == today && shown.recovery.state == ScoreState.SCORED
        val zones = usable.lastOrNull { it.heartRateZones != null }?.heartRateZones
        val strain = StrainScorer.score(shown.day, zones, allowPartial = shown.day.calendarDate == today)
        val prevDay = usable.firstOrNull { it.calendarDate.epochDay == shown.day.calendarDate.epochDay - 1L }
        return assembleUiState(
            shown = shown,
            strain = strain,
            prevDay = prevDay,
            usable = usable,
            zones = zones,
            journal = journals[shown.day.calendarDate.epochDay],
            texts = texts,
            calendar = calendar,
            options = options,
            calibrating = !todayScored && todayBaseline.isCalibrating,
            fallback = shown.day.calendarDate != today,
            nightsAvailable = todayBaseline.nightCount,
            missing = if (todayScored) emptyList() else missingInputs(todayRow),
        )
    }

    @Suppress("LongParameterList")
    private fun buildPastDay(
        selected: LocalDate,
        usable: List<DayMetrics>,
        journals: Map<Long, JournalDay>,
        texts: SummaryTexts,
        calendar: Map<Long, Int>,
        options: TodayBuildOptions,
    ): TodayUiState {
        val upTo = usable.filter { !it.calendarDate.isAfter(selected) }
        val day = upTo.firstOrNull { it.calendarDate == selected } ?: return TodayUiState(emptyDay = true, calendarRecoveryByDay = calendar)
        val prevDay = upTo.firstOrNull { it.calendarDate.epochDay == selected.epochDay - 1L }
        val shown = select(day, upTo.map { it to journals[it.calendarDate.epochDay] })
        val zones = upTo.lastOrNull { it.heartRateZones != null }?.heartRateZones
        val strain = StrainScorer.score(day, zones)
        return assembleUiState(
            shown = shown,
            strain = strain,
            prevDay = prevDay,
            usable = upTo,
            zones = zones,
            journal = journals[selected.epochDay],
            texts = texts,
            calendar = calendar,
            options = options,
            calibrating = shown.recovery.state == ScoreState.CALIBRATING,
            fallback = false,
            nightsAvailable = shown.baseline.nightCount,
            missing = if (shown.recovery.state == ScoreState.SCORED) emptyList() else missingInputs(day),
        )
    }

    @Suppress("LongParameterList")
    private fun assembleUiState(
        shown: Selection,
        strain: Score,
        prevDay: DayMetrics?,
        usable: List<DayMetrics>,
        zones: app.margin.core.domain.model.HeartRateZones?,
        journal: JournalDay?,
        texts: SummaryTexts,
        calendar: Map<Long, Int>,
        options: TodayBuildOptions,
        calibrating: Boolean,
        fallback: Boolean,
        nightsAvailable: Int,
        missing: List<MissingInput>,
    ): TodayUiState {
        val day = shown.day
        val sleepTotal = day.sleep?.totalSleepSeconds
        val (optLow, optHigh) = optimalStrainForRecovery(shown.recovery.value)
        val strain21 = strain.value?.let { (it / STRAIN_100) * MAX_STRAIN_21 }
        val alerts = TrendAlerts.compute(usable.map { it.calendarDate to it }, zones, texts, shown.baseline)
        val nocturnalHr = NocturnalHrAnalyzer.analyze(day, prevDay)
        val (sleepPlan, guidance) =
            planAndGuidance(
                shown = shown,
                usable = usable,
                strainScore = strain.value,
                strain21 = strain21,
                optimal = optLow to optHigh,
                nocturnalHr = nocturnalHr,
                hasIllnessSignal = alerts.any { it.kind == TrendAlert.Kind.ILLNESS_SIGNAL },
                options = options,
            )
        val sleepNeed = day.sleep?.sleepNeedSeconds ?: (sleepPlan.baseNeedMinutes * SECONDS_PER_MINUTE.toInt())
        val sleepPerf =
            if (sleepTotal != null && sleepNeed > 0) {
                ((sleepTotal.toDouble() / sleepNeed) * PERCENT_SCALE).roundToInt().coerceIn(0, MAX_DRIVER_SCORE.toInt())
            } else {
                null
            }
        return TodayUiState(
            recovery = shown.recovery.value,
            recoveryState =
                shown.recovery.state.name
                    .lowercase(),
            strain = strain.value,
            strain21 = strain21,
            optimalStrainLow = optLow,
            optimalStrainHigh = optHigh,
            strainState = strain.state.name.lowercase(),
            sleepHours = sleepTotal?.let { it / SECONDS_PER_HOUR },
            sleepNeedHours = if (sleepTotal != null && sleepNeed > 0) sleepNeed / SECONDS_PER_HOUR else null,
            sleepPerformancePercent = sleepPerf,
            sleepStages = sleepStagesUi(day),
            sleepPlan = sleepPlan,
            guidance = guidance,
            keyMetrics = keyMetricsUi(day, shown.baseline),
            summaryLines = DailySummaryBuilder.build(day, journal, shown.baseline, texts).lines,
            alerts = alerts,
            calibrating = calibrating,
            emptyDay = false,
            stateDateEpochDay = day.calendarDate.epochDay,
            fallback = fallback,
            nightsAvailable = nightsAvailable,
            missing = missing,
            drivers = drivers(shown),
            workouts = workoutsUi(day),
            nocturnalHr = nocturnalHr,
            bodyBatteryDrain = BodyBatteryDrainAnalyzer.analyze(day.bodyBattery),
            recentRecoveryPoints = recentRecoveryPoints(calendar, day.calendarDate.epochDay),
            calendarRecoveryByDay = calendar,
        )
    }

    @Suppress("LongParameterList")
    private fun planAndGuidance(
        shown: Selection,
        usable: List<DayMetrics>,
        strainScore: Int?,
        strain21: Double?,
        optimal: Pair<Double?, Double?>,
        nocturnalHr: app.margin.core.domain.insights.NocturnalHrSummary?,
        hasIllnessSignal: Boolean,
        options: TodayBuildOptions,
    ): Pair<app.margin.core.domain.insights.SleepPlanSummary, List<app.margin.core.domain.insights.GuidanceItem>> {
        val sleepPlan =
            SleepPlanner.plan(
                historyUpToDay = usable.filter { !it.calendarDate.isAfter(shown.day.calendarDate) },
                todayStrainScore = strainScore,
                goal = options.sleepGoal,
                targetWakeMinutesOfDay = options.targetWakeMinutes,
                zoneOffsetSeconds = options.zoneOffsetSeconds,
            )
        val guidance =
            DailyGuidanceEngine.evaluate(
                DailyGuidanceInput(
                    recovery = shown.recovery.value,
                    strain21 = strain21,
                    optimalStrainLow = optimal.first,
                    optimalStrainHigh = optimal.second,
                    sleepPlan = sleepPlan,
                    nocturnalHr = nocturnalHr,
                    hasIllnessSignal = hasIllnessSignal,
                    correlations = options.correlations,
                ),
            )
        return sleepPlan to guidance
    }

    private fun recentRecoveryPoints(
        calendar: Map<Long, Int>,
        upToEpochDay: Long,
    ): List<Pair<Long, Int>> =
        calendar.entries
            .filter { it.key <= upToEpochDay }
            .sortedBy { it.key }
            .takeLast(RECENT_TREND_DAYS)
            .map { it.key to it.value }

    private fun optimalStrainForRecovery(recovery: Int?): Pair<Double?, Double?> =
        when {
            recovery == null -> null to null
            recovery >= RECOVERY_HIGH_CUTOFF -> OPTIMAL_HIGH_LOW to OPTIMAL_HIGH_HIGH
            recovery >= RECOVERY_MED_CUTOFF -> OPTIMAL_MED_LOW to OPTIMAL_MED_HIGH
            else -> OPTIMAL_LOW_LOW to OPTIMAL_LOW_HIGH
        }

    private fun sleepStagesUi(day: DayMetrics): SleepStagesUi? {
        val sleep = day.sleep ?: return null
        val awake = (sleep.awakeSleepSeconds ?: 0) / SECONDS_PER_MINUTE.toInt()
        val light = (sleep.lightSleepSeconds ?: 0) / SECONDS_PER_MINUTE.toInt()
        val rem = (sleep.remSleepSeconds ?: 0) / SECONDS_PER_MINUTE.toInt()
        val deep = (sleep.deepSleepSeconds ?: 0) / SECONDS_PER_MINUTE.toInt()
        val asleep = light + rem + deep
        if (asleep == 0 && awake == 0) return null
        val restorative = if (asleep > 0) ((rem + deep) * PERCENT_SCALE / asleep).roundToInt() else null
        val inBed = asleep + awake
        val efficiency = if (inBed > 0) (asleep * PERCENT_SCALE / inBed).roundToInt() else null
        return SleepStagesUi(
            awakeMinutes = awake,
            lightMinutes = light,
            remMinutes = rem,
            deepMinutes = deep,
            restorativePercent = restorative,
            efficiencyPercent = efficiency,
            awakeCount = sleep.awakeCount,
            averageRespiration = sleep.averageRespiration,
            overallSleepScore = sleep.overallSleepScore,
            averageSleepStress = sleep.averageSleepStress,
        )
    }

    private fun keyMetricsUi(
        day: DayMetrics,
        baseline: Baseline,
    ): KeyMetricsUi {
        val hrv = day.hrv?.lastNightAvgMs
        val hrvBaselineMs = baseline.hrvLogMean?.let { exp(it) }
        val hrvDeltaPct =
            if (hrv != null && hrvBaselineMs != null && hrvBaselineMs > 0.0) {
                ((hrv - hrvBaselineMs) / hrvBaselineMs * PERCENT_SCALE).roundToInt()
            } else {
                null
            }
        val rhr = day.heartRate?.restingHeartRate
        val rhrMean = baseline.restingHrMean
        val rhrDelta =
            if (rhr != null && rhrMean != null) {
                (rhr - rhrMean).roundToInt()
            } else {
                null
            }
        return KeyMetricsUi(
            hrvMs = hrv,
            hrvDeltaPercent = hrvDeltaPct,
            rhrBpm = rhr,
            rhrDeltaBpm = rhrDelta,
            bodyBatteryAtWake = day.bodyBattery?.levelAtWake,
            steps = day.steps,
        )
    }

    private fun workoutsUi(day: DayMetrics): List<WorkoutSummaryUi> =
        day.workouts.map { workout ->
            val seconds = workout.elapsedDurationSeconds ?: workout.durationSeconds ?: 0.0
            WorkoutSummaryUi(
                name = workout.name,
                durationMinutes = (seconds / SECONDS_PER_MINUTE).roundToInt(),
                trainingLoad = workout.activityTrainingLoad?.roundToInt(),
                aerobicTe = workout.aerobicTrainingEffect,
                anaerobicTe = workout.anaerobicTrainingEffect,
                bodyBatteryDrain = workout.bodyBatteryDrain,
                zoneSeconds = workout.secondsInZone,
            )
        }

    private fun drivers(shown: Selection): List<RecoveryDriver> {
        if (shown.recovery.state != ScoreState.SCORED) return emptyList()
        return RecoveryScorer
            .contributions(shown.day, shown.baseline)
            .sortedByDescending { it.weight }
            .mapNotNull { contribution ->
                val input = driverInput(contribution.name) ?: return@mapNotNull null
                val (actual, baseline) = driverTexts(input, shown.day, shown.baseline)
                RecoveryDriver(
                    input = input,
                    score = contribution.score.coerceIn(0.0, MAX_DRIVER_SCORE).roundToInt(),
                    weightPercent = (contribution.weight * PERCENT_SCALE).roundToInt(),
                    actualText = actual,
                    baselineText = baseline,
                )
            }
    }

    private fun driverTexts(
        input: DriverInput,
        day: DayMetrics,
        baseline: Baseline,
    ): Pair<String?, String?> =
        when (input) {
            DriverInput.HRV -> {
                formatIntPair(day.hrv?.lastNightAvgMs, baseline.hrvLogMean?.let { exp(it).roundToInt() }, " ms")
            }

            DriverInput.RESTING_HR -> {
                formatIntPair(day.heartRate?.restingHeartRate, baseline.restingHrMean?.roundToInt(), " bpm")
            }

            DriverInput.SLEEP_DURATION -> {
                sleepDurationDriverTexts(day, baseline)
            }

            DriverInput.SLEEP_COMPOSITION -> {
                sleepCompositionDriverTexts(day, baseline)
            }

            DriverInput.SLEEP_RESPIRATION -> {
                formatDecimalPair(day.sleep?.averageRespiration, baseline.sleepRespirationMean, " rpm")
            }

            DriverInput.BODY_BATTERY -> {
                formatIntPair(day.bodyBattery?.levelAtWake, baseline.bodyBatteryAtWakeMean?.roundToInt(), "%")
            }
        }

    private fun formatIntPair(
        actual: Int?,
        baseline: Int?,
        suffix: String,
    ): Pair<String?, String?> = actual?.let { "$it$suffix" } to baseline?.let { "$it$suffix" }

    private fun formatDecimalPair(
        actual: Double?,
        baseline: Double?,
        suffix: String,
    ): Pair<String?, String?> = actual?.let { "%.1f$suffix".format(it) } to baseline?.let { "%.1f$suffix".format(it) }

    private fun sleepDurationDriverTexts(
        day: DayMetrics,
        baseline: Baseline,
    ): Pair<String?, String?> {
        val actual = day.sleep?.totalSleepSeconds?.let { "%.1f h".format(it / SECONDS_PER_HOUR) }
        val needSec = day.sleep?.sleepNeedSeconds?.toDouble() ?: baseline.sleepDurationMean
        return actual to needSec?.let { "%.1f h".format(it / SECONDS_PER_HOUR) }
    }

    private fun sleepCompositionDriverTexts(
        day: DayMetrics,
        baseline: Baseline,
    ): Pair<String?, String?> {
        val sleep = day.sleep
        val total = sleep?.totalSleepSeconds?.toDouble()?.takeIf { it > 0.0 }
        val deep = sleep?.deepSleepSeconds
        val rem = sleep?.remSleepSeconds
        val actual =
            if (total != null && deep != null && rem != null) {
                "${(((deep + rem) / total) * PERCENT_SCALE).roundToInt()}%"
            } else {
                null
            }
        val base = baseline.deepRemShareMean?.let { "${(it * PERCENT_SCALE).roundToInt()}%" }
        return actual to base
    }

    private fun driverInput(name: String): DriverInput? =
        when (name) {
            "hrv" -> DriverInput.HRV
            "resting_hr" -> DriverInput.RESTING_HR
            "sleep_duration" -> DriverInput.SLEEP_DURATION
            "sleep_composition" -> DriverInput.SLEEP_COMPOSITION
            "sleep_respiration" -> DriverInput.SLEEP_RESPIRATION
            "body_battery_at_wake" -> DriverInput.BODY_BATTERY
            else -> null
        }

    private fun select(
        day: DayMetrics,
        history: List<Pair<DayMetrics, JournalDay?>>,
    ): Selection {
        val baseline = BaselineBuilder.build(history, day.calendarDate)
        return Selection(day, baseline, RecoveryScorer.score(day, baseline))
    }

    private fun missingInputs(todayRow: DayMetrics?): List<MissingInput> =
        buildList {
            if (todayRow?.sleep?.totalSleepSeconds == null) add(MissingInput.SLEEP)
            if (todayRow?.hrv?.lastNightAvgMs == null) add(MissingInput.HRV)
            if (todayRow?.heartRate?.restingHeartRate == null) add(MissingInput.RESTING_HR)
        }
}
