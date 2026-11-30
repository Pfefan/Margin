package app.margin.app.today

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
import app.margin.core.domain.summary.TrendAlerts
import kotlin.math.roundToInt

internal object TodayStateBuilder {
    const val HISTORY_DAYS = 60L
    private const val CANDIDATE_DAYS = 10
    private const val SECONDS_PER_HOUR = 3600.0
    private const val MAX_DRIVER_SCORE = 100.0

    private class Selection(
        val day: DayMetrics,
        val baseline: Baseline,
        val recovery: Score,
    )

    fun build(
        today: LocalDate,
        days: List<DayMetrics>,
        journals: Map<Long, JournalDay>,
        texts: SummaryTexts = SummaryTexts.English,
        selected: LocalDate = today,
    ): TodayUiState {
        val usable = days.filter { it.hasAnySignal && !it.calendarDate.isAfter(today) }
        if (selected != today) return buildPastDay(selected, usable, journals, texts)
        if (usable.isEmpty()) return TodayUiState(emptyDay = true)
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
        return TodayUiState(
            recovery = shown.recovery.value,
            recoveryState =
                shown.recovery.state.name
                    .lowercase(),
            strain = strain.value,
            strainState = strain.state.name.lowercase(),
            sleepHours =
                shown.day.sleep
                    ?.totalSleepSeconds
                    ?.let { it / SECONDS_PER_HOUR },
            summaryLines = DailySummaryBuilder.build(shown.day, journals[shown.day.calendarDate.epochDay], shown.baseline, texts).lines,
            alerts = TrendAlerts.compute(usable.map { it.calendarDate to it }, zones, texts),
            calibrating = !todayScored && todayBaseline.isCalibrating,
            emptyDay = false,
            stateDateEpochDay = shown.day.calendarDate.epochDay,
            fallback = shown.day.calendarDate != today,
            nightsAvailable = todayBaseline.nightCount,
            missing = if (todayScored) emptyList() else missingInputs(todayRow),
            drivers = drivers(shown),
        )
    }

    /** A past day is shown exactly as stored, scored against the baseline that existed before that day. */
    private fun buildPastDay(
        selected: LocalDate,
        usable: List<DayMetrics>,
        journals: Map<Long, JournalDay>,
        texts: SummaryTexts,
    ): TodayUiState {
        val upTo = usable.filter { !it.calendarDate.isAfter(selected) }
        val day = upTo.firstOrNull { it.calendarDate == selected } ?: return TodayUiState(emptyDay = true)
        val shown = select(day, upTo.map { it to journals[it.calendarDate.epochDay] })
        val zones = upTo.lastOrNull { it.heartRateZones != null }?.heartRateZones
        val strain = StrainScorer.score(day, zones)
        return TodayUiState(
            recovery = shown.recovery.value,
            recoveryState =
                shown.recovery.state.name
                    .lowercase(),
            strain = strain.value,
            strainState = strain.state.name.lowercase(),
            sleepHours = day.sleep?.totalSleepSeconds?.let { it / SECONDS_PER_HOUR },
            summaryLines = DailySummaryBuilder.build(day, journals[selected.epochDay], shown.baseline, texts).lines,
            alerts = TrendAlerts.compute(upTo.map { it.calendarDate to it }, zones, texts),
            calibrating = shown.recovery.state == ScoreState.CALIBRATING,
            emptyDay = false,
            stateDateEpochDay = selected.epochDay,
            nightsAvailable = shown.baseline.nightCount,
            missing = if (shown.recovery.state == ScoreState.SCORED) emptyList() else missingInputs(day),
            drivers = drivers(shown),
        )
    }

    private fun drivers(shown: Selection): List<RecoveryDriver> {
        if (shown.recovery.state != ScoreState.SCORED) return emptyList()
        return RecoveryScorer
            .contributions(shown.day, shown.baseline)
            .sortedByDescending { it.weight }
            .mapNotNull { contribution ->
                val input = driverInput(contribution.name) ?: return@mapNotNull null
                RecoveryDriver(input, contribution.score.coerceIn(0.0, MAX_DRIVER_SCORE).roundToInt())
            }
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
