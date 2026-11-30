package app.margin.core.domain.scoring

import app.margin.core.domain.model.DayMetrics
import app.margin.core.domain.model.JournalDay
import app.margin.core.domain.model.JournalHabit
import app.margin.core.domain.model.LocalDate
import kotlin.math.ln

data class Baseline(
    val nightCount: Int,
    val hrvLogMean: Double?,
    val restingHrMean: Double?,
    val sleepDurationMean: Double?,
    val sleepRespirationMean: Double?,
    val deepRemShareMean: Double?,
    val bodyBatteryAtWakeMean: Double?,
) {
    val isCalibrating: Boolean
        get() = nightCount < ScoreConfig.CALIBRATION_MIN_NIGHTS
}

object BaselineBuilder {
    fun build(
        history: List<Pair<DayMetrics, JournalDay?>>,
        upTo: LocalDate,
    ): Baseline {
        val windowStart = upTo - (ScoreConfig.BASELINE_WINDOW_NIGHTS - 1)
        val eligibleDays =
            history
                .filter { (day, _) ->
                    day.calendarDate.isBefore(upTo) && !day.calendarDate.isBefore(windowStart)
                }.filter { (day, journal) -> isEligible(day, journal) }
                .map { (day, _) -> day }
        return Baseline(
            nightCount = eligibleDays.size,
            hrvLogMean =
                meanOf(eligibleDays) { day ->
                    day.hrv?.lastNightAvgMs?.let { ln(it.toDouble()) }
                },
            restingHrMean =
                meanOf(eligibleDays) { day ->
                    day.heartRate?.restingHeartRate?.toDouble()
                },
            sleepDurationMean =
                meanOf(eligibleDays) { day ->
                    day.sleep?.totalSleepSeconds?.toDouble()
                },
            sleepRespirationMean = meanOf(eligibleDays) { day -> day.sleep?.averageRespiration },
            deepRemShareMean = meanOf(eligibleDays, ::deepRemShare),
            bodyBatteryAtWakeMean =
                meanOf(eligibleDays) { day ->
                    day.bodyBattery?.levelAtWake?.toDouble()
                },
        )
    }

    private fun isEligible(
        day: DayMetrics,
        journal: JournalDay?,
    ): Boolean {
        if (PartialDayDetector.isPartial(day)) return false
        if (day.hrv?.lastNightAvgMs == null && day.sleep?.totalSleepSeconds == null) return false
        if (!ScoreConfig.ILLNESS_EXCLUDES_FROM_BASELINE) return true
        val entries = journal?.entries.orEmpty()
        val unwell =
            entries[JournalHabit.ILLNESS]?.logged == true ||
                entries[JournalHabit.INJURED]?.logged == true
        return !unwell
    }

    private fun deepRemShare(day: DayMetrics): Double? {
        val sleep = day.sleep ?: return null
        val deep = sleep.deepSleepSeconds
        val rem = sleep.remSleepSeconds
        val total = sleep.totalSleepSeconds
        return when {
            deep == null || rem == null -> null
            total == null || total <= 0 -> null
            else -> (deep + rem).toDouble() / total
        }
    }

    private fun meanOf(
        days: List<DayMetrics>,
        selector: (DayMetrics) -> Double?,
    ): Double? {
        val values = days.mapNotNull(selector)
        if (values.isEmpty()) return null
        return values.average()
    }
}
