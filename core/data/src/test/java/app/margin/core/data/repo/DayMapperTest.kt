package app.margin.core.data.repo

import app.margin.core.data.api.dto.BodyBatteryDailyReportDto
import app.margin.core.data.api.dto.BodyBatteryValueDescriptorDto
import app.margin.core.data.api.dto.DailyHeartRateDto
import app.margin.core.data.api.dto.HeartRateZonesDto
import app.margin.core.data.api.dto.HrvSummaryDto
import app.margin.core.data.api.dto.SleepSummaryDto
import app.margin.core.data.api.dto.SummarizedActivityDto
import app.margin.core.data.db.DayEntity
import app.margin.core.data.db.WorkoutEntity
import app.margin.core.domain.model.HabitEntry
import app.margin.core.domain.model.JournalDay
import app.margin.core.domain.model.JournalHabit
import java.time.LocalDate
import java.time.ZoneId
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test

internal class DayMapperTest {
    private val zone = ZoneId.of("UTC")

    @Test
    fun `sleep dto maps to entity fields`() {
        val dto =
            SleepSummaryDto(
                calendarDate = "2026-11-20",
                sleepTimeSeconds = 27300,
                deepSleepSeconds = 5400,
                remSleepSeconds = 6300,
                sleepNeed =
                    app.margin.core.data.api.dto
                        .SleepNeedDto(calendarDate = "2026-11-20", baseline = 28200, actual = 27300),
                averageRespirationValue = 14.2,
            )
        val entity = DayMapper.sleepEntityFromDto(LocalDate.parse("2026-11-20"), dto, existing = null)
        assertEquals(LocalDate.parse("2026-11-20").toEpochDay(), entity.dateEpochDay)
        assertEquals(27300, entity.sleepTotalSeconds)
        assertEquals(5400, entity.sleepDeepSeconds)
        assertEquals(6300, entity.sleepRemSeconds)
        assertEquals(27300, entity.sleepNeedSeconds)
        assertEquals(14.2, entity.sleepAvgRespiration)
    }

    @Test
    fun `sleep dto preserves existing entity fields`() {
        val existing = DayEntity.blank(LocalDate.parse("2026-11-20").toEpochDay()).copy(steps = 5000)
        val dto = SleepSummaryDto(calendarDate = "2026-11-20", sleepTimeSeconds = 100)
        val entity = DayMapper.sleepEntityFromDto(LocalDate.parse("2026-11-20"), dto, existing)
        assertEquals(5000, entity.steps)
        assertEquals(100, entity.sleepTotalSeconds)
    }

    @Test
    fun `sleep need in minutes is converted to seconds`() {
        val dto =
            SleepSummaryDto(
                calendarDate = "2026-11-20",
                sleepTimeSeconds = 27300,
                sleepNeed =
                    app.margin.core.data.api.dto
                        .SleepNeedDto(calendarDate = "2026-11-20", baseline = 480, actual = 455),
            )
        val entity = DayMapper.sleepEntityFromDto(LocalDate.parse("2026-11-20"), dto, existing = null)
        assertEquals(455 * 60, entity.sleepNeedSeconds)
        assertEquals(480 * 60, DayMapper.sleepNeedToSeconds(480))
        assertEquals(27300, DayMapper.sleepNeedToSeconds(27300))
    }

    @Test
    fun `hrv fields map from dto`() {
        val dto =
            HrvSummaryDto(
                calendarDate = "2026-11-20",
                lastNightAvg = 61,
                weeklyAvg = 54,
                baseline =
                    app.margin.core.data.api.dto
                        .HrvBaselineDto(balancedUpper = 63),
                status = "BALANCED",
            )
        val fields = DayMapper.hrvFieldsFromDto(dto)
        assertEquals(61, fields.lastNightAvg)
        assertEquals(54, fields.weeklyAvg)
        assertEquals(63, fields.balancedUpper)
        assertEquals("BALANCED", fields.status)
    }

    @Test
    fun `body battery maps through descriptors in any column order`() {
        val dto =
            BodyBatteryDailyReportDto(
                date = "2026-11-20",
                bodyBatteryValuesArray =
                    buildJsonArray {
                        add(
                            buildJsonArray {
                                add(JsonPrimitive(38))
                                add(JsonPrimitive(100L))
                            },
                        )
                        add(
                            buildJsonArray {
                                add(JsonPrimitive(55))
                                add(JsonPrimitive(200L))
                            },
                        )
                    },
                bodyBatteryValueDescriptorDTOList =
                    listOf(
                        BodyBatteryValueDescriptorDto(
                            bodyBatteryValueDescriptorIndex = 0,
                            bodyBatteryValueDescriptorKey = "bodyBatteryLevel",
                        ),
                        BodyBatteryValueDescriptorDto(bodyBatteryValueDescriptorIndex = 1, bodyBatteryValueDescriptorKey = "timestamp"),
                    ),
            )
        val (seriesJson, lastLevel) = DayMapper.bodyBatteryFieldsFromDto(dto)
        assertNotNull(seriesJson)
        assertEquals(55, lastLevel)
    }

    @Test
    fun `heart rate maps through descriptors`() {
        val dto =
            DailyHeartRateDto(
                calendarDate = "2026-11-20",
                restingHeartRate = 48,
                heartRateValueDescriptors =
                    listOf(
                        DailyHeartRateDto.HeartRateValueDescriptorDto(key = "directHeartRate", index = 0),
                        DailyHeartRateDto.HeartRateValueDescriptorDto(key = "heartRate", index = 1),
                        DailyHeartRateDto.HeartRateValueDescriptorDto(key = "timestamp", index = 2),
                    ),
                heartRateValues =
                    buildJsonArray {
                        add(
                            buildJsonArray {
                                add(JsonPrimitive(165))
                                add(JsonPrimitive(48))
                                add(JsonPrimitive(1763620800000L))
                            },
                        )
                    },
            )
        val (resting, samplesJson) = DayMapper.heartRateFieldsFromDto(dto)
        assertEquals(48, resting)
        assertNotNull(samplesJson)
    }

    @Test
    fun `workout with missing zone data is dropped`() {
        val dto = SummarizedActivityDto(activityId = 1L, beginTimestamp = 1763654400000L)
        assertNull(WorkoutMapper.workoutEntityFromDto(dto, zone))
    }

    @Test
    fun `workout falls back to gmt start time when epoch is null`() {
        val dto =
            SummarizedActivityDto(
                activityId = 1L,
                beginTimestamp = null,
                startTimeGMT = "2026-11-20T12:30:00",
                duration = 2580.0,
                hrTimeInZone1 = 420.0,
                hrTimeInZone2 = 780.0,
                hrTimeInZone3 = 900.0,
                hrTimeInZone4 = 360.0,
                hrTimeInZone5 = 120.0,
            )
        val entity = WorkoutMapper.workoutEntityFromDto(dto, zone)
        assertNotNull(entity)
        assertEquals(1795177800000L, entity?.beginTimestampMillis)
    }

    @Test
    fun `zone floors map from dto`() {
        val dto =
            HeartRateZonesDto(
                sport = "DEFAULT",
                zone1Floor = 92,
                zone2Floor = 111,
                zone3Floor = 130,
                zone4Floor = 148,
                zone5Floor = 167,
                maxHeartRateUsed = 185,
                restingHeartRateUsed = 48,
            )
        val entity = WorkoutMapper.zoneFloorsEntityFromDto(LocalDate.parse("2026-11-20"), listOf(dto))
        assertNotNull(entity)
        assertEquals(LocalDate.parse("2026-11-20").toEpochDay(), entity?.dateEpochDay)
    }

    @Test
    fun `zone floors pick the DEFAULT sport entry over the first entry`() {
        val run =
            HeartRateZonesDto(
                sport = "RUNNING",
                zone1Floor = 100,
                zone2Floor = 120,
                zone3Floor = 140,
                zone4Floor = 160,
                zone5Floor = 180,
                maxHeartRateUsed = 195,
                restingHeartRateUsed = 50,
            )
        val default =
            HeartRateZonesDto(
                sport = "DEFAULT",
                zone1Floor = 92,
                zone2Floor = 111,
                zone3Floor = 130,
                zone4Floor = 148,
                zone5Floor = 167,
                maxHeartRateUsed = 185,
                restingHeartRateUsed = 48,
            )
        val entity = WorkoutMapper.zoneFloorsEntityFromDto(LocalDate.parse("2026-11-20"), listOf(run, default))
        assertNotNull(entity)
        assertEquals(185, entity?.maxHeartRate)
    }

    @Test
    fun `zone floors fall back to the first entry without a DEFAULT sport`() {
        val run =
            HeartRateZonesDto(
                sport = "RUNNING",
                zone1Floor = 100,
                zone2Floor = 120,
                zone3Floor = 140,
                zone4Floor = 160,
                zone5Floor = 180,
                maxHeartRateUsed = 195,
                restingHeartRateUsed = 50,
            )
        val entity = WorkoutMapper.zoneFloorsEntityFromDto(LocalDate.parse("2026-11-20"), listOf(run))
        assertNotNull(entity)
        assertEquals(195, entity?.maxHeartRate)
    }

    @Test
    fun `workouts under three minutes are dropped`() {
        val dto =
            SummarizedActivityDto(
                activityId = 1L,
                beginTimestamp = 1763654400000L,
                duration = 179.0,
                hrTimeInZone1 = 60.0,
                hrTimeInZone2 = 60.0,
                hrTimeInZone3 = 59.0,
                hrTimeInZone4 = 0.0,
                hrTimeInZone5 = 0.0,
            )
        assertNull(WorkoutMapper.workoutEntityFromDto(dto, zone))
    }

    @Test
    fun `workouts whose zone sum exceeds the duration are dropped`() {
        val dto =
            SummarizedActivityDto(
                activityId = 1L,
                beginTimestamp = 1763654400000L,
                duration = 600.0,
                hrTimeInZone1 = 300.0,
                hrTimeInZone2 = 300.0,
                hrTimeInZone3 = 100.0,
                hrTimeInZone4 = 0.0,
                hrTimeInZone5 = 0.0,
            )
        assertNull(WorkoutMapper.workoutEntityFromDto(dto, zone))
    }

    @Test
    fun `journal round trips through entity`() {
        val entry =
            JournalDay(
                calendarDate =
                    app.margin.core.domain.model
                        .LocalDate(LocalDate.parse("2026-11-20").toEpochDay()),
                entries = mapOf(JournalHabit.ALCOHOL to HabitEntry(logged = true, quantity = 2)),
                morningRating = 3,
            )
        val entity = EntityMapper.journalEntityFromDomain(entry)
        val roundTrip = EntityMapper.journalDayFromEntity(entity)
        assertEquals(entry, roundTrip)
    }

    @Test
    fun `entity maps to domain day metrics`() {
        val date = LocalDate.parse("2026-11-20")
        val entity = dayEntity(date)
        val metrics = EntityMapper.toDomain(entity, emptyList(), zones = null)
        assertEquals(27300, metrics.sleep?.totalSleepSeconds)
        assertEquals(5400, metrics.sleep?.deepSleepSeconds)
        assertEquals(6300, metrics.sleep?.remSleepSeconds)
        assertEquals(61, metrics.hrv?.lastNightAvgMs)
        assertEquals(48, metrics.heartRate?.restingHeartRate)
        assertEquals(68, metrics.bodyBattery?.levelAtWake)
        assertEquals(8402, metrics.steps)
    }

    @Test
    fun `workout entity maps to domain workout`() {
        val date = LocalDate.parse("2026-11-20")
        val workout = workoutEntity(date)
        val metrics = EntityMapper.toDomain(DayEntity.blank(date.toEpochDay()), listOf(workout), zones = null)
        assertEquals(1, metrics.workouts.size)
        assertEquals(
            5,
            metrics.workouts
                .first()
                .secondsInZone.size,
        )
        assertEquals(
            420,
            metrics.workouts
                .first()
                .secondsInZone
                .first(),
        )
        assertEquals(1763654400000L, metrics.workouts.first().beginTimestampMillis)
    }

    private fun dayEntity(date: LocalDate): DayEntity =
        DayEntity
            .blank(date.toEpochDay())
            .copy(
                sleepTotalSeconds = 27300,
                sleepDeepSeconds = 5400,
                sleepRemSeconds = 6300,
                hrvLastNightAvgMs = 61,
                restingHeartRate = 48,
                bodyBatteryAtWake = 68,
                steps = 8402,
            )

    private fun workoutEntity(date: LocalDate): WorkoutEntity =
        WorkoutEntity(
            activityId = 1L,
            dateEpochDay = date.toEpochDay(),
            name = "Run",
            beginTimestampMillis = 1763654400000L,
            durationSeconds = 2580.0,
            elapsedDurationSeconds = 2640.0,
            zoneSecondsJson =
                app.margin.core.data.db
                    .encodeIntList(listOf(420, 780, 900, 360, 120)),
            trainingLoad = 112.4,
            aerobicTrainingEffect = 3.2,
            anaerobicTrainingEffect = 1.1,
            bodyBatteryDrain = -31,
        )
}
