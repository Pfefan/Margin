package app.margin.core.data.sync

import app.margin.core.data.api.ApiResult
import app.margin.core.data.api.dto.BodyBatteryDailyReportDto
import app.margin.core.data.api.dto.DailyHeartRateDto
import app.margin.core.data.api.dto.HeartRateZonesDto
import app.margin.core.data.api.dto.HrvDailySummaryListDto
import app.margin.core.data.api.dto.SleepSummaryDto
import app.margin.core.data.api.dto.StepsDailyStatDto
import app.margin.core.data.api.dto.StressDayDto
import app.margin.core.data.api.dto.SummarizedActivityDto
import app.margin.core.data.api.dto.UserDailySummaryDto
import app.margin.core.data.api.dto.UserDailySummaryV2Dto
import app.margin.core.data.api.dto.UserDailySummaryV2ListDto
import app.margin.core.data.api.endpoints.DateRanges
import app.margin.core.data.api.endpoints.SleepEndpoint
import app.margin.core.data.api.endpoints.StatsEndpoint
import app.margin.core.data.api.endpoints.WellnessEndpoint
import app.margin.core.data.db.DayDao
import app.margin.core.data.db.MetaDao
import app.margin.core.data.db.MetaEntity
import app.margin.core.data.db.MetaKeys
import app.margin.core.data.repo.SyncReportEntry
import app.margin.core.data.repo.WorkoutMapper
import app.margin.core.data.sync.SyncUpserts.RestingHeartRateSource
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext

internal fun interface TransactionRunner {
    suspend fun runInTransaction(block: suspend () -> Unit)

    companion object {
        val Noop = TransactionRunner { it() }
    }
}

@Singleton
internal class SyncCoordinator
    @Inject
    constructor(
        private val endpoints: GarminEndpoints,
        private val dayDao: DayDao,
        private val metaDao: MetaDao,
        private val upserts: SyncUpserts,
        private val ops: SyncOps,
        private val transactionRunner: TransactionRunner = TransactionRunner.Noop,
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
            syncRange(
                from = today.minusDays(daysBack),
                to = today,
                zone = zone,
                includeZones = includeZones,
                trackBodyBatteryAtWake = trackBodyBatteryAtWake,
            )

        suspend fun syncRange(
            from: LocalDate,
            to: LocalDate,
            zone: ZoneId,
            includeZones: Boolean = true,
            trackBodyBatteryAtWake: Boolean = true,
        ): SyncOutcome =
            withContext(Dispatchers.IO) {
                val totalDays =
                    java.time.temporal.ChronoUnit.DAYS
                        .between(from, to)
                        .coerceAtLeast(0L)
                val dates = (0L..totalDays).map { from.plusDays(it) }
                val fetched = fetchAll(dates, includeZones)
                val run = RunContext()
                transactionRunner.runInTransaction {
                    applyAll(run, fetched, dates, to, zone, trackBodyBatteryAtWake)
                    metaDao.put(MetaEntity(MetaKeys.LAST_SYNC_MILLIS, Instant.now().toEpochMilli().toString()))
                }
                ops.buildOutcome(run)
            }

        private class RangedBatch(
            val sleep: List<ApiResult<List<SleepSummaryDto>>>,
            val hrv: List<ApiResult<HrvDailySummaryListDto>>,
            val bodyBattery: List<ApiResult<List<BodyBatteryDailyReportDto>>>,
            val steps: List<ApiResult<List<StepsDailyStatDto>>>,
            val stress: List<ApiResult<List<StressDayDto>>>,
            val summariesV2: List<ApiResult<UserDailySummaryV2ListDto>>,
        )

        private class FetchedBatch(
            val ranged: RangedBatch,
            val heartRate: List<Pair<LocalDate, ApiResult<DailyHeartRateDto>>>,
            val userSummary: List<Pair<LocalDate, ApiResult<UserDailySummaryDto>>>,
            val activities: ApiResult<List<SummarizedActivityDto>>,
            val zones: ApiResult<List<HeartRateZonesDto>>?,
        )

        private suspend fun fetchAll(
            dates: List<LocalDate>,
            includeZones: Boolean,
        ): FetchedBatch =
            coroutineScope {
                val gate = Semaphore(MAX_CONCURRENT_REQUESTS)
                val first = dates.first()
                val last = dates.last()
                val rangedDef = async { fetchRanged(first, last, gate) }
                val hrDef =
                    dates.map { date ->
                        async { date to gate.withPermit { endpoints.wellness.dailyHeartRate(date.toString()) } }
                    }
                val userDef =
                    dates.map { date ->
                        async { date to gate.withPermit { endpoints.userSummary.dailySummary(date.toString()) } }
                    }
                val actDef =
                    async { gate.withPermit { endpoints.activities.searchAllActivities(first.toString(), last.toString()) } }
                val zonesDef =
                    if (includeZones) async { gate.withPermit { endpoints.wellness.heartRateZones() } } else null
                FetchedBatch(
                    ranged = rangedDef.await(),
                    heartRate = hrDef.awaitAll(),
                    userSummary = userDef.awaitAll(),
                    activities = actDef.await(),
                    zones = zonesDef?.await(),
                )
            }

        private suspend fun fetchRanged(
            first: LocalDate,
            last: LocalDate,
            gate: Semaphore,
        ): RangedBatch =
            coroutineScope {
                val sleep =
                    async {
                        fetchChunks(first, last, SleepEndpoint.RANGE_LIMIT_DAYS, gate) { f, t ->
                            endpoints.sleep.dailySleepSummaries(f, t)
                        }
                    }
                val hrv =
                    async {
                        fetchChunks(first, last, StatsEndpoint.RANGE_LIMIT_DAYS, gate) { f, t ->
                            endpoints.hrv.dailySummaries(f, t)
                        }
                    }
                val bb =
                    async {
                        fetchChunks(first, last, WellnessEndpoint.BODY_BATTERY_RANGE_LIMIT_DAYS, gate) { f, t ->
                            endpoints.wellness.bodyBatteryDaily(f, t)
                        }
                    }
                val steps =
                    async {
                        fetchChunks(first, last, StatsEndpoint.RANGE_LIMIT_DAYS, gate) { f, t ->
                            endpoints.stats.stepsDaily(f, t)
                        }
                    }
                val stress =
                    async {
                        fetchChunks(first, last, StatsEndpoint.RANGE_LIMIT_DAYS, gate) { f, t ->
                            endpoints.stats.stressDaily(f, t)
                        }
                    }
                val v2 =
                    async {
                        fetchChunks(first, last, StatsEndpoint.V2_SUMMARIES_RANGE_LIMIT_DAYS, gate) { f, t ->
                            endpoints.stats.dailySummariesV2(f, t)
                        }
                    }
                RangedBatch(sleep.await(), hrv.await(), bb.await(), steps.await(), stress.await(), v2.await())
            }

        private suspend fun <T> fetchChunks(
            first: LocalDate,
            last: LocalDate,
            limitDays: Int,
            gate: Semaphore,
            fetch: suspend (String, String) -> ApiResult<T>,
        ): List<ApiResult<T>> =
            DateRanges.chunk(first, last, limitDays).map { (from, to) ->
                gate.withPermit { fetch(from.toString(), to.toString()) }
            }

        @Suppress("LongParameterList")
        private suspend fun applyAll(
            run: RunContext,
            fetched: FetchedBatch,
            dates: List<LocalDate>,
            today: LocalDate,
            zone: ZoneId,
            trackBodyBatteryAtWake: Boolean,
        ) {
            val ranged = fetched.ranged
            applyRanged(run, ENDPOINT_SLEEP, ranged.sleep) { dto ->
                dto.calendarDate?.let { upserts.sleep(LocalDate.parse(it), dto) }
            }
            applyHrv(run, ranged.hrv)
            applyRanged(run, ENDPOINT_BODY_BATTERY, ranged.bodyBattery) { report ->
                report.date?.let { upserts.bodyBattery(LocalDate.parse(it), report) }
            }
            applyRanged(run, ENDPOINT_STEPS, ranged.steps) { stat ->
                stat.calendarDate?.let { upserts.steps(LocalDate.parse(it), stat.totalSteps) }
            }
            applyRanged(run, ENDPOINT_STRESS, ranged.stress) { day -> upsertStressDay(day) }
            applyDailySummariesV2(run, ranged.summariesV2)
            applyHeartRate(run, fetched.heartRate)
            applyUserSummary(run, fetched.userSummary, trackBodyBatteryAtWake)
            applyActivities(run, fetched.activities, dates, zone)
            fetched.zones?.let { applyZones(run, it, today) }
        }

        private suspend fun <T> applyRanged(
            run: RunContext,
            endpoint: String,
            results: List<ApiResult<List<T>>>,
            upsert: suspend (T) -> Unit,
        ) {
            results.forEach { result ->
                if (result is ApiResult.Success) {
                    result.value.forEach { element -> runCatchingSuspend { upsert(element) } }
                }
                ops.record(run, endpoint, result)
            }
        }

        private suspend fun applyHrv(
            run: RunContext,
            results: List<ApiResult<HrvDailySummaryListDto>>,
        ) {
            results.forEach { result ->
                val summaries = (result as? ApiResult.Success)?.value?.hrvSummaries.orEmpty()
                summaries.forEach { summary ->
                    summary.calendarDate?.let { runCatchingSuspend { upserts.hrv(LocalDate.parse(it), summary) } }
                }
                ops.record(run, ENDPOINT_HRV, result)
            }
        }

        private suspend fun applyDailySummariesV2(
            run: RunContext,
            results: List<ApiResult<UserDailySummaryV2ListDto>>,
        ) {
            results.forEach { result ->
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

        private suspend fun upsertStressDay(day: StressDayDto) {
            val date = day.calendarDate?.let { runCatching { LocalDate.parse(it) }.getOrNull() } ?: return
            val level = day.averageStressLevel ?: return
            runCatchingSuspend { upserts.stress(date, level) }
        }

        private suspend fun applyHeartRate(
            run: RunContext,
            results: List<Pair<LocalDate, ApiResult<DailyHeartRateDto>>>,
        ) {
            results.forEach { (date, result) ->
                if (result is ApiResult.Success) {
                    val filled = runCatchingSuspend { upserts.heartRate(date, result.value) }.getOrDefault(false)
                    if (filled) run.restingHrSources.merge(RestingHeartRateSource.HEART_RATE_DAY, 1, Int::plus)
                }
                ops.record(run, ENDPOINT_HEART_RATE, result)
            }
        }

        private suspend fun applyUserSummary(
            run: RunContext,
            results: List<Pair<LocalDate, ApiResult<UserDailySummaryDto>>>,
            trackBodyBatteryAtWake: Boolean,
        ) {
            var sawBodyBatteryAtWake = false
            var anySuccess = false
            var anyFailure = false
            results.forEach { (date, result) ->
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

        private suspend fun applyActivities(
            run: RunContext,
            result: ApiResult<List<SummarizedActivityDto>>,
            dates: List<LocalDate>,
            zone: ZoneId,
        ) {
            if (result is ApiResult.Success) {
                dates.forEach { dayDao.clearWorkouts(it.toEpochDay()) }
                result.value.forEach { dto -> upserts.workout(dto, zone) }
            }
            ops.record(run, ENDPOINT_ACTIVITIES, result)
        }

        private suspend fun applyZones(
            run: RunContext,
            result: ApiResult<List<HeartRateZonesDto>>,
            today: LocalDate,
        ) {
            if (result is ApiResult.Success) {
                WorkoutMapper.zoneFloorsEntityFromDto(today, result.value)?.let {
                    dayDao.upsertZoneFloors(it)
                }
            }
            ops.record(run, ENDPOINT_HR_ZONES, result)
        }

        companion object {
            private const val SYNC_DAYS_BACK = 3L
            private const val MAX_CONCURRENT_REQUESTS = 4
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
