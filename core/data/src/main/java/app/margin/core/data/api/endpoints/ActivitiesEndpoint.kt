package app.margin.core.data.api.endpoints

import app.margin.core.data.api.ApiResult
import app.margin.core.data.api.GarminHttpClient
import app.margin.core.data.api.dto.SummarizedActivityDto
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.serialization.builtins.ListSerializer

@Singleton
internal class ActivitiesEndpoint
    @Inject
    constructor(
        private val client: GarminHttpClient,
    ) {
        suspend fun searchActivities(
            startDate: String,
            endDate: String,
            start: Int = 0,
            limit: Int = PAGE_SIZE,
        ): ApiResult<List<SummarizedActivityDto>> =
            client.get(
                path = "/activitylist-service/activities/search/activities",
                query =
                    mapOf(
                        "startDate" to startDate,
                        "endDate" to endDate,
                        "start" to start.toString(),
                        "limit" to limit.toString(),
                    ),
                serializer = ListSerializer(SummarizedActivityDto.serializer()),
            )

        suspend fun searchAllActivities(
            startDate: String,
            endDate: String,
        ): ApiResult<List<SummarizedActivityDto>> {
            val all = mutableListOf<SummarizedActivityDto>()
            var offset = 0
            repeat(MAX_PAGES) {
                when (val page = searchActivities(startDate, endDate, start = offset)) {
                    is ApiResult.Success -> {
                        all.addAll(page.value)
                        if (page.value.size < PAGE_SIZE) return ApiResult.Success(all.toList())
                        offset += PAGE_SIZE
                    }

                    is ApiResult.NoContent -> {
                        return ApiResult.Success(all.toList())
                    }

                    else -> {
                        return page
                    }
                }
            }
            return ApiResult.Success(all.toList())
        }

        companion object {
            const val PAGE_SIZE = 20
            const val MAX_PAGES = 10
        }
    }
