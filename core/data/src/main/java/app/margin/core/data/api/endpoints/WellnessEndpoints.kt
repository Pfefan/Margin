package app.margin.core.data.api.endpoints

import app.margin.core.data.api.ApiResult
import app.margin.core.data.api.GarminHttpClient
import app.margin.core.data.api.dto.BodyBatteryDailyReportDto
import app.margin.core.data.api.dto.DailyHeartRateDto
import app.margin.core.data.api.dto.HeartRateZonesDto
import app.margin.core.data.api.dto.SingleOrListSerializer
import app.margin.core.data.api.dto.StepsDailyStatDto
import app.margin.core.data.api.dto.StressDayDto
import app.margin.core.data.api.dto.UserDailySummaryV2ListDto
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.serialization.builtins.ListSerializer

@Singleton
internal class WellnessEndpoint
    @Inject
    constructor(
        private val client: GarminHttpClient,
    ) {
        suspend fun dailyHeartRate(date: String): ApiResult<DailyHeartRateDto> =
            client.get(
                path = "/wellness-service/wellness/dailyHeartRate",
                query = mapOf("date" to date),
                serializer = DailyHeartRateDto.serializer(),
            )

        suspend fun bodyBatteryDaily(
            startDate: String,
            endDate: String,
        ): ApiResult<List<BodyBatteryDailyReportDto>> =
            client.get(
                path = "/wellness-service/wellness/bodyBattery/reports/daily",
                query = mapOf("startDate" to startDate, "endDate" to endDate, "chunks" to CHUNKS.toString()),
                serializer = ListSerializer(BodyBatteryDailyReportDto.serializer()),
            )

        suspend fun heartRateZones(): ApiResult<List<HeartRateZonesDto>> =
            client.get(
                path = "/biometric-service/heartRateZones/v2",
                serializer = SingleOrListSerializer(HeartRateZonesDto.serializer()),
            )

        companion object {
            const val BODY_BATTERY_RANGE_LIMIT_DAYS = 31
            const val CHUNKS = 288
        }
    }

@Singleton
internal class StatsEndpoint
    @Inject
    constructor(
        private val client: GarminHttpClient,
    ) {
        suspend fun stepsDaily(
            startDate: String,
            endDate: String,
        ): ApiResult<List<StepsDailyStatDto>> =
            client.get(
                path = "/usersummary-service/stats/steps/daily/$startDate/$endDate",
                serializer = ListSerializer(StepsDailyStatDto.serializer()),
            )

        suspend fun stressDaily(
            startDate: String,
            endDate: String,
        ): ApiResult<List<StressDayDto>> =
            client.get(
                path = "/usersummary-service/stats/stress/daily/$startDate/$endDate",
                serializer = ListSerializer(StressDayDto.serializer()),
            )

        suspend fun dailySummariesV2(
            startDate: String,
            endDate: String,
        ): ApiResult<UserDailySummaryV2ListDto> =
            client.get(
                path = "/usersummary-service/v2/dailysummaries",
                query = mapOf("startDate" to startDate, "endDate" to endDate),
                serializer = UserDailySummaryV2ListDto.serializer(),
            )

        companion object {
            const val RANGE_LIMIT_DAYS = 28
            const val V2_SUMMARIES_RANGE_LIMIT_DAYS = 31
        }
    }
