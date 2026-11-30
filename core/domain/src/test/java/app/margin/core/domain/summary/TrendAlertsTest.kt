package app.margin.core.domain.summary

import app.margin.core.domain.model.DayMetrics
import app.margin.core.domain.model.HeartRateDay
import app.margin.core.domain.model.HeartRateZones
import app.margin.core.domain.model.HrvNight
import app.margin.core.domain.model.LocalDate
import app.margin.core.domain.model.SleepNight
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

internal class TrendAlertsTest {
    @Test
    fun `no data yields no alerts`() {
        assertTrue(TrendAlerts.compute(emptyList(), zones()).isEmpty())
    }

    @Test
    fun `a week of short sleep raises a sleep debt alert`() {
        val days = (0 until 7).map { dayWithSleep(it, total = 21600, need = 28800) }
        val alerts = TrendAlerts.compute(days, zones())
        assertTrue(alerts.any { it.kind == TrendAlert.Kind.SLEEP_DEBT })
    }

    @Test
    fun `a week meeting sleep need raises no sleep debt alert`() {
        val days = (0 until 7).map { dayWithSleep(it, total = 28800, need = 28800) }
        val alerts = TrendAlerts.compute(days, zones())
        assertFalse(alerts.any { it.kind == TrendAlert.Kind.SLEEP_DEBT })
    }

    @Test
    fun `hrv dropping over recent nights raises a falling hrv alert`() {
        val days =
            (0 until 6).map { index ->
                val hrv = if (index < 3) 60 else 40
                dayWithHrv(index, hrv)
            }
        val alerts = TrendAlerts.compute(days, zones())
        assertTrue(alerts.any { it.kind == TrendAlert.Kind.FALLING_HRV })
    }

    @Test
    fun `stable hrv raises no falling hrv alert`() {
        val days = (0 until 6).map { dayWithHrv(it, 55) }
        val alerts = TrendAlerts.compute(days, zones())
        assertFalse(alerts.any { it.kind == TrendAlert.Kind.FALLING_HRV })
    }

    @Test
    fun `three hard days in a row raise a hard days alert`() {
        val days = (0 until 7).map { dayWithStrain(it, bpm = 170) }
        val alerts = TrendAlerts.compute(days, zones())
        assertTrue(alerts.any { it.kind == TrendAlert.Kind.HARD_DAYS })
    }

    @Test
    fun `a rest day after two hard days raises no hard days alert`() {
        val days =
            (0 until 7).map { index ->
                val bpm = if (index < 5) 170 else 55
                dayWithStrain(index, bpm)
            }
        val alerts = TrendAlerts.compute(days, zones())
        assertFalse(alerts.any { it.kind == TrendAlert.Kind.HARD_DAYS })
    }

    private fun zones(): HeartRateZones =
        HeartRateZones(
            calendarDate = LocalDate(0L),
            zoneFloors = listOf(100, 120, 140, 160, 180),
            maxHeartRate = 190,
            restingHeartRate = 50,
        )

    private fun dayWithSleep(
        index: Int,
        total: Int,
        need: Int,
    ): Pair<LocalDate, DayMetrics> {
        val date = LocalDate(index.toLong())
        return date to
            DayMetrics(
                calendarDate = date,
                sleep =
                    SleepNight(
                        calendarDate = date,
                        totalSleepSeconds = total,
                        deepSleepSeconds = 7000,
                        remSleepSeconds = 7000,
                        lightSleepSeconds = 12000,
                        awakeSleepSeconds = 2000,
                        sleepNeedSeconds = need,
                        overallSleepScore = 80,
                        sleepScoreComponents = emptyMap(),
                        averageRespiration = 14.0,
                        averageHeartRate = 52.0,
                        averageSleepStress = 20.0,
                        awakeCount = 2,
                    ),
                hrv = null,
                heartRate = null,
                bodyBattery = null,
                workouts = emptyList(),
                heartRateZones = null,
                steps = 5000,
                averageStress = null,
            )
    }

    private fun dayWithHrv(
        index: Int,
        hrv: Int,
    ): Pair<LocalDate, DayMetrics> {
        val date = LocalDate(index.toLong())
        return date to
            DayMetrics(
                calendarDate = date,
                sleep = null,
                hrv =
                    HrvNight(
                        calendarDate = date,
                        lastNightAvgMs = hrv,
                        weeklyAvgMs = hrv,
                        baselineLowMs = 40,
                        baselineBalancedLowMs = 45,
                        baselineBalancedUpperMs = 65,
                        baselineHighMs = 70,
                        status = "BALANCED",
                    ),
                heartRate = null,
                bodyBattery = null,
                workouts = emptyList(),
                heartRateZones = null,
                steps = 5000,
                averageStress = null,
            )
    }

    private fun dayWithStrain(
        index: Int,
        bpm: Int,
    ): Pair<LocalDate, DayMetrics> {
        val date = LocalDate(index.toLong())
        return date to
            DayMetrics(
                calendarDate = date,
                sleep = null,
                hrv = null,
                heartRate =
                    HeartRateDay(
                        calendarDate = date,
                        restingHeartRate = 50,
                        samples = (0 until 720).map { HeartRateDay.TimedHeartRate(it * 120_000L, bpm) },
                    ),
                bodyBattery = null,
                workouts = emptyList(),
                heartRateZones = null,
                steps = 5000,
                averageStress = null,
            )
    }
}
