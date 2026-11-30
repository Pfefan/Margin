package app.margin.core.data.api.endpoints

import app.margin.core.data.api.ApiResult
import app.margin.core.data.api.GarminHttpClient
import app.margin.core.data.api.dto.HrvDailySummaryListDto
import app.margin.core.data.api.dto.UserDailySummaryDto
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
internal class HrvEndpoint
    @Inject
    constructor(
        private val client: GarminHttpClient,
    ) {
        suspend fun dailySummaries(
            fromDate: String,
            toDate: String,
        ): ApiResult<HrvDailySummaryListDto> =
            client.get(
                path = "/hrv-service/hrv/daily/$fromDate/$toDate",
                serializer = HrvDailySummaryListDto.serializer(),
            )
    }

@Singleton
internal class UserSummaryEndpoint
    @Inject
    constructor(
        private val client: GarminHttpClient,
    ) {
        suspend fun dailySummary(calendarDate: String): ApiResult<UserDailySummaryDto> =
            client.get(
                path = "/usersummary-service/usersummary/daily",
                query = mapOf("calendarDate" to calendarDate),
                serializer = UserDailySummaryDto.serializer(),
            )
    }
