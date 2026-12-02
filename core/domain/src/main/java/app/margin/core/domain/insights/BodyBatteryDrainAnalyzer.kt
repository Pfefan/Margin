package app.margin.core.domain.insights

import app.margin.core.domain.model.BodyBatteryDay
import java.time.Instant
import java.time.ZoneId

enum class DayWindow {
    MORNING,
    AFTERNOON,
    EVENING,
}

data class BodyBatteryDrainSummary(
    val morningDrain: Int,
    val afternoonDrain: Int,
    val eveningDrain: Int,
    val peakWindow: DayWindow,
)

object BodyBatteryDrainAnalyzer {
    private const val MIN_POINTS = 10
    private const val MORNING_START_HOUR = 6
    private const val AFTERNOON_START_HOUR = 12
    private const val EVENING_START_HOUR = 18

    fun analyze(
        bodyBattery: BodyBatteryDay?,
        zone: ZoneId = ZoneId.systemDefault(),
    ): BodyBatteryDrainSummary? {
        val series = bodyBattery?.series?.sortedBy { it.epochMillis } ?: return null
        if (series.size < MIN_POINTS) return null

        val totals = mutableMapOf(DayWindow.MORNING to 0, DayWindow.AFTERNOON to 0, DayWindow.EVENING to 0)
        for (index in 1 until series.size) {
            val drop = (series[index - 1].level - series[index].level).coerceAtLeast(0)
            val window = windowForHour(Instant.ofEpochMilli(series[index].epochMillis).atZone(zone).hour)
            if (drop > 0 && window != null) {
                totals[window] = totals.getValue(window) + drop
            }
        }
        val morning = totals.getValue(DayWindow.MORNING)
        val afternoon = totals.getValue(DayWindow.AFTERNOON)
        val evening = totals.getValue(DayWindow.EVENING)
        if (morning + afternoon + evening == 0) return null

        return BodyBatteryDrainSummary(
            morningDrain = morning,
            afternoonDrain = afternoon,
            eveningDrain = evening,
            peakWindow = peakWindow(morning, afternoon, evening),
        )
    }

    private fun windowForHour(hour: Int): DayWindow? =
        when {
            hour in MORNING_START_HOUR until AFTERNOON_START_HOUR -> DayWindow.MORNING
            hour in AFTERNOON_START_HOUR until EVENING_START_HOUR -> DayWindow.AFTERNOON
            hour >= EVENING_START_HOUR -> DayWindow.EVENING
            else -> null
        }

    private fun peakWindow(
        morning: Int,
        afternoon: Int,
        evening: Int,
    ): DayWindow =
        when {
            evening >= afternoon && evening >= morning -> DayWindow.EVENING
            afternoon >= morning -> DayWindow.AFTERNOON
            else -> DayWindow.MORNING
        }
}
