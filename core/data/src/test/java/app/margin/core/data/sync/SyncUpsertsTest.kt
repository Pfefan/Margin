package app.margin.core.data.sync

import app.margin.core.data.api.dto.DailyHeartRateDto
import app.margin.core.data.api.dto.SleepSummaryDto
import app.margin.core.data.api.dto.SummarizedActivityDto
import app.margin.core.data.api.dto.UserDailySummaryDto
import app.margin.core.data.api.dto.UserDailySummaryV2Dto
import app.margin.core.data.db.DayDao
import app.margin.core.data.db.DayEntity
import app.margin.core.data.db.WorkoutEntity
import app.margin.core.data.db.ZoneFloorsEntity
import app.margin.core.data.sync.SyncUpserts.RestingHeartRateSource
import java.time.LocalDate
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test

internal class SyncUpsertsTest {
    @Test
    fun `dailyHeartRate resting wins over later v2 and v1 fills`() =
        runTest {
            val dao = FakeDayDao()
            val upserts = SyncUpserts(dao)
            val date = LocalDate.parse("2026-11-20")

            upserts.sleep(date, SleepSummaryDto(calendarDate = "2026-11-20"))
            upserts.heartRate(date, dtoWithResting(48))
            assertEquals(48, dao.stored(date.toEpochDay())?.restingHeartRate)

            val v2Source = upserts.dailySummaryV2(date, v2DtoWithResting(55))
            assertEquals(RestingHeartRateSource.HEART_RATE_DAY, v2Source)
            assertEquals(48, dao.stored(date.toEpochDay())?.restingHeartRate)

            upserts.userSummary(date, v1DtoWithResting(52, bbAtWake = 68))
            assertEquals(48, dao.stored(date.toEpochDay())?.restingHeartRate)
            assertEquals(68, dao.stored(date.toEpochDay())?.bodyBatteryAtWake)
        }

    @Test
    fun `v2 fills resting when dailyHeartRate has none`() =
        runTest {
            val dao = FakeDayDao()
            val upserts = SyncUpserts(dao)
            val date = LocalDate.parse("2026-11-20")

            upserts.sleep(date, SleepSummaryDto(calendarDate = "2026-11-20"))
            upserts.heartRate(date, DailyHeartRateDto(restingHeartRate = null))
            val v2Source = upserts.dailySummaryV2(date, v2DtoWithResting(49))
            assertEquals(RestingHeartRateSource.V2_SUMMARY, v2Source)
            assertEquals(49, dao.stored(date.toEpochDay())?.restingHeartRate)
        }

    @Test
    fun `v1 fills resting when neither dailyHeartRate nor v2 has one`() =
        runTest {
            val dao = FakeDayDao()
            val upserts = SyncUpserts(dao)
            val date = LocalDate.parse("2026-11-20")

            upserts.sleep(date, SleepSummaryDto(calendarDate = "2026-11-20"))
            upserts.userSummary(date, v1DtoWithResting(53, bbAtWake = 71))
            assertEquals(53, dao.stored(date.toEpochDay())?.restingHeartRate)
            assertEquals(71, dao.stored(date.toEpochDay())?.bodyBatteryAtWake)
        }

    @Test
    fun `no resting anywhere stays null`() =
        runTest {
            val dao = FakeDayDao()
            val upserts = SyncUpserts(dao)
            val date = LocalDate.parse("2026-11-20")

            upserts.sleep(date, SleepSummaryDto(calendarDate = "2026-11-20"))
            upserts.heartRate(date, DailyHeartRateDto(restingHeartRate = null))
            val v2Source = upserts.dailySummaryV2(date, v2DtoWithResting(null))
            assertEquals(RestingHeartRateSource.NONE, v2Source)
            upserts.sleep(date, SleepSummaryDto(calendarDate = "2026-11-20"))
            upserts.userSummary(date, v1DtoWithResting(null, bbAtWake = null))
            assertNull(dao.stored(date.toEpochDay())?.restingHeartRate)
        }

    private fun dtoWithResting(resting: Int) = DailyHeartRateDto(restingHeartRate = resting)

    private fun v2DtoWithResting(resting: Int?) =
        UserDailySummaryV2Dto(
            calendarDate = "2026-11-20",
            heartRate = resting?.let { UserDailySummaryV2Dto.HeartRateV2Dto(restingValue = it) },
        )

    private fun v1DtoWithResting(
        resting: Int?,
        bbAtWake: Int?,
    ) = UserDailySummaryDto(restingHeartRate = resting, bodyBatteryAtWakeTime = bbAtWake)

    private class FakeDayDao : DayDao {
        private val days = MutableStateFlow<Map<Long, DayEntity>>(emptyMap())

        override suspend fun upsertDay(day: DayEntity) {
            days.value = days.value + (day.dateEpochDay to day)
        }

        override suspend fun upsertWorkouts(workouts: List<WorkoutEntity>) = Unit

        override suspend fun upsertZoneFloors(zones: ZoneFloorsEntity) = Unit

        override suspend fun clearWorkouts(dateEpochDay: Long) = Unit

        override suspend fun day(dateEpochDay: Long): DayEntity? = days.value[dateEpochDay]

        override fun observeDay(dateEpochDay: Long): Flow<DayEntity?> = MutableStateFlow(days.value[dateEpochDay])

        override suspend fun daysBetween(
            from: Long,
            to: Long,
        ): List<DayEntity> =
            days.value
                .filterKeys { it in from..to }
                .values
                .sortedBy { it.dateEpochDay }

        override suspend fun daysSummaryBetween(
            from: Long,
            to: Long,
        ): List<app.margin.core.data.db.DaySummaryRow> = emptyList()

        override suspend fun daysByEpochDays(epochDays: List<Long>): List<DayEntity> = epochDays.mapNotNull { days.value[it] }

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

        fun stored(dateEpochDay: Long): DayEntity? = days.value[dateEpochDay]
    }
}
