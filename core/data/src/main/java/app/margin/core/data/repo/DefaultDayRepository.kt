package app.margin.core.data.repo

import app.margin.core.data.db.CustomHabitDao
import app.margin.core.data.db.DayDao
import app.margin.core.data.db.DayEntity
import app.margin.core.data.db.DaySummaryRow
import app.margin.core.data.db.JournalDao
import app.margin.core.data.db.ZoneFloorsEntity
import app.margin.core.data.db.decodeSamples
import app.margin.core.domain.model.CustomHabitDefinition
import app.margin.core.domain.model.DayMetrics
import app.margin.core.domain.model.JournalDay
import app.margin.core.domain.scoring.StrainScorer
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

@Singleton
internal class DefaultDayRepository
    @Inject
    constructor(
        private val dayDao: DayDao,
        private val journalDao: JournalDao,
        private val customHabitDao: CustomHabitDao,
    ) : DayRepository {
        override fun observeDay(dateEpochDay: Long): Flow<DayMetrics?> =
            dayDao.observeDay(dateEpochDay).map { entity ->
                entity?.let { loadDay(it) }
            }

        override suspend fun day(dateEpochDay: Long): DayMetrics? {
            val entity = dayDao.day(dateEpochDay) ?: return null
            return loadDay(entity)
        }

        override suspend fun daysBetween(
            fromEpochDay: Long,
            toEpochDay: Long,
        ): List<DayMetrics> {
            val days = dayDao.daysBetween(fromEpochDay, toEpochDay)
            if (days.isEmpty()) return emptyList()
            val workoutsByDay = dayDao.workoutsBetween(fromEpochDay, toEpochDay).groupBy { it.dateEpochDay }
            val zonesByDay = dayDao.zoneFloorsBetween(fromEpochDay, toEpochDay).associateBy { it.dateEpochDay }
            return days.map { entity ->
                EntityMapper.toDomain(
                    entity = entity,
                    workouts = workoutsByDay[entity.dateEpochDay].orEmpty(),
                    zones = zonesByDay[entity.dateEpochDay],
                    includeSeries = true,
                )
            }
        }

        override suspend fun daysSummaryBetween(
            fromEpochDay: Long,
            toEpochDay: Long,
        ): List<DayMetrics> {
            val summaries = dayDao.daysSummaryBetween(fromEpochDay, toEpochDay)
            if (summaries.isEmpty()) return emptyList()
            val workoutsByDay = dayDao.workoutsBetween(fromEpochDay, toEpochDay).groupBy { it.dateEpochDay }
            val zonesByDay = dayDao.zoneFloorsBetween(fromEpochDay, toEpochDay).associateBy { it.dateEpochDay }
            val fallbackZones = zonesByDay.maxByOrNull { it.key }?.value ?: dayDao.latestZoneFloors()
            val hydrated = backfillMissingDerivedMetrics(summaries, zonesByDay, fallbackZones)
            return hydrated.map { summary ->
                EntityMapper.toDomain(
                    summary = summary,
                    workouts = workoutsByDay[summary.dateEpochDay].orEmpty(),
                    zones = zonesByDay[summary.dateEpochDay],
                )
            }
        }

        private suspend fun backfillMissingDerivedMetrics(
            summaries: List<DaySummaryRow>,
            zonesByDay: Map<Long, ZoneFloorsEntity>,
            fallbackZones: ZoneFloorsEntity?,
        ): List<DaySummaryRow> {
            val missingDays = summaries.filter { needsDerivedBackfill(it, zonesByDay[it.dateEpochDay] ?: fallbackZones) }
            if (missingDays.isEmpty()) return summaries

            val fullByDay = dayDao.daysByEpochDays(missingDays.map { it.dateEpochDay }).associateBy { it.dateEpochDay }
            val updatedByDay = HashMap<Long, DaySummaryRow>(missingDays.size)
            for (row in missingDays) {
                val full = fullByDay[row.dateEpochDay] ?: continue
                val updated = computeAndPersistDerived(row, full, zonesByDay[row.dateEpochDay] ?: fallbackZones)
                updatedByDay[row.dateEpochDay] = updated
            }
            return summaries.map { updatedByDay[it.dateEpochDay] ?: it }
        }

        private fun needsDerivedBackfill(
            row: DaySummaryRow,
            zones: ZoneFloorsEntity?,
        ): Boolean {
            val missingCounts =
                (row.hasHrSamples && row.hrSampleCount == null) ||
                    (row.hasBodyBatterySeries && row.bodyBatterySampleCount == null)
            if (missingCounts) return true
            val maxHr = zones?.maxHeartRate
            val resting = row.restingHeartRate ?: zones?.restingHeartRate
            return row.hasHrSamples && row.trimpLoad == null && maxHr != null && resting != null && maxHr > resting
        }

        private suspend fun computeAndPersistDerived(
            row: DaySummaryRow,
            full: DayEntity,
            zones: ZoneFloorsEntity?,
        ): DaySummaryRow {
            val hrSamples = if (full.hrSamplesJson != null) decodeSamples(full.hrSamplesJson) else emptyList()
            val bbSamples = if (full.bodyBatterySeriesJson != null) decodeSamples(full.bodyBatterySeriesJson) else emptyList()
            val hrCount = if (full.hrSamplesJson != null) hrSamples.size else null
            val bbCount = if (full.bodyBatterySeriesJson != null) bbSamples.size else null
            val resting = full.restingHeartRate ?: zones?.restingHeartRate
            val maxHr = zones?.maxHeartRate
            val trimp =
                if (hrSamples.isNotEmpty() && resting != null && maxHr != null) {
                    StrainScorer.trimpLoadFromBpm(hrSamples.asSequence().map { it.value }, resting, maxHr)
                } else {
                    row.trimpLoad
                }
            dayDao.updateDerivedMetrics(row.dateEpochDay, hrCount, bbCount, trimp)
            return row.copy(
                hrSampleCount = hrCount,
                bodyBatterySampleCount = bbCount,
                trimpLoad = trimp,
            )
        }

        override fun observeJournal(dateEpochDay: Long): Flow<JournalDay?> =
            journalDao.observeEntry(dateEpochDay).map { EntityMapper.journalDayFromEntity(it) }

        override fun observeJournalsBetween(
            fromEpochDay: Long,
            toEpochDay: Long,
        ): Flow<List<JournalDay>> =
            journalDao.observeEntriesBetween(fromEpochDay, toEpochDay).map { entities ->
                entities.mapNotNull { EntityMapper.journalDayFromEntity(it) }
            }

        override suspend fun journal(dateEpochDay: Long): JournalDay? = EntityMapper.journalDayFromEntity(journalDao.entry(dateEpochDay))

        override suspend fun journalsBetween(
            fromEpochDay: Long,
            toEpochDay: Long,
        ): List<JournalDay> = journalDao.entriesBetween(fromEpochDay, toEpochDay).mapNotNull { EntityMapper.journalDayFromEntity(it) }

        override suspend fun upsertJournal(entry: JournalDay) {
            journalDao.upsert(EntityMapper.journalEntityFromDomain(entry))
        }

        override fun observeCustomHabits(): Flow<List<CustomHabitDefinition>> =
            customHabitDao.observeAll().map { entities ->
                entities.map { EntityMapper.customHabitToDomain(it) }
            }

        override suspend fun customHabits(): List<CustomHabitDefinition> = customHabitDao.all().map { EntityMapper.customHabitToDomain(it) }

        override suspend fun upsertCustomHabit(habit: CustomHabitDefinition) {
            val existing = customHabitDao.all()
            val existingIndex = existing.indexOfFirst { it.id == habit.id }
            val sortOrder = if (existingIndex >= 0) existing[existingIndex].sortOrder else existing.size
            customHabitDao.upsert(EntityMapper.customHabitFromDomain(habit, sortOrder))
        }

        override suspend fun deleteCustomHabit(id: String) {
            customHabitDao.deleteById(id)
        }

        private suspend fun loadDay(entity: DayEntity): DayMetrics {
            val workouts = dayDao.workoutsForDay(entity.dateEpochDay)
            val zones = dayDao.zoneFloors(entity.dateEpochDay)
            return EntityMapper.toDomain(entity, workouts, zones)
        }
    }
