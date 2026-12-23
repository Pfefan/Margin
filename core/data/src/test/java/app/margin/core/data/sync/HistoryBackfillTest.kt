package app.margin.core.data.sync

import app.margin.core.data.api.BearerTokenSource
import app.margin.core.data.api.GarminApiConfig
import app.margin.core.data.api.GarminHttpClient
import app.margin.core.data.api.endpoints.ActivitiesEndpoint
import app.margin.core.data.api.endpoints.HrvEndpoint
import app.margin.core.data.api.endpoints.SleepEndpoint
import app.margin.core.data.api.endpoints.StatsEndpoint
import app.margin.core.data.api.endpoints.UserSummaryEndpoint
import app.margin.core.data.api.endpoints.WellnessEndpoint
import app.margin.core.data.db.DayDao
import app.margin.core.data.db.DayEntity
import app.margin.core.data.db.DayStatsDao
import app.margin.core.data.db.MetaDao
import app.margin.core.data.db.MetaEntity
import app.margin.core.data.db.WorkoutEntity
import app.margin.core.data.db.ZoneFloorsEntity
import java.time.Duration
import java.time.LocalDate
import java.time.ZoneId
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.test.runTest
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.Dispatcher
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.RecordedRequest
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test

internal class HistoryBackfillTest {
    private lateinit var server: MockWebServer
    private lateinit var backfill: HistoryBackfill
    private val today = LocalDate.parse("2026-11-22")
    private val zone = ZoneId.of("UTC")
    private val requests = java.util.Collections.synchronizedList(mutableListOf<String>())

    @BeforeEach
    fun setUp() {
        server = MockWebServer()
        server.dispatcher =
            object : Dispatcher() {
                override fun dispatch(request: RecordedRequest): MockResponse {
                    requests += request.requestUrl?.toString()?.substringAfter(server.url("/").toString()) ?: ""
                    return when {
                        request.path.orEmpty().contains("token") -> MockResponse().setResponseCode(200).setBody("\"token\"")

                        request.path.orEmpty().contains("dailyHeartRate") ||
                            request.path.orEmpty().contains("usersummary/daily") ||
                            request.path.orEmpty().contains("hrv/daily") ||
                            request.path.orEmpty().contains("v2/dailysummaries")
                        -> MockResponse().setResponseCode(200).setBody("{}")

                        else -> MockResponse().setResponseCode(200).setBody("[]")
                    }
                }
            }
        server.start()
        val config =
            GarminApiConfig(
                baseUrl = server.url("/").toString().trimEnd('/'),
                allowedHost = server.hostName,
                perCallDelay = Duration.ZERO,
            )
        val client = GarminHttpClient(OkHttpClient(), StaticTokenSource, config)
        val endpoints =
            GarminEndpoints(
                sleep = SleepEndpoint(client),
                hrv = HrvEndpoint(client),
                wellness = WellnessEndpoint(client),
                stats = StatsEndpoint(client),
                userSummary = UserSummaryEndpoint(client),
                activities = ActivitiesEndpoint(client),
            )
        val coordinator = SyncCoordinator(endpoints, NoopDayDao, NoopMetaDao, SyncUpserts(NoopDayDao), SyncOps())
        backfill =
            HistoryBackfill(coordinator, NoopDayStatsDao).apply {
                chunkDelayMillis = 0L
            }
    }

    @AfterEach
    fun tearDown() {
        server.shutdown()
    }

    @Test
    fun `sleep body battery and v2 summaries stay in one 31 day chunk`() =
        runTest {
            backfill.run(today, zone)
            val sleepCalls = requests.count { it.contains("dailySleepSummariesByDate") }
            assertEquals(1, sleepCalls)
            val batteryCalls = requests.count { it.contains("bodyBattery/reports/daily") }
            assertEquals(1, batteryCalls)
            val v2Calls = requests.count { it.contains("v2/dailysummaries") }
            assertEquals(1, v2Calls)
        }

    @Test
    fun `steps and stress split the 31 day window into 28 plus 3`() =
        runTest {
            backfill.run(today, zone)
            val stepsCalls = requests.count { it.contains("stats/steps/daily") }
            assertEquals(2, stepsCalls)
            val stressCalls = requests.count { it.contains("stats/stress/daily") }
            assertEquals(2, stressCalls)
        }

    @Test
    fun `heart rate and user summary run once per day for 31 days`() =
        runTest {
            backfill.run(today, zone)
            val hrCalls = requests.count { it.contains("dailyHeartRate") }
            assertEquals(31, hrCalls)
            val summaryCalls = requests.count { it.contains("usersummary/daily") && it.contains("calendarDate") }
            assertEquals(31, summaryCalls)
        }

    @Test
    fun `report marks run complete when all endpoints answer`() =
        runTest {
            val outcome = backfill.run(today, zone)
            assertTrue(outcome is SyncOutcome.Completed && !outcome.partial)
            assertEquals(1, requests.count { it.contains("heartRateZones/v2") })
        }

    @Test
    fun `auto loops backwards across 30 day chunks until a chunk adds no new days`() =
        runTest {
            var countCalls = 0
            val advancingStats =
                object : DayStatsDao {
                    override suspend fun dayCount(): Int {
                        countCalls++
                        return when (countCalls) {
                            1 -> 0
                            2, 3 -> 31
                            4, 5 -> 62
                            else -> 62
                        }
                    }

                    override suspend fun earliestDay(): Long? = null

                    override suspend fun latestDay(): Long? = null

                    override fun dayCountFlow(): Flow<Int> = throw UnsupportedOperationException()

                    override fun earliestDayFlow(): Flow<Long?> = throw UnsupportedOperationException()

                    override fun latestDayFlow(): Flow<Long?> = throw UnsupportedOperationException()
                }
            val config =
                GarminApiConfig(
                    baseUrl = server.url("/").toString().trimEnd('/'),
                    allowedHost = server.hostName,
                    perCallDelay = Duration.ZERO,
                )
            val client = GarminHttpClient(OkHttpClient(), StaticTokenSource, config)
            val endpoints =
                GarminEndpoints(
                    sleep = SleepEndpoint(client),
                    hrv = HrvEndpoint(client),
                    wellness = WellnessEndpoint(client),
                    stats = StatsEndpoint(client),
                    userSummary = UserSummaryEndpoint(client),
                    activities = ActivitiesEndpoint(client),
                )
            val coordinator = SyncCoordinator(endpoints, NoopDayDao, NoopMetaDao, SyncUpserts(NoopDayDao), SyncOps())
            val multiBackfill =
                HistoryBackfill(coordinator, advancingStats).apply {
                    chunkDelayMillis = 0L
                }

            val outcome = multiBackfill.run(today, zone)
            assertTrue(outcome is SyncOutcome.Completed && !outcome.partial)
            // Chunk 1 adds 31 days, chunk 2 adds 31 days, chunk 3 adds 0 days -> stops cleanly after 3 chunks.
            assertEquals(3, requests.count { it.contains("dailySleepSummariesByDate") })
            // HR zones only fetched on the first chunk.
            assertEquals(1, requests.count { it.contains("heartRateZones/v2") })
        }

    private object NoopDayStatsDao : DayStatsDao {
        override suspend fun dayCount(): Int = 0

        override suspend fun earliestDay(): Long? = null

        override suspend fun latestDay(): Long? = null

        override fun dayCountFlow(): Flow<Int> = throw UnsupportedOperationException()

        override fun earliestDayFlow(): Flow<Long?> = throw UnsupportedOperationException()

        override fun latestDayFlow(): Flow<Long?> = throw UnsupportedOperationException()
    }

    private object StaticTokenSource : BearerTokenSource {
        override suspend fun bearerToken(): String? = "token"
    }

    private object NoopDayDao : DayDao {
        override suspend fun upsertDay(day: DayEntity) = Unit

        override suspend fun upsertWorkouts(workouts: List<WorkoutEntity>) = Unit

        override suspend fun upsertZoneFloors(zones: ZoneFloorsEntity) = Unit

        override suspend fun clearWorkouts(dateEpochDay: Long) = Unit

        override suspend fun day(dateEpochDay: Long): DayEntity? = null

        override fun observeDay(dateEpochDay: Long): Flow<DayEntity?> = throw UnsupportedOperationException()

        override suspend fun daysBetween(
            from: Long,
            to: Long,
        ): List<DayEntity> = emptyList()

        override suspend fun daysSummaryBetween(
            from: Long,
            to: Long,
        ): List<app.margin.core.data.db.DaySummaryRow> = emptyList()

        override suspend fun daysByEpochDays(epochDays: List<Long>): List<DayEntity> = emptyList()

        override suspend fun updateDerivedMetrics(
            dateEpochDay: Long,
            hrSampleCount: Int?,
            bodyBatterySampleCount: Int?,
            trimpLoad: Double?,
        ) = Unit

        override suspend fun workoutsBetween(
            from: Long,
            to: Long,
        ): List<WorkoutEntity> = emptyList()

        override suspend fun zoneFloors(dateEpochDay: Long): ZoneFloorsEntity? = null

        override suspend fun latestZoneFloors(): ZoneFloorsEntity? = null

        override suspend fun zoneFloorsBetween(
            from: Long,
            to: Long,
        ): List<ZoneFloorsEntity> = emptyList()

        override suspend fun workoutsForDay(dateEpochDay: Long): List<WorkoutEntity> = emptyList()
    }

    private object NoopMetaDao : MetaDao {
        override suspend fun put(entity: MetaEntity) = Unit

        override suspend fun get(key: String): String? = null

        override fun observe(key: String): Flow<String?> = throw UnsupportedOperationException()
    }
}
