package app.margin.app.coach

import app.margin.app.today.DriverInput
import app.margin.app.today.TodayUiState
import app.margin.app.today.formatClockTime
import app.margin.core.domain.coach.CoachContextInput
import app.margin.core.domain.coach.CoachDriverFact
import app.margin.core.domain.journal.JournalCorrelations
import app.margin.core.domain.model.JournalDay
import java.time.LocalDate
import java.util.Locale
import kotlin.math.roundToInt

internal object CoachContextMapper {
    fun fromTodayState(
        state: TodayUiState,
        journal: JournalDay?,
        correlations: List<app.margin.core.domain.journal.CorrelationResult>,
        languageCode: String = Locale.getDefault().language,
    ): CoachContextInput {
        val dateEpoch = state.stateDateEpochDay ?: state.selectedEpochDay
        val dateLabel =
            if (dateEpoch > 0L) {
                LocalDate.ofEpochDay(dateEpoch).toString()
            } else {
                "today"
            }
        val recentAvg =
            state.recentRecoveryPoints
                .map { it.second }
                .takeIf { it.isNotEmpty() }
                ?.average()
                ?.roundToInt()
        val workouts =
            state.workouts.map { workout ->
                val name = workout.name?.takeIf { it.isNotBlank() } ?: "Workout"
                val strainPart = workout.activityStrain21?.let { ", strain %.1f".format(Locale.US, it) }.orEmpty()
                "$name (${workout.durationMinutes}m$strainPart)"
            }
        val meaningfulCorrelations =
            correlations
                .filter { it.isMeaningful }
                .map { JournalCorrelations.describe(it) }

        return CoachContextInput(
            dateLabel = dateLabel,
            languageCode = languageCode,
            recoveryPercent = state.recovery,
            drivers =
                state.drivers.map { driver ->
                    CoachDriverFact(
                        name = driverName(driver.input),
                        score = driver.score,
                        actual = driver.actualText,
                        baseline = driver.baselineText,
                    )
                },
            sleepHours = state.sleepHours,
            sleepNeedHours = state.sleepNeedHours,
            sleepPerformancePercent = state.sleepPerformancePercent,
            sleepDebtMinutes = state.sleepPlan?.sleepDebtMinutes,
            recommendedBedtime = state.sleepPlan?.let { formatClockTime(it.recommendedBedtimeMinutesOfDay) },
            strain21 = state.strain21,
            optimalStrainLow = state.optimalStrainLow,
            optimalStrainHigh = state.optimalStrainHigh,
            hrvMs = state.keyMetrics.hrvMs,
            rhrBpm = state.keyMetrics.rhrBpm,
            bodyBatteryAtWake = state.keyMetrics.bodyBatteryAtWake,
            steps = state.keyMetrics.steps,
            workouts = workouts,
            recent7DayRecoveryAvg = recentAvg,
            habitCorrelations = meaningfulCorrelations,
            journalNote = journal?.note,
        )
    }

    private fun driverName(input: DriverInput): String =
        when (input) {
            DriverInput.HRV -> "HRV"
            DriverInput.RESTING_HR -> "Resting HR"
            DriverInput.SLEEP_DURATION -> "Sleep duration"
            DriverInput.SLEEP_COMPOSITION -> "Deep+REM share"
            DriverInput.SLEEP_RESPIRATION -> "Respiration"
            DriverInput.BODY_BATTERY -> "Body Battery"
        }
}
