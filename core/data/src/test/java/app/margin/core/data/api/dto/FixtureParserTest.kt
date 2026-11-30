package app.margin.core.data.api.dto

import app.margin.core.data.api.DecodeOutcome
import app.margin.core.data.api.GarminJson
import java.io.File
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

internal class FixtureParserTest {
    private val json =
        Json {
            ignoreUnknownKeys = true
            isLenient = true
            coerceInputValues = true
        }

    private fun fixture(name: String): String = File("src/test/fixtures/$name").readText()

    @Test
    fun `sleep summaries fixture parses`() {
        val dtos = json.decodeFromString(ListSerializer(SleepSummaryDto.serializer()), fixture("dailySleepSummariesByDate.json"))
        assertEquals(1, dtos.size)
        val sleep = dtos.first()
        assertEquals("2026-11-20", sleep.calendarDate)
        assertEquals(27300, sleep.sleepTimeSeconds)
        assertEquals(5400, sleep.deepSleepSeconds)
        assertEquals(6300, sleep.remSleepSeconds)
        assertEquals(14.2, sleep.averageRespirationValue)
        assertEquals(27300, sleep.sleepNeed?.actual)
        assertEquals(28200, sleep.sleepNeed?.baseline)
    }

    @Test
    fun `hrv daily summaries fixture parses`() {
        val dto = json.decodeFromString(HrvDailySummaryListDto.serializer(), fixture("hrvDailySummaries.json"))
        assertEquals(1, dto.hrvSummaries.size)
        val hrv = dto.hrvSummaries.first()
        assertEquals("2026-11-20", hrv.calendarDate)
        assertEquals(61, hrv.lastNightAvg)
        assertEquals(54, hrv.weeklyAvg)
        assertEquals(63, hrv.baseline?.balancedUpper)
        assertEquals("BALANCED", hrv.status)
    }

    @Test
    fun `usersummary daily fixture parses`() {
        val dto = json.decodeFromString(UserDailySummaryDto.serializer(), fixture("usersummaryDaily.json"))
        assertEquals("2026-11-20", dto.calendarDate)
        assertEquals(68, dto.bodyBatteryAtWakeTime)
        assertEquals(42, dto.bodyBatteryDuringSleep)
        assertEquals(8402, dto.totalSteps)
        assertEquals(27, dto.averageStressLevel)
        assertEquals(48, dto.restingHeartRate)
    }

    @Test
    fun `daily heart rate fixture parses through descriptors`() {
        val dto = json.decodeFromString(DailyHeartRateDto.serializer(), fixture("dailyHeartRate.json"))
        assertEquals(48, dto.restingHeartRate)
        val tsIndex = dto.heartRateValueDescriptors.first { it.key == "timestamp" }.index
        val bpmIndex = dto.heartRateValueDescriptors.first { it.key == "heartRate" }.index
        assertEquals(2, tsIndex)
        assertEquals(1, bpmIndex)
        assertTrue(dto.heartRateValues.size >= 3)
    }

    @Test
    fun `body battery fixture parses through descriptors`() {
        val dtos = json.decodeFromString(ListSerializer(BodyBatteryDailyReportDto.serializer()), fixture("bodyBatteryDaily.json"))
        assertEquals(1, dtos.size)
        val report = dtos.first()
        assertEquals("2026-11-20", report.date)
        val levelIndex =
            report.bodyBatteryValueDescriptorDTOList
                .first {
                    it.bodyBatteryValueDescriptorKey == "bodyBatteryLevel"
                }.bodyBatteryValueDescriptorIndex
        assertEquals(0, levelIndex)
        assertTrue(report.bodyBatteryValuesArray.size >= 3)
    }

    @Test
    fun `heart rate zones fixture parses`() {
        val dto = json.decodeFromString(HeartRateZonesDto.serializer(), fixture("heartRateZones.json"))
        assertEquals(92, dto.zone1Floor)
        assertEquals(167, dto.zone5Floor)
        assertEquals(185, dto.maxHeartRateUsed)
        assertEquals(48, dto.restingHeartRateUsed)
    }

    @Test
    fun `steps daily fixture parses`() {
        val dtos = json.decodeFromString(ListSerializer(StepsDailyStatDto.serializer()), fixture("stepsDaily.json"))
        assertEquals(1, dtos.size)
        assertEquals("2026-11-20", dtos.first().calendarDate)
        assertEquals(8402, dtos.first().totalSteps)
    }

    @Test
    fun `stress daily fixture parses as a bare list`() {
        val days = json.decodeFromString(ListSerializer(StressDayDto.serializer()), fixture("stressDaily.json"))
        val entry = days.firstOrNull { it.calendarDate == "2026-11-20" }
        assertNotNull(entry)
        assertEquals(27, entry?.averageStressLevel)
    }

    @Test
    fun `stress daily tolerates a day missing values, unknown keys and nulls`() {
        val payload =
            """
            [
              {"calendarDate": "2026-11-20"},
              {"calendarDate": "2026-11-21", "values": {"overallStressLevel": 40, "restStressDuration": 30000, "unknownKey": 7}},
              {"calendarDate": "2026-11-22", "values": {"overallStressLevel": null}},
              {"calendarDate": "2026-11-23", "values": {"avgLevel": 33}},
              {"values": {"overallStressLevel": 10}}
            ]
            """.trimIndent()
        val days = json.decodeFromString(ListSerializer(StressDayDto.serializer()), payload)
        assertEquals(5, days.size)
        assertNull(days[0].averageStressLevel)
        assertEquals(40, days[1].averageStressLevel)
        assertNull(days[2].averageStressLevel)
        assertEquals(33, days[3].averageStressLevel)
        assertNull(days[4].calendarDate)
    }

    @Test
    fun `v2 daily summaries accepts wrapped data and bare list`() {
        val wrapped = json.decodeFromString(UserDailySummaryV2ListDto.serializer(), fixture("dailySummariesV2.json"))
        assertEquals(1, wrapped.days.size)
        val day = wrapped.days.first()
        assertEquals("2026-11-20", day.calendarDate)
        assertEquals(49, day.heartRate?.restingValue)
        assertEquals(28, day.stress?.avgLevel)
        assertEquals(64, day.bodyBattery?.chargedValue)

        val bare = json.decodeFromString(UserDailySummaryV2ListDto.serializer(), fixture("stressDaily.json"))
        assertTrue(bare.days.isEmpty() || bare.days.all { it.heartRate == null && it.stress == null })
    }

    @Test
    fun `v2 daily summaries accepts an empty object as an empty day list`() {
        val outcome = GarminJson.decode(UserDailySummaryV2ListDto.serializer(), "{}")
        assertTrue(outcome is DecodeOutcome.Decoded)
        assertTrue((outcome as DecodeOutcome.Decoded).value.days.isEmpty())
    }

    @Test
    fun `v2 daily summaries accept a wrapped empty data array`() {
        val outcome = GarminJson.decode(UserDailySummaryV2ListDto.serializer(), """{"data": []}""")
        assertTrue(outcome is DecodeOutcome.Decoded)
        assertTrue((outcome as DecodeOutcome.Decoded).value.days.isEmpty())
    }

    @Test
    fun `v2 daily summaries reject an object with other content but no data array`() {
        val outcome = GarminJson.decode(UserDailySummaryV2ListDto.serializer(), """{"error": "quota"}""")
        assertTrue(outcome is DecodeOutcome.Failed)
        val reason = (outcome as DecodeOutcome.Failed).reason
        assertTrue(reason.contains("object without data array"), "reason: $reason")
        assertTrue(!reason.contains("quota"), "reason must not echo values: $reason")
        assertTrue(reason.length <= 160, "reason must stay one line: $reason")
    }

    @Test
    fun `v2 daily summaries reject a data null wrapper`() {
        val outcome = GarminJson.decode(UserDailySummaryV2ListDto.serializer(), """{"data": null}""")
        assertTrue(outcome is DecodeOutcome.Failed)
    }

    @Test
    fun `v2 daily summaries reject a primitive body`() {
        val outcome = GarminJson.decode(UserDailySummaryV2ListDto.serializer(), """"unavailable"""")
        assertTrue(outcome is DecodeOutcome.Failed)
    }

    @Test
    fun `heart rate day accepts calendarDate as string and as object`() {
        val text = fixture("dailyHeartRate.json")
        val asString = json.decodeFromString(DailyHeartRateDto.serializer(), text)
        assertEquals("2026-11-20", asString.calendarDate)
        assertEquals(48, asString.restingHeartRate)

        val objectForm =
            """
            {"calendarDate": {"date": "2026-11-21", "localDate": "2026-11-21"}, "restingHeartRate": 50,
             "heartRateValueDescriptors": [{"key": "heartRate", "index": 0}, {"key": "timestamp", "index": 1}],
             "heartRateValues": [[52, 1763620800000], [null, 1763620860000]]}
            """.trimIndent()
        val asObject = json.decodeFromString(DailyHeartRateDto.serializer(), objectForm)
        assertEquals("2026-11-21", asObject.calendarDate)
        assertEquals(50, asObject.restingHeartRate)
    }

    @Test
    fun `hr zones accept a single object and a list`() {
        val single = json.decodeFromString(SingleOrListSerializer(HeartRateZonesDto.serializer()), fixture("heartRateZones.json"))
        assertEquals(1, single.size)
        assertEquals(92, single.first().zone1Floor)
        val list = json.decodeFromString(SingleOrListSerializer(HeartRateZonesDto.serializer()), "[" + fixture("heartRateZones.json") + "]")
        assertEquals(1, list.size)
        assertEquals(92, list.first().zone1Floor)
    }

    @Test
    fun `activities search fixture parses zone seconds`() {
        val dtos = json.decodeFromString(ListSerializer(SummarizedActivityDto.serializer()), fixture("activitiesSearch.json"))
        assertEquals(1, dtos.size)
        val activity = dtos.first()
        assertEquals(9876543210L, activity.activityId)
        assertEquals(1763654400000L, activity.beginTimestamp)
        assertEquals(3.2, activity.aerobicTrainingEffect)
        assertEquals(420.0, activity.hrTimeInZone1)
        assertEquals(120.0, activity.hrTimeInZone5)
    }
}
