package app.margin.core.data.sync

import app.margin.core.data.api.endpoints.ActivitiesEndpoint
import app.margin.core.data.api.endpoints.HrvEndpoint
import app.margin.core.data.api.endpoints.SleepEndpoint
import app.margin.core.data.api.endpoints.StatsEndpoint
import app.margin.core.data.api.endpoints.UserSummaryEndpoint
import app.margin.core.data.api.endpoints.WellnessEndpoint
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
internal class GarminEndpoints
    @Inject
    constructor(
        val sleep: SleepEndpoint,
        val hrv: HrvEndpoint,
        val wellness: WellnessEndpoint,
        val stats: StatsEndpoint,
        val userSummary: UserSummaryEndpoint,
        val activities: ActivitiesEndpoint,
    )
