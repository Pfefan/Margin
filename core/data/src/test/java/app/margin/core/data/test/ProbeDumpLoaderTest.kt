package app.margin.core.data.test

import app.margin.core.domain.model.ScoreState
import java.io.File
import java.nio.file.Files
import java.time.LocalDate
import java.time.ZoneId
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

internal class ProbeDumpLoaderTest {
    private val fixtures = File("src/test/fixtures")

    @Test
    fun `loads range and per-day fixtures into a single day row`() {
        val dir = buildSyntheticDump()
        val dump = ProbeDumpLoader(dir, ZoneId.of("UTC")).load()

        assertEquals(1, dump.days.size, "expected exactly one day from the synthetic fixtures")
        val (_, day) = dump.days.first()
        assertEquals(LocalDate.of(2026, 11, 20).toEpochDay(), dump.days.first().first)
        assertNotNull(day.sleep)
        assertNotNull(day.hrv)
        assertNotNull(day.heartRate)
        assertNotNull(day.bodyBattery)
        assertNotNull(day.heartRateZones)
        assertTrue(day.workouts.isNotEmpty(), "activities should map to a workout")
        assertEquals(8402, day.steps)
        assertEquals(27, day.averageStress)
        assertEquals(68, day.bodyBattery?.levelAtWake)
        assertEquals(48, day.heartRate?.restingHeartRate)
        assertTrue(day.heartRate?.samples?.isNotEmpty() == true)
    }

    @Test
    fun `scorers run on loaded days without throwing`() {
        val dir = buildSyntheticDump()
        val dump = ProbeDumpLoader(dir, ZoneId.of("UTC")).load()
        val (_, day) = dump.days.first()
        val appDay =
            app.margin.core.domain.model
                .LocalDate(dump.days.first().first)
        val baseline =
            app.margin.core.domain.scoring.BaselineBuilder.build(
                dump.days.map { (epoch, metrics) ->
                    metrics to null
                },
                appDay,
            )
        val recovery =
            app.margin.core.domain.scoring.RecoveryScorer
                .score(day, baseline)
        val strain =
            app.margin.core.domain.scoring.StrainScorer
                .score(day, dump.heartRateZones)
        assertNotNull(recovery.state)
        assertNotNull(strain.state)
        if (recovery.state == ScoreState.SCORED) {
            assertTrue(recovery.value!! in 0..100, "scored recovery must be in 0..100")
        }
    }

    @Test
    fun `missing directory yields no days`() {
        val empty = Files.createTempDirectory("empty-dump").toFile()
        val dump = ProbeDumpLoader(empty).load()
        assertTrue(dump.days.isEmpty())
    }

    @Test
    fun `null hrv_day file is treated as missing and counted as skipped`() {
        val dir = buildSyntheticDump()
        File(dir, "hrv_day__D-1.json").writeText("null")
        val dump = ProbeDumpLoader(dir, ZoneId.of("UTC")).load()
        assertEquals(1, dump.days.size)
        assertTrue(dump.skipped["hrv_day__D-1.json"] != null, "null hrv_day should count as skipped")
    }

    @Test
    fun `empty stress_range file is treated as missing without aborting`() {
        val dir = buildSyntheticDump()
        File(dir, "stress_range.json").writeText("")
        val dump = ProbeDumpLoader(dir, ZoneId.of("UTC")).load()
        assertEquals(1, dump.days.size)
        assertTrue(dump.skipped["stress_range.json"] != null, "empty stress file should be counted as skipped")
    }

    @Test
    fun `wrong shape heart_rate_day is skipped and a valid one after it still loads`() {
        val dir = buildSyntheticDump()
        File(dir, "heart_rate_day__D-1.json").writeText("not json at all")
        copyFixture("dailyHeartRate.json", File(dir, "heart_rate_day__D-2.json"))
        val dump = ProbeDumpLoader(dir, ZoneId.of("UTC")).load()
        assertTrue(dump.days.isNotEmpty())
        assertTrue(dump.skipped["heart_rate_day__D-1.json"] != null, "malformed heart rate file should be counted as skipped")
        assertTrue(dump.failures.any { it.first == "heart_rate_day__D-1.json" }, "malformed file should record a reason")
    }

    @Test
    fun `real layout heart rate days load with object calendarDate, null bpm rows and no double count`() {
        val dir = buildSyntheticDump()
        File(dir, "heart_rate_day__D-1.json").delete()
        File(dir, "heart_rate_day__D-2.json").delete()

        File(dir, "heart_rate_day__D-1.json").writeText(heartRateDayObjectDate("2026-11-20"))
        File(dir, "heart_rate_day__D-2.json").writeText(heartRateDayStub("2026-11-19"))
        File(dir, "heart_rate_day__D-3.json").writeText(heartRateDayObjectDate("2026-11-18"))
        File(dir, "heart_rate_day.json").writeText(heartRateDayObjectDate("2026-11-20"))

        val dump = ProbeDumpLoader(dir, ZoneId.of("UTC")).load()
        val byDate = dump.days.toMap()
        val d20 = byDate[LocalDate.of(2026, 11, 20).toEpochDay()]
        val d19 = byDate[LocalDate.of(2026, 11, 19).toEpochDay()]
        val d18 = byDate[LocalDate.of(2026, 11, 18).toEpochDay()]

        assertEquals(48, d20?.heartRate?.restingHeartRate, "object calendarDate must decode")
        assertEquals(3, d20?.heartRate?.samples?.size, "the duplicate heart_rate_day.json must not add samples to D-1")
        assertNull(d19?.heartRate?.restingHeartRate, "stub day has no resting HR")
        assertEquals(0, d19?.heartRate?.samples?.size, "null-bpm rows are dropped, stub keeps no samples")
        assertEquals(48, d18?.heartRate?.restingHeartRate, "heart-rate-only day creates its own row")
        assertEquals(3, dump.days.size, "D-1, D-2 and D-3 all create rows")
        assertTrue(dump.dOffsetFallbackDays.isEmpty(), "calendarDate was present everywhere, no fallback expected")
    }

    @Test
    fun `missing calendarDate falls back to D-offset relative to newest known date`() {
        val dir = buildSyntheticDump()
        File(dir, "usersummary_daily__D-1.json").delete()
        val noDate = """{"bodyBatteryAtWakeTime": 61}"""
        File(dir, "usersummary_daily__D-2.json").writeText(noDate)

        val dump = ProbeDumpLoader(dir, ZoneId.of("UTC")).load()
        assertEquals(1, dump.dOffsetFallbackDays["usersummary"], "the D-2 file without a date must use the fallback")
        val d18 = dump.days.firstOrNull { it.first == LocalDate.of(2026, 11, 18).toEpochDay() }
        assertNotNull(d18, "fallback day must exist (newest 2026-11-20 minus D-2)")
        assertEquals(61, d18?.second?.bodyBattery?.levelAtWake)
    }

    private fun heartRateDayObjectDate(date: String): String =
        """
        {"userProfilePK": 1, "calendarDate": {"date": "$date", "localDate": "$date"}, "restingHeartRate": 48,
         "heartRateValueDescriptors": [{"key": "heartRate", "index": 0}, {"key": "timestamp", "index": 1}],
         "heartRateValues": [[48, 1763620800000], [51, 1763620860000], [47, 1763620920000]]}
        """.trimIndent()

    private fun heartRateDayStub(date: String): String =
        """
        {"calendarDate": "$date", "restingHeartRate": null,
         "heartRateValueDescriptors": [{"key": "heartRate", "index": 0}, {"key": "timestamp", "index": 1}],
         "heartRateValues": [[null, 1763534400000]]}
        """.trimIndent()

    private fun buildSyntheticDump(): File {
        val dir = Files.createTempDirectory("probe-dump-synthetic").toFile()
        copyFixture("dailySleepSummariesByDate.json", File(dir, "sleep_range.json"))
        copyFixture("hrvDailySummaries.json", File(dir, "hrv_range.json"))
        copyFixture("bodyBatteryDaily.json", File(dir, "body_battery_chk.json"))
        copyFixture("stepsDaily.json", File(dir, "steps_range.json"))
        copyFixture("stressDaily.json", File(dir, "stress_range.json"))
        copyFixture("dailyHeartRate.json", File(dir, "heart_rate_day__D-1.json"))
        copyFixture("usersummaryDaily.json", File(dir, "usersummary_daily__D-1.json"))
        copyFixture("activitiesSearch.json", File(dir, "activities.json"))
        copyFixture("heartRateZones.json", File(dir, "hr_zones.json"))
        return dir
    }

    private fun copyFixture(
        fixtureName: String,
        target: File,
    ) {
        val source = File(fixtures, fixtureName)
        if (!source.isFile) return
        source.copyTo(target, overwrite = true)
    }
}
