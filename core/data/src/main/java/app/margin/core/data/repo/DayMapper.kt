package app.margin.core.data.repo

import app.margin.core.data.api.dto.BodyBatteryDailyReportDto
import app.margin.core.data.api.dto.BodyBatteryValueDescriptorDto
import app.margin.core.data.api.dto.DailyHeartRateDto
import app.margin.core.data.api.dto.GmtTimestamps
import app.margin.core.data.api.dto.HeartRateZonesDto
import app.margin.core.data.api.dto.HrvSummaryDto
import app.margin.core.data.api.dto.SleepSummaryDto
import app.margin.core.data.api.dto.SummarizedActivityDto
import app.margin.core.data.db.DayEntity
import app.margin.core.data.db.TimedSampleData
import app.margin.core.data.db.WorkoutEntity
import app.margin.core.data.db.ZoneFloorsEntity
import app.margin.core.data.db.encodeIntList
import app.margin.core.data.db.encodeSamples
import app.margin.core.data.db.encodeScoreComponents
import app.margin.core.data.db.encodeZoneFloors
import app.margin.core.domain.model.LocalDate
import java.time.Instant
import java.time.ZoneId
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject

internal object DayMapper {
    fun sleepEntityFromDto(
        date: java.time.LocalDate,
        dto: SleepSummaryDto,
        existing: DayEntity?,
    ): DayEntity {
        val domainDate = LocalDate(date.toEpochDay())
        val base = existing ?: DayEntity.blank(domainDate.epochDay)
        return base.copy(
            sleepTotalSeconds = dto.sleepTimeSeconds,
            sleepDeepSeconds = dto.deepSleepSeconds,
            sleepRemSeconds = dto.remSleepSeconds,
            sleepLightSeconds = dto.lightSleepSeconds,
            sleepAwakeSeconds = dto.awakeSleepSeconds,
            sleepNeedSeconds = dto.sleepNeed?.actual?.let(::sleepNeedToSeconds),
            sleepScoreComponentsJson = encodeScoreComponents(extractSleepScoreValues(dto.sleepScores)),
            sleepAvgRespiration = dto.averageRespirationValue,
            sleepAvgHeartRate = dto.avgHeartRate,
            sleepAvgStress = dto.avgSleepStress,
            sleepAwakeCount = dto.awakeCount,
            sleepStartEpochMillis = dto.sleepStartEpochMillis,
            sleepEndEpochMillis = dto.sleepEndEpochMillis,
        )
    }

    private fun extractSleepScoreValues(scores: JsonObject?): Map<String, Int> {
        if (scores == null) return emptyMap()
        return scores
            .mapNotNull { (key, value) ->
                val obj = value as? JsonObject ?: return@mapNotNull null
                val v = obj["value"]?.toString()?.toIntOrNull() ?: return@mapNotNull null
                key to v
            }.toMap()
    }

    fun hrvFieldsFromDto(dto: HrvSummaryDto): HrvFields =
        HrvFields(
            lastNightAvg = dto.lastNightAvg,
            weeklyAvg = dto.weeklyAvg,
            balancedLow = dto.baseline?.balancedLow,
            balancedUpper = dto.baseline?.balancedUpper,
            status = dto.status,
        )

    data class HrvFields(
        val lastNightAvg: Int?,
        val weeklyAvg: Int?,
        val balancedLow: Int?,
        val balancedUpper: Int?,
        val status: String?,
    )

    data class BodyBatteryFields(
        val seriesJson: String?,
        val levelAtSleep: Int?,
        val sampleCount: Int,
    )

    data class HeartRateFields(
        val restingHeartRate: Int?,
        val samplesJson: String?,
        val sampleCount: Int,
        val bpmValues: List<Int>,
    )

    fun bodyBatteryFieldsFromDto(dto: BodyBatteryDailyReportDto): Pair<String?, Int?> {
        val fields = bodyBatteryDetailsFromDto(dto)
        return fields.seriesJson to fields.levelAtSleep
    }

    fun bodyBatteryDetailsFromDto(dto: BodyBatteryDailyReportDto): BodyBatteryFields {
        val descriptors = dto.bodyBatteryValueDescriptorDTOList
        val tsIndex = descriptorIndex(descriptors, "timestamp") ?: return BodyBatteryFields(null, null, 0)
        val levelIndex = descriptorIndex(descriptors, "bodyBatteryLevel") ?: return BodyBatteryFields(null, null, 0)
        val series =
            dto.bodyBatteryValuesArray.mapNotNull { row ->
                val entries = row as? JsonArray ?: return@mapNotNull null
                val ts = entries.getOrNull(tsIndex)?.toString()?.toLongOrNull() ?: return@mapNotNull null
                val level = entries.getOrNull(levelIndex)?.toString()?.toIntOrNull() ?: return@mapNotNull null
                TimedSampleData(ts, level)
            }
        return BodyBatteryFields(encodeSamples(series), series.lastOrNull()?.value, series.size)
    }

    fun heartRateFieldsFromDto(dto: DailyHeartRateDto): Pair<Int?, String?> {
        val fields = heartRateDetailsFromDto(dto)
        return fields.restingHeartRate to fields.samplesJson
    }

    fun heartRateDetailsFromDto(dto: DailyHeartRateDto): HeartRateFields {
        val tsIndex = dto.heartRateValueDescriptors.firstOrNull { it.key.equals("timestamp", ignoreCase = true) }?.index
        val bpmIndex = dto.heartRateValueDescriptors.firstOrNull { it.key.equals("heartRate", ignoreCase = true) }?.index
        if (tsIndex == null || bpmIndex == null) {
            return HeartRateFields(dto.restingHeartRate, null, 0, emptyList())
        }
        val samples =
            dto.heartRateValues.mapNotNull { row ->
                val entries = row as? JsonArray ?: return@mapNotNull null
                val ts = entries.getOrNull(tsIndex)?.toString()?.toLongOrNull() ?: return@mapNotNull null
                val bpm = entries.getOrNull(bpmIndex)?.toString()?.toIntOrNull() ?: return@mapNotNull null
                TimedSampleData(ts, bpm)
            }
        return HeartRateFields(
            restingHeartRate = dto.restingHeartRate,
            samplesJson = encodeSamples(samples),
            sampleCount = samples.size,
            bpmValues = samples.map { it.value },
        )
    }

    fun sleepNeedToSeconds(raw: Int): Int {
        if (raw <= 0) return raw
        return if (raw < SLEEP_NEED_MINUTES_INDICATOR) raw * SECONDS_PER_MINUTE else raw
    }

    private fun descriptorIndex(
        descriptors: List<BodyBatteryValueDescriptorDto>,
        key: String,
    ): Int? = descriptors.firstOrNull { it.bodyBatteryValueDescriptorKey == key }?.bodyBatteryValueDescriptorIndex

    const val ZONE_COUNT = 5
    const val SECONDS_PER_MINUTE = 60
    const val SLEEP_NEED_MINUTES_INDICATOR = 1440
}

internal object WorkoutMapper {
    fun workoutEntityFromDto(
        dto: SummarizedActivityDto,
        zone: ZoneId,
    ): WorkoutEntity? {
        val beginMillis = GmtTimestamps.parseOr(dto.startTimeGMT, dto.beginTimestamp) ?: return null
        val zones = zoneSeconds(dto) ?: return null
        if (!workoutIsScorable(dto, zones)) return null
        val date = Instant.ofEpochMilli(beginMillis).atZone(zone).toLocalDate()
        return WorkoutEntity(
            activityId = dto.activityId ?: return null,
            dateEpochDay = date.toEpochDay(),
            name = dto.activityName,
            beginTimestampMillis = beginMillis,
            durationSeconds = dto.duration,
            elapsedDurationSeconds = dto.elapsedDuration,
            zoneSecondsJson = encodeIntList(zones),
            trainingLoad = dto.activityTrainingLoad,
            aerobicTrainingEffect = dto.aerobicTrainingEffect,
            anaerobicTrainingEffect = dto.anaerobicTrainingEffect,
            bodyBatteryDrain = dto.differenceBodyBattery,
        )
    }

    private fun zoneSeconds(dto: SummarizedActivityDto): List<Int>? {
        val zones =
            listOfNotNull(
                dto.hrTimeInZone1,
                dto.hrTimeInZone2,
                dto.hrTimeInZone3,
                dto.hrTimeInZone4,
                dto.hrTimeInZone5,
            ).map { it.toInt() }
        return zones.takeIf { it.size == DayMapper.ZONE_COUNT }
    }

    private fun workoutIsScorable(
        dto: SummarizedActivityDto,
        zones: List<Int>,
    ): Boolean {
        val duration = dto.elapsedDuration ?: dto.duration ?: return false
        if (duration < MIN_WORKOUT_SECONDS) return false
        return zones.sum() <= duration
    }

    fun zoneFloorsEntityFromDto(
        date: java.time.LocalDate,
        dtos: List<HeartRateZonesDto>,
    ): ZoneFloorsEntity? {
        val dto = pickDefaultSport(dtos) ?: return null
        val floors =
            listOfNotNull(
                dto.zone1Floor,
                dto.zone2Floor,
                dto.zone3Floor,
                dto.zone4Floor,
                dto.zone5Floor,
            )
        if (floors.size != DayMapper.ZONE_COUNT) return null
        return ZoneFloorsEntity(
            dateEpochDay = date.toEpochDay(),
            floorsJson = encodeZoneFloors(floors),
            maxHeartRate = dto.maxHeartRateUsed,
            restingHeartRate = dto.restingHeartRateUsed,
        )
    }

    private fun pickDefaultSport(dtos: List<HeartRateZonesDto>): HeartRateZonesDto? =
        dtos.firstOrNull { it.sport == DEFAULT_SPORT } ?: dtos.firstOrNull()

    const val MIN_WORKOUT_SECONDS = 180.0
    const val DEFAULT_SPORT = "DEFAULT"
}
