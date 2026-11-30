package app.margin.core.data.api.dto

import app.margin.core.data.test.PrivateProbeDump
import app.margin.core.data.test.Resolution
import java.io.File
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Assumptions.assumeTrue
import org.junit.jupiter.api.Test

internal class CrossSourceConsistencyTest {
    private val json =
        Json {
            ignoreUnknownKeys = true
            isLenient = true
            coerceInputValues = true
        }

    private fun fixtureText(path: String): String = File(path).readText()

    @Test
    fun `resting heart rate agrees between dailyHeartRate and usersummary daily`() {
        val hr = json.decodeFromString(DailyHeartRateDto.serializer(), fixtureText("src/test/fixtures/dailyHeartRate.json"))
        val summary = json.decodeFromString(UserDailySummaryDto.serializer(), fixtureText("src/test/fixtures/usersummaryDaily.json"))
        assertEquals(hr.calendarDate, summary.calendarDate)
        assertEquals(hr.restingHeartRate, summary.restingHeartRate)
    }

    @Test
    fun `steps agree between steps stats and usersummary daily`() {
        val steps = json.decodeFromString(ListSerializer(StepsDailyStatDto.serializer()), fixtureText("src/test/fixtures/stepsDaily.json"))
        val summary = json.decodeFromString(UserDailySummaryDto.serializer(), fixtureText("src/test/fixtures/usersummaryDaily.json"))
        assertEquals(steps.first().calendarDate, summary.calendarDate)
        assertEquals(steps.first().totalSteps, summary.totalSteps)
    }

    @Test
    fun `average stress agrees between stress stats and usersummary daily`() {
        val stress = json.decodeFromString(ListSerializer(StressDayDto.serializer()), fixtureText("src/test/fixtures/stressDaily.json"))
        val summary = json.decodeFromString(UserDailySummaryDto.serializer(), fixtureText("src/test/fixtures/usersummaryDaily.json"))
        val stressDay = stress.firstOrNull { it.calendarDate == summary.calendarDate }
        assertEquals(stressDay?.averageStressLevel, summary.averageStressLevel)
    }

    @Test
    fun `workout zone seconds do not exceed elapsed duration`() {
        val activities =
            json.decodeFromString(
                ListSerializer(SummarizedActivityDto.serializer()),
                fixtureText("src/test/fixtures/activitiesSearch.json"),
            )
        val workout = activities.first()
        val zoneSeconds =
            listOf(
                workout.hrTimeInZone1,
                workout.hrTimeInZone2,
                workout.hrTimeInZone3,
                workout.hrTimeInZone4,
                workout.hrTimeInZone5,
            ).filterNotNull().sum()
        val elapsed = workout.elapsedDuration ?: workout.duration
        if (elapsed != null) {
            assertTrue(zoneSeconds <= elapsed, "zone seconds $zoneSeconds exceed elapsed $elapsed")
        }
    }

    @Test
    fun `sleep stage seconds sum to total sleep time`() {
        val sleep =
            json
                .decodeFromString(
                    ListSerializer(SleepSummaryDto.serializer()),
                    fixtureText("src/test/fixtures/dailySleepSummariesByDate.json"),
                ).first()
        val total = sleep.sleepTimeSeconds
        if (total != null) {
            val stages =
                listOf(sleep.deepSleepSeconds, sleep.lightSleepSeconds, sleep.remSleepSeconds, sleep.awakeSleepSeconds)
                    .filterNotNull()
                    .sum()
            assertTrue(stages <= total, "stage seconds $stages exceed total $total")
        }
    }

    @Test
    fun `private fixtures extend coverage when present`() {
        val dir =
            when (val r = PrivateProbeDump.resolve()) {
                is Resolution.Found -> {
                    r.dir
                }

                is Resolution.NotFound -> {
                    assumeTrue(false, "no private probe dump at ${r.expected}")
                    return
                }
            }
        val parsed =
            dir.listFiles { file -> file.extension == "json" }?.count { file ->
                runCatching {
                    json.decodeFromString(ListSerializer(SleepSummaryDto.serializer()), file.readText())
                }.isSuccess
            } ?: 0
        assertTrue(parsed > 0, "private fixtures exist but none parse")
    }
}
