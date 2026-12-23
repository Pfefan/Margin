package app.margin.core.data.repo

import app.margin.core.data.db.CustomHabitDao
import app.margin.core.data.db.CustomHabitEntity
import app.margin.core.data.db.DayDao
import app.margin.core.data.db.DayEntity
import app.margin.core.data.db.DaySummaryRow
import app.margin.core.data.db.JournalDao
import app.margin.core.data.db.JournalEntity
import app.margin.core.data.db.TimedSampleData
import app.margin.core.data.db.WorkoutEntity
import app.margin.core.data.db.ZoneFloorsEntity
import app.margin.core.data.db.encodeSamples
import app.margin.core.domain.scoring.StrainScorer
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DefaultDayRepositoryTest {
    @Test
    fun `daysSummaryBetween lazily backfills derived metrics once and never calls daysBetween`() =
        runTest {
            val samples = (0 until 600).map { i -> TimedSampleData(i * 120_000L, 120) }
            val bbSeries = (0 until 200).map { i -> TimedSampleData(i * 180_000L, 60) }
            val dayEpoch = 20_000L
            val entity =
                DayEntity
                    .blank(dayEpoch)
                    .copy(
                        restingHeartRate = 55,
                        hrSamplesJson = encodeSamples(samples),
                        bodyBatterySeriesJson = encodeSamples(bbSeries),
                    )
            val zones =
                ZoneFloorsEntity(
                    dateEpochDay = dayEpoch,
                    floorsJson = "[100,120,140,160,180]",
                    maxHeartRate = 190,
                    restingHeartRate = 55,
                )
            val dao = RecordingDayDao(mutableMapOf(dayEpoch to entity), mapOf(dayEpoch to zones))
            val repo = DefaultDayRepository(dao, EmptyJournalDao, EmptyCustomHabitDao)

            // First call: backfills the uncached row once.
            val first = repo.daysSummaryBetween(dayEpoch, dayEpoch)
            assertEquals(0, dao.daysBetweenCalls)
            assertEquals(1, dao.daysByEpochDaysCalls)
            assertEquals(1, dao.updateDerivedCalls)

            val hr = first.single().heartRate
            assertNotNull(hr)
            assertTrue(hr!!.samples.isEmpty())
            assertEquals(600, hr.sampleCount)
            assertNotNull(hr.precomputedTrimpLoad)
            assertEquals(200, first.single().bodyBattery?.sampleCount)

            val expectedTrimp =
                StrainScorer.trimpLoadFromBpm(samples.asSequence().map { it.value }, 55, 190)!!
            assertEquals(expectedTrimp, hr.precomputedTrimpLoad!!, 1e-6)

            // Second call: reads scalar columns directly, zero blob lookups.
            val second = repo.daysSummaryBetween(dayEpoch, dayEpoch)
            assertEquals(0, dao.daysBetweenCalls)
            assertEquals(1, dao.daysByEpochDaysCalls)
            assertEquals(1, dao.updateDerivedCalls)
            assertEquals(expectedTrimp, second.single().heartRate?.precomputedTrimpLoad!!, 1e-6)
        }

    private class RecordingDayDao(
        private val days: MutableMap<Long, DayEntity>,
        private val zones: Map<Long, ZoneFloorsEntity>,
    ) : DayDao {
        var daysBetweenCalls = 0
        var daysByEpochDaysCalls = 0
        var updateDerivedCalls = 0

        override suspend fun upsertDay(day: DayEntity) {
            days[day.dateEpochDay] = day
        }

        override suspend fun upsertWorkouts(workouts: List<WorkoutEntity>) = Unit

        override suspend fun upsertZoneFloors(zones: ZoneFloorsEntity) = Unit

        override suspend fun clearWorkouts(dateEpochDay: Long) = Unit

        override suspend fun day(dateEpochDay: Long): DayEntity? = days[dateEpochDay]

        override fun observeDay(dateEpochDay: Long): Flow<DayEntity?> = MutableStateFlow(days[dateEpochDay])

        override suspend fun daysBetween(
            from: Long,
            to: Long,
        ): List<DayEntity> {
            daysBetweenCalls++
            return days.filterKeys { it in from..to }.values.sortedBy { it.dateEpochDay }
        }

        override suspend fun daysSummaryBetween(
            from: Long,
            to: Long,
        ): List<DaySummaryRow> =
            days
                .filterKeys { it in from..to }
                .values
                .sortedBy { it.dateEpochDay }
                .map { e ->
                    DaySummaryRow(
                        dateEpochDay = e.dateEpochDay,
                        sleepTotalSeconds = e.sleepTotalSeconds,
                        sleepDeepSeconds = e.sleepDeepSeconds,
                        sleepRemSeconds = e.sleepRemSeconds,
                        sleepLightSeconds = e.sleepLightSeconds,
                        sleepAwakeSeconds = e.sleepAwakeSeconds,
                        sleepNeedSeconds = e.sleepNeedSeconds,
                        sleepOverallScore = e.sleepOverallScore,
                        sleepScoreComponentsJson = e.sleepScoreComponentsJson,
                        sleepAvgRespiration = e.sleepAvgRespiration,
                        sleepAvgHeartRate = e.sleepAvgHeartRate,
                        sleepAvgStress = e.sleepAvgStress,
                        sleepAwakeCount = e.sleepAwakeCount,
                        sleepStartEpochMillis = e.sleepStartEpochMillis,
                        sleepEndEpochMillis = e.sleepEndEpochMillis,
                        hrvLastNightAvgMs = e.hrvLastNightAvgMs,
                        hrvWeeklyAvgMs = e.hrvWeeklyAvgMs,
                        hrvBalancedLowMs = e.hrvBalancedLowMs,
                        hrvBalancedUpperMs = e.hrvBalancedUpperMs,
                        hrvStatus = e.hrvStatus,
                        restingHeartRate = e.restingHeartRate,
                        bodyBatteryAtWake = e.bodyBatteryAtWake,
                        bodyBatteryDuringSleep = e.bodyBatteryDuringSleep,
                        steps = e.steps,
                        averageStress = e.averageStress,
                        hrSampleCount = e.hrSampleCount,
                        bodyBatterySampleCount = e.bodyBatterySampleCount,
                        trimpLoad = e.trimpLoad,
                        hasHrSamples = e.hrSamplesJson != null,
                        hasBodyBatterySeries = e.bodyBatterySeriesJson != null,
                    )
                }

        override suspend fun daysByEpochDays(epochDays: List<Long>): List<DayEntity> {
            daysByEpochDaysCalls++
            return epochDays.mapNotNull { days[it] }
        }

        override suspend fun updateDerivedMetrics(
            dateEpochDay: Long,
            hrSampleCount: Int?,
            bodyBatterySampleCount: Int?,
            trimpLoad: Double?,
        ) {
            updateDerivedCalls++
            val current = days[dateEpochDay] ?: return
            days[dateEpochDay] =
                current.copy(
                    hrSampleCount = hrSampleCount,
                    bodyBatterySampleCount = bodyBatterySampleCount,
                    trimpLoad = trimpLoad,
                )
        }

        override suspend fun workoutsBetween(
            from: Long,
            to: Long,
        ): List<WorkoutEntity> = emptyList()

        override suspend fun zoneFloors(dateEpochDay: Long): ZoneFloorsEntity? = zones[dateEpochDay]

        override suspend fun latestZoneFloors(): ZoneFloorsEntity? = zones.maxByOrNull { it.key }?.value

        override suspend fun zoneFloorsBetween(
            from: Long,
            to: Long,
        ): List<ZoneFloorsEntity> = zones.filterKeys { it in from..to }.values.toList()

        override suspend fun workoutsForDay(dateEpochDay: Long): List<WorkoutEntity> = emptyList()
    }

    private object EmptyJournalDao : JournalDao {
        override suspend fun upsert(entry: JournalEntity) = Unit

        override suspend fun entry(dateEpochDay: Long): JournalEntity? = null

        override fun observeEntry(dateEpochDay: Long): Flow<JournalEntity?> = MutableStateFlow(null)

        override suspend fun entriesBetween(
            from: Long,
            to: Long,
        ): List<JournalEntity> = emptyList()

        override fun observeEntriesBetween(
            from: Long,
            to: Long,
        ): Flow<List<JournalEntity>> = MutableStateFlow(emptyList())
    }

    private object EmptyCustomHabitDao : CustomHabitDao {
        override fun observeAll(): Flow<List<CustomHabitEntity>> = MutableStateFlow(emptyList())

        override suspend fun all(): List<CustomHabitEntity> = emptyList()

        override suspend fun upsert(habit: CustomHabitEntity) = Unit

        override suspend fun deleteById(id: String) = Unit
    }
}
