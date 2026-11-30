package app.margin.core.data.api.endpoints

import app.margin.core.data.api.ApiResult
import app.margin.core.data.api.GarminHttpClient
import app.margin.core.data.api.dto.SleepSummaryDto
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.serialization.builtins.ListSerializer

@Singleton
internal class SleepEndpoint
    @Inject
    constructor(
        private val client: GarminHttpClient,
    ) {
        suspend fun dailySleepSummaries(
            startDate: String,
            endDate: String,
        ): ApiResult<List<SleepSummaryDto>> =
            client.get(
                path = "/sleep-service/sleep/dailySleepSummariesByDate",
                query = mapOf("startDate" to startDate, "endDate" to endDate),
                serializer = ListSerializer(SleepSummaryDto.serializer()),
            )

        companion object {
            const val RANGE_LIMIT_DAYS = 31
        }
    }
