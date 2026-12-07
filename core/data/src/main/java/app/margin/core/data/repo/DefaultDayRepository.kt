package app.margin.core.data.repo

import app.margin.core.data.db.DayDao
import app.margin.core.data.db.DayEntity
import app.margin.core.data.db.JournalDao
import app.margin.core.domain.model.DayMetrics
import app.margin.core.domain.model.JournalDay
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
        ): List<DayMetrics> = loadDaysBetween(fromEpochDay, toEpochDay, includeSeries = true)

        override suspend fun daysSummaryBetween(
            fromEpochDay: Long,
            toEpochDay: Long,
        ): List<DayMetrics> = loadDaysBetween(fromEpochDay, toEpochDay, includeSeries = false)

        private suspend fun loadDaysBetween(
            fromEpochDay: Long,
            toEpochDay: Long,
            includeSeries: Boolean,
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
                    includeSeries = includeSeries,
                )
            }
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

        private suspend fun loadDay(entity: DayEntity): DayMetrics {
            val workouts = dayDao.workoutsForDay(entity.dateEpochDay)
            val zones = dayDao.zoneFloors(entity.dateEpochDay)
            return EntityMapper.toDomain(entity, workouts, zones)
        }
    }
