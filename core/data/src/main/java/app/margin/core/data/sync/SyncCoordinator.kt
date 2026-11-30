package app.margin.core.data.sync

import app.margin.core.data.api.ApiResult
import app.margin.core.data.api.dto.StressDayDto
import app.margin.core.data.api.dto.UserDailySummaryV2Dto
import app.margin.core.data.api.endpoints.DateRanges
import app.margin.core.data.api.endpoints.SleepEndpoint
import app.margin.core.data.api.endpoints.StatsEndpoint
import app.margin.core.data.api.endpoints.WellnessEndpoint
import app.margin.core.data.db.DayDao
import app.margin.core.data.db.MetaDao
import app.margin.core.data.db.MetaEntity
import app.margin.core.data.db.MetaKeys
import app.margin.core.data.repo.DayMapper
import app.margin.core.data.repo.SyncReportEntry
import app.margin.core.data.repo.WorkoutMapper
import app.margin.core.data.sync.SyncUpserts.RestingHeartRateSource
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Singleton
internal class SyncCoordinator
    @Inject
    constructor(
        private val endpoints: GarminEndpoints,
        private val dayDao: DayDao,
        private val metaDao: MetaDao,
        private val upserts: SyncUpserts,
        private val ops: SyncOps,
    ) : SyncRunner {
        override suspend fun run(
            today: LocalDate,
            zone: ZoneId,
        ): SyncOutcome = syncWindow(today = today, zone = zone, daysBack = SYNC_DAYS_BACK)

        suspend fun syncWindow(
            today: LocalDate,
            zone: ZoneId,
            daysBack: Long,
            includeZones: Boolean = true,
            trackBodyBatteryAtWake: Boolean = true,
        ): SyncOutcome =
            withContext(Dispatchers.IO) {
                val dates = (daysBack downTo 0).map { today.minusDays(it) }
                val run = RunContext()
                syncRanged(run, ENDPOINT_SLEEP, dates, SleepEndpoint.RANGE_LIMIT_DAYS, { from, to ->
                    endpoints.sleep.dailySleepSummaries(from, to)
                }) { dto ->
                    dto.calendarDate?.let { upserts.sleep(LocalDate.parse(it), dto) }
                }
                syncHrv(run, dates)
                syncRanged(run, ENDPOINT_BODY_BATTERY, dates, WellnessEndpoint.BODY_BATTERY_RANGE_LIMIT_DAYS, { from, to ->
                    endpoints.wellness.bodyBatteryDaily(from, to)
                }) { report ->
                    report.date?.let { upserts.bodyBattery(LocalDate.parse(it), report) }
                }
                syncRanged(run, ENDPOINT_STEPS, dates, fetch = { from, to ->
                    endpoints.stats.stepsDaily(from, to)
                }) { stat ->
                    stat.calendarDate?.let { upserts.steps(LocalDate.parse(it), stat.totalSteps) }
                }
                syncStress(run, dates)
                syncDailySummariesV2(run, dates)
                syncHeartRate(run, dates)
                syncUserSummary(run, dates, trackBodyBatteryAtWake)
                syncActivities(run, dates, zone)
                if (includeZones) syncZones(run, today)
                metaDao.put(MetaEntity(MetaKeys.LAST_SYNC_MILLIS, Instant.now().toEpochMilli().toString()))
                ops.buildOutcome(run)
            }

        private suspend fun <T> syncRanged(
            run: RunContext,
            endpoint: String,
            dates: List<LocalDate>,
            limitDays: Int = StatsEndpoint.RANGE_LIMIT_DAYS,
            fetch: suspend (from: String, to: String) -> ApiResult<List<T>>,
            upsert: suspend (T) -> Unit,
        ) {
            DateRanges.chunk(dates.first(), dates.last(), limitDays).forEach { (from, to) ->
                val result = fetch(from.toString(), to.toString())
                if (result is ApiResult.Success) {
                    result.value.forEach { element ->
                        runCatchingSuspend { upsert(element) }
                    }
                }
                ops.record(run, endpoint, result)
            }
        }

        private suspend fun syncHeartRate(
            run: RunContext,
            dates: List<LocalDate>,
        ) {
            dates.forEach { date ->
                val result = endpoints.wellness.dailyHeartRate(date.toString())
                if (result is ApiResult.Success) {
                    val filled = runCatchingSuspend { upserts.heartRate(date, result.value) }.getOrDefault(false)
                    if (filled) run.restingHrSources.merge(RestingHeartRateSource.HEART_RATE_DAY, 1, Int::plus)
                }
                ops.record(run, ENDPOINT_HEART_RATE, result)
            }
        }

        private suspend fun syncUserSummary(
            run: RunContext,
            dates: List<LocalDate>,
            trackBodyBatteryAtWake: Boolean,
        ) {
            var sawBodyBatteryAtWake = false
            var anySuccess = false
            var anyFailure = false
            dates.forEach { date ->
                val result = endpoints.userSummary.dailySummary(date.toString())
                if (result is ApiResult.Success) {
                    anySuccess = true
                    if (result.value.bodyBatteryAtWakeTime != null) sawBodyBatteryAtWake = true
                    runCatchingSuspend { upserts.userSummary(date, result.value) }
                } else {
                    anyFailure = true
                }
                ops.record(run, ENDPOINT_USER_SUMMARY, result)
            }
            val allSucceededWithoutWakeBattery = anySuccess && !anyFailure && !sawBodyBatteryAtWake
            if (trackBodyBatteryAtWake && allSucceededWithoutWakeBattery) {
                run.entries.add(SyncReportEntry(ENDPOINT_USER_SUMMARY, OUTCOME_NO_BODY_BATTERY_WAKE))
            }
        }

        private suspend fun syncDailySummariesV2(
            run: RunContext,
            dates: List<LocalDate>,
        ) {
            DateRanges.chunk(dates.first(), dates.last(), StatsEndpoint.V2_SUMMARIES_RANGE_LIMIT_DAYS).forEach { (from, to) ->
                val result = endpoints.stats.dailySummariesV2(from.toString(), to.toString())
                val days = (result as? ApiResult.Success)?.value?.days.orEmpty()
                days.forEach { dto -> upsertDailySummaryV2(run, dto) }
                ops.record(run, ENDPOINT_DAILY_SUMMARIES_V2, result)
            }
        }

        private suspend fun upsertDailySummaryV2(
            run: RunContext,
            dto: UserDailySummaryV2Dto,
        ) {
            val date = dto.calendarDate?.let { runCatching { LocalDate.parse(it) }.getOrNull() } ?: return
            val source = runCatchingSuspend { upserts.dailySummaryV2(date, dto) }.getOrNull() ?: return
            run.restingHrSources.merge(source, 1, Int::plus)
        }

        private suspend fun syncStress(
            run: RunContext,
            dates: List<LocalDate>,
        ) {
            DateRanges.chunk(dates.first(), dates.last(), StatsEndpoint.RANGE_LIMIT_DAYS).forEach { (from, to) ->
                val result = endpoints.stats.stressDaily(from.toString(), to.toString())
                val days = (result as? ApiResult.Success)?.value.orEmpty()
                days.forEach { day -> upsertStressDay(day) }
                ops.record(run, ENDPOINT_STRESS, result)
            }
        }

        private suspend fun upsertStressDay(day: StressDayDto) {
            val date = day.calendarDate?.let { runCatching { LocalDate.parse(it) }.getOrNull() } ?: return
            val level = day.averageStressLevel ?: return
            runCatchingSuspend { upserts.stress(date, level) }
        }

        private suspend fun syncHrv(
            run: RunContext,
            dates: List<LocalDate>,
        ) {
            DateRanges.chunk(dates.first(), dates.last(), StatsEndpoint.RANGE_LIMIT_DAYS).forEach { (from, to) ->
                val result = endpoints.hrv.dailySummaries(from.toString(), to.toString())
                val summaries = (result as? ApiResult.Success)?.value?.hrvSummaries.orEmpty()
                summaries.forEach { summary ->
                    summary.calendarDate?.let { upserts.hrv(LocalDate.parse(it), summary) }
                }
                ops.record(run, ENDPOINT_HRV, result)
            }
        }

        private suspend fun syncActivities(
            run: RunContext,
            dates: List<LocalDate>,
            zone: ZoneId,
        ) {
            val result = endpoints.activities.searchAllActivities(dates.first().toString(), dates.last().toString())
            when (result) {
                is ApiResult.Success -> {
                    dates.forEach { dayDao.clearWorkouts(it.toEpochDay()) }
                    result.value.forEach { dto -> upserts.workout(dto, zone) }
                    ops.record(run, ENDPOINT_ACTIVITIES, result)
                }

                else -> {
                    ops.record(run, ENDPOINT_ACTIVITIES, result)
                }
            }
        }

        private suspend fun syncZones(
            run: RunContext,
            today: LocalDate,
        ) {
            val result = endpoints.wellness.heartRateZones()
            when (result) {
                is ApiResult.Success -> {
                    WorkoutMapper.zoneFloorsEntityFromDto(today, result.value)?.let {
                        dayDao.upsertZoneFloors(it)
                    }
                    ops.record(run, ENDPOINT_HR_ZONES, result)
                }

                else -> {
                    ops.record(run, ENDPOINT_HR_ZONES, result)
                }
            }
        }

        companion object {
            private const val SYNC_DAYS_BACK = 3L
            private const val OUTCOME_NO_BODY_BATTERY_WAKE = "no_body_battery_wake"
            const val ENDPOINT_SLEEP = "sleep"
            const val ENDPOINT_HRV = "hrv"
            const val ENDPOINT_BODY_BATTERY = "body_battery"
            const val ENDPOINT_STEPS = "steps"
            const val ENDPOINT_STRESS = "stress"
            const val ENDPOINT_HEART_RATE = "heart_rate"
            const val ENDPOINT_USER_SUMMARY = "user_summary"
            const val ENDPOINT_DAILY_SUMMARIES_V2 = "daily_summaries_v2"
            const val ENDPOINT_RESTING_HR_SOURCES = "resting_hr_sources"
            const val ENDPOINT_ACTIVITIES = "activities"
            const val ENDPOINT_HR_ZONES = "hr_zones"
        }
    }
