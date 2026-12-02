package app.margin.core.domain.insights

import app.margin.core.domain.journal.MorningRatingCalibration
import app.margin.core.domain.model.BodyBatteryDay
import app.margin.core.domain.model.DayMetrics
import app.margin.core.domain.model.HeartRateDay
import app.margin.core.domain.model.HrvNight
import app.margin.core.domain.model.JournalDay
import app.margin.core.domain.model.LocalDate
import app.margin.core.domain.model.SleepNight
import app.margin.core.domain.scoring.BaselineBuilder
import app.margin.core.domain.summary.TrendAlert
import app.margin.core.domain.summary.TrendAlerts
import java.time.Instant
import java.time.ZoneOffset
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

internal class DerivedInsightsTest {
    @Test
    fun `nocturnal hr analyzer detects early and late hr dip`() {
        val start = Instant.parse("2026-11-20T22:00:00Z").toEpochMilli()
        val end = Instant.parse("2026-11-21T06:00:00Z").toEpochMilli()
        val earlySamples =
            (0 until 20).map { i ->
                val t = start + i * 24 * 60_000L
                val bpm = if (i == 4) 44 else 58
                HeartRateDay.TimedHeartRate(t, bpm)
            }
        val early = NocturnalHrAnalyzer.analyze(sleepDay(20_000L, start, end, earlySamples))
        assertNotNull(early)
        assertEquals(44, early!!.lowestBpm)
        assertEquals(HrDipTiming.EARLY, early.timing)

        val lateSamples =
            (0 until 20).map { i ->
                val t = start + i * 24 * 60_000L
                val bpm = if (i == 17) 46 else 60
                HeartRateDay.TimedHeartRate(t, bpm)
            }
        val late = NocturnalHrAnalyzer.analyze(sleepDay(20_000L, start, end, lateSamples))
        assertEquals(HrDipTiming.LATE, late!!.timing)
    }

    @Test
    fun `body battery drain analyzer finds evening peak drain`() {
        val zone = ZoneOffset.UTC
        val base = Instant.parse("2026-11-20T06:00:00Z").toEpochMilli()
        val levels =
            listOf(
                0 to 90,
                2 to 85,
                4 to 82,
                6 to 80,
                8 to 74,
                10 to 70,
                12 to 68,
                13 to 55,
                14 to 42,
                15 to 30,
            ).map { (hoursOffset, level) ->
                BodyBatteryDay.TimedLevel(base + hoursOffset * 3_600_000L, level)
            }
        val summary = BodyBatteryDrainAnalyzer.analyze(BodyBatteryDay(LocalDate(20_000L), 90, null, levels), zone)
        assertNotNull(summary)
        assertEquals(DayWindow.EVENING, summary!!.peakWindow)
        assertEquals(40, summary.eveningDrain)
    }

    @Test
    fun `multi signal illness alert triggers when two of three markers deviate sharply`() {
        val normalDays = (0 until 16).map { dayMetrics(20_000L + it, hrv = 65, rhr = 50, resp = 14.0) }
        val sickDay = dayMetrics(20_016L, hrv = 35, rhr = 60, resp = 14.0)
        val history = normalDays.map { it to null }
        val baseline = BaselineBuilder.build(history, sickDay.calendarDate)
        val alerts = TrendAlerts.compute((normalDays + sickDay).map { it.calendarDate to it }, null, baseline = baseline)
        assertTrue(alerts.any { it.kind == TrendAlert.Kind.ILLNESS_SIGNAL })
    }

    @Test
    fun `morning rating calibration groups scored days by rating`() {
        val days =
            (0 until 20).map { i ->
                val day = dayMetrics(20_000L + i, hrv = if (i % 2 == 0) 75 else 45, rhr = 50, resp = 14.0)
                val rating = if (i >= 14) (if (i % 2 == 0) 5 else 2) else null
                val journal = rating?.let { JournalDay(day.calendarDate, emptyMap(), morningRating = it) }
                day to journal
            }
        val state = MorningRatingCalibration.compute(days)
        assertTrue(state.ready)
        assertEquals(2, state.buckets.size)
        assertTrue(state.buckets.last().meanRecovery > state.buckets.first().meanRecovery)
    }

    private fun sleepDay(
        epochDay: Long,
        start: Long,
        end: Long,
        samples: List<HeartRateDay.TimedHeartRate>,
    ): DayMetrics {
        val date = LocalDate(epochDay)
        return DayMetrics(
            calendarDate = date,
            sleep =
                SleepNight(
                    calendarDate = date,
                    totalSleepSeconds = 28_800,
                    deepSleepSeconds = 7_000,
                    remSleepSeconds = 7_000,
                    lightSleepSeconds = 12_800,
                    awakeSleepSeconds = 2_000,
                    sleepNeedSeconds = 28_800,
                    overallSleepScore = 80,
                    sleepScoreComponents = emptyMap(),
                    averageRespiration = 14.0,
                    averageHeartRate = 55.0,
                    averageSleepStress = 20.0,
                    awakeCount = 1,
                    sleepStartEpochMillis = start,
                    sleepEndEpochMillis = end,
                ),
            hrv = null,
            heartRate = HeartRateDay(date, 50, samples),
            bodyBattery = null,
            workouts = emptyList(),
            heartRateZones = null,
            steps = null,
            averageStress = null,
        )
    }

    private fun dayMetrics(
        epochDay: Long,
        hrv: Int,
        rhr: Int,
        resp: Double,
    ): DayMetrics {
        val date = LocalDate(epochDay)
        return DayMetrics(
            calendarDate = date,
            sleep =
                SleepNight(
                    calendarDate = date,
                    totalSleepSeconds = 28_800,
                    deepSleepSeconds = 7_000,
                    remSleepSeconds = 7_000,
                    lightSleepSeconds = 12_800,
                    awakeSleepSeconds = 2_000,
                    sleepNeedSeconds = 28_800,
                    overallSleepScore = 80,
                    sleepScoreComponents = emptyMap(),
                    averageRespiration = resp,
                    averageHeartRate = 55.0,
                    averageSleepStress = 20.0,
                    awakeCount = 1,
                ),
            hrv = HrvNight(date, hrv, hrv, null, null, null, null, "BALANCED"),
            heartRate = HeartRateDay(date, rhr, (0 until 700).map { HeartRateDay.TimedHeartRate(it * 120_000L, rhr) }),
            bodyBattery = null,
            workouts = emptyList(),
            heartRateZones = null,
            steps = 6000,
            averageStress = null,
        )
    }
}
