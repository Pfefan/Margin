package app.margin.core.data.api.dto

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject

@Serializable
internal data class SleepSummaryDto(
    @Serializable(with = LenientLongSerializer::class) val id: Long? = null,
    @Serializable(with = CalendarDateStringSerializer::class) val calendarDate: String? = null,
    @Serializable(with = LenientIntSerializer::class) val sleepTimeSeconds: Int? = null,
    @Serializable(with = LenientIntSerializer::class) val napTimeSeconds: Int? = null,
    val sleepStartTimestampGMT: JsonElement? = null,
    val sleepEndTimestampGMT: JsonElement? = null,
    @Serializable(with = LenientIntSerializer::class) val deepSleepSeconds: Int? = null,
    @Serializable(with = LenientIntSerializer::class) val lightSleepSeconds: Int? = null,
    @Serializable(with = LenientIntSerializer::class) val remSleepSeconds: Int? = null,
    @Serializable(with = LenientIntSerializer::class) val awakeSleepSeconds: Int? = null,
    @Serializable(with = LenientIntSerializer::class) val unmeasurableSleepSeconds: Int? = null,
    @Serializable(with = LenientDoubleSerializer::class) val averageSpO2Value: Double? = null,
    @Serializable(with = LenientDoubleSerializer::class) val averageRespirationValue: Double? = null,
    @Serializable(with = LenientIntSerializer::class) val awakeCount: Int? = null,
    @Serializable(with = LenientDoubleSerializer::class) val avgSleepStress: Double? = null,
    @Serializable(with = LenientDoubleSerializer::class) val avgHeartRate: Double? = null,
    val sleepScores: JsonObject? = null,
    val sleepNeed: SleepNeedDto? = null,
) {
    val sleepStartEpochMillis: Long? get() = sleepStartTimestampGMT.asEpochMillis()
    val sleepEndEpochMillis: Long? get() = sleepEndTimestampGMT.asEpochMillis()
}

@Serializable
internal data class SleepNeedDto(
    @Serializable(with = CalendarDateStringSerializer::class) val calendarDate: String? = null,
    @Serializable(with = LenientIntSerializer::class) val baseline: Int? = null,
    @Serializable(with = LenientIntSerializer::class) val actual: Int? = null,
)

@Serializable
internal data class HrvDailySummaryListDto(
    val hrvSummaries: List<HrvSummaryDto> = emptyList(),
    @Serializable(with = LenientLongSerializer::class) val userProfilePk: Long? = null,
)

@Serializable
internal data class HrvSummaryDto(
    @Serializable(with = CalendarDateStringSerializer::class) val calendarDate: String? = null,
    @Serializable(with = LenientIntSerializer::class) val weeklyAvg: Int? = null,
    @Serializable(with = LenientIntSerializer::class) val lastNightAvg: Int? = null,
    @Serializable(with = LenientIntSerializer::class) val lastNight5MinHigh: Int? = null,
    val baseline: HrvBaselineDto? = null,
    val status: String? = null,
)

@Serializable
internal data class HrvBaselineDto(
    @Serializable(with = LenientIntSerializer::class) val lowUpper: Int? = null,
    @Serializable(with = LenientIntSerializer::class) val balancedLow: Int? = null,
    @Serializable(with = LenientIntSerializer::class) val balancedUpper: Int? = null,
    @Serializable(with = LenientDoubleSerializer::class) val markerValue: Double? = null,
)

@Serializable
internal data class DailyHeartRateDto(
    @Serializable(with = CalendarDateStringSerializer::class) val calendarDate: String? = null,
    @Serializable(with = LenientIntSerializer::class) val restingHeartRate: Int? = null,
    @Serializable(with = LenientIntSerializer::class) val maxHeartRate: Int? = null,
    @Serializable(with = LenientIntSerializer::class) val minHeartRate: Int? = null,
    @Serializable(with = LenientIntSerializer::class) val lastSevenDaysAvgRestingHeartRate: Int? = null,
    val heartRateValueDescriptors: List<HeartRateValueDescriptorDto> = emptyList(),
    val heartRateValues: JsonArray = JsonArray(emptyList()),
) {
    @Serializable
    data class HeartRateValueDescriptorDto(
        val key: String? = null,
        @Serializable(with = LenientIntSerializer::class) val index: Int? = null,
    )
}

@Serializable
internal data class BodyBatteryDailyReportDto(
    @Serializable(with = CalendarDateStringSerializer::class) val date: String? = null,
    @Serializable(with = LenientIntSerializer::class) val charged: Int? = null,
    @Serializable(with = LenientIntSerializer::class) val drained: Int? = null,
    val startTimestampGMT: JsonElement? = null,
    val endTimestampGMT: JsonElement? = null,
    val bodyBatteryValuesArray: JsonArray = JsonArray(emptyList()),
    val bodyBatteryValueDescriptorDTOList: List<BodyBatteryValueDescriptorDto> = emptyList(),
)

@Serializable
internal data class BodyBatteryValueDescriptorDto(
    @Serializable(with = LenientIntSerializer::class) val bodyBatteryValueDescriptorIndex: Int? = null,
    val bodyBatteryValueDescriptorKey: String? = null,
)

@Serializable
internal data class UserDailySummaryDto(
    @Serializable(with = CalendarDateStringSerializer::class) val calendarDate: String? = null,
    @Serializable(with = LenientIntSerializer::class) val restingHeartRate: Int? = null,
    @Serializable(with = LenientIntSerializer::class) val minHeartRate: Int? = null,
    @Serializable(with = LenientIntSerializer::class) val maxHeartRate: Int? = null,
    @Serializable(with = LenientIntSerializer::class) val bodyBatteryAtWakeTime: Int? = null,
    @Serializable(with = LenientIntSerializer::class) val bodyBatteryDuringSleep: Int? = null,
    @Serializable(with = LenientIntSerializer::class) val bodyBatteryHighestValue: Int? = null,
    @Serializable(with = LenientIntSerializer::class) val bodyBatteryLowestValue: Int? = null,
    @Serializable(with = LenientIntSerializer::class) val bodyBatteryMostRecentValue: Int? = null,
    @Serializable(with = LenientDoubleSerializer::class) val avgWakingRespirationValue: Double? = null,
    @Serializable(with = LenientIntSerializer::class) val totalSteps: Int? = null,
    @Serializable(with = LenientIntSerializer::class) val averageStressLevel: Int? = null,
    val includesWellnessData: Boolean? = null,
)

@Serializable
internal data class StepsDailyStatDto(
    @Serializable(with = CalendarDateStringSerializer::class) val calendarDate: String? = null,
    @Serializable(with = LenientIntSerializer::class) val totalSteps: Int? = null,
    @Serializable(with = LenientIntSerializer::class) val totalDistance: Int? = null,
    @Serializable(with = LenientIntSerializer::class) val stepGoal: Int? = null,
)

@Serializable
internal data class SummarizedActivityDto(
    @Serializable(with = LenientLongSerializer::class) val activityId: Long? = null,
    val activityName: String? = null,
    @Serializable(with = LenientLongSerializer::class) val beginTimestamp: Long? = null,
    @Serializable(with = LenientDoubleSerializer::class) val duration: Double? = null,
    @Serializable(with = LenientDoubleSerializer::class) val elapsedDuration: Double? = null,
    val startTimeGMT: String? = null,
    val startTimeLocal: String? = null,
    @SerialName("hrTimeInZone_1") @Serializable(with = LenientDoubleSerializer::class) val hrTimeInZone1: Double? = null,
    @SerialName("hrTimeInZone_2") @Serializable(with = LenientDoubleSerializer::class) val hrTimeInZone2: Double? = null,
    @SerialName("hrTimeInZone_3") @Serializable(with = LenientDoubleSerializer::class) val hrTimeInZone3: Double? = null,
    @SerialName("hrTimeInZone_4") @Serializable(with = LenientDoubleSerializer::class) val hrTimeInZone4: Double? = null,
    @SerialName("hrTimeInZone_5") @Serializable(with = LenientDoubleSerializer::class) val hrTimeInZone5: Double? = null,
    @Serializable(with = LenientDoubleSerializer::class) val activityTrainingLoad: Double? = null,
    @Serializable(with = LenientDoubleSerializer::class) val aerobicTrainingEffect: Double? = null,
    @Serializable(with = LenientDoubleSerializer::class) val anaerobicTrainingEffect: Double? = null,
    @Serializable(with = LenientIntSerializer::class) val differenceBodyBattery: Int? = null,
    @Serializable(with = LenientDoubleSerializer::class) val averageHR: Double? = null,
    @Serializable(with = LenientDoubleSerializer::class) val maxHR: Double? = null,
) {
    val startTimeLocalEpochMillis: Long?
        get() =
            runCatching {
                java.time.LocalDateTime
                    .parse(startTimeLocal)
                    .toInstant(java.time.ZoneOffset.UTC)
                    .toEpochMilli()
            }.getOrNull()
}

@Serializable
internal data class HeartRateZonesDto(
    val trainingMethod: String? = null,
    @Serializable(with = LenientIntSerializer::class) val restingHeartRateUsed: Int? = null,
    @Serializable(with = LenientIntSerializer::class) val lactateThresholdHeartRateUsed: Int? = null,
    @Serializable(with = LenientIntSerializer::class) val zone1Floor: Int? = null,
    @Serializable(with = LenientIntSerializer::class) val zone2Floor: Int? = null,
    @Serializable(with = LenientIntSerializer::class) val zone3Floor: Int? = null,
    @Serializable(with = LenientIntSerializer::class) val zone4Floor: Int? = null,
    @Serializable(with = LenientIntSerializer::class) val zone5Floor: Int? = null,
    @Serializable(with = LenientIntSerializer::class) val maxHeartRateUsed: Int? = null,
    val restingHrAutoUpdateUsed: Boolean? = null,
    val sport: String? = null,
)

internal fun JsonElement?.asEpochMillis(): Long? {
    if (this == null) return null
    val primitive = this as? kotlinx.serialization.json.JsonPrimitive ?: return null
    return primitive.content.toLongOrNull()
        ?: runCatching {
            java.time.Instant
                .parse(
                    primitive.content.let { if (it.endsWith("Z") || it.contains('+')) it else it + "Z" },
                ).toEpochMilli()
        }.getOrNull()
}
