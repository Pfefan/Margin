package app.margin.core.data.sync

import app.margin.core.data.db.DayStatsDao
import app.margin.core.data.repo.SyncReport
import app.margin.core.data.repo.SyncReportEntry
import java.time.LocalDate
import java.time.ZoneId
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.delay

@Singleton
internal class HistoryBackfill
    @Inject
    constructor(
        private val coordinator: SyncCoordinator,
        private val dayStatsDao: DayStatsDao,
    ) : SyncRunner {
        internal var chunkDelayMillis: Long = DEFAULT_CHUNK_DELAY_MS
        internal var maxChunks: Int = MAX_CHUNKS

        override suspend fun run(
            today: LocalDate,
            zone: ZoneId,
        ): SyncOutcome {
            val allEntries = mutableListOf<SyncReportEntry>()
            var anyPartial = false
            var chunkEnd = initialChunkEnd(today)
            var isFirst = true

            repeat(maxChunks) {
                val chunkStart = chunkEnd.minusDays(CHUNK_DAYS_BACK)
                val countBefore = dayStatsDao.dayCount()
                val earliestBefore = dayStatsDao.earliestDay()

                val outcome =
                    coordinator.syncRange(
                        from = chunkStart,
                        to = chunkEnd,
                        zone = zone,
                        includeZones = isFirst,
                        trackBodyBatteryAtWake = false,
                    )
                isFirst = false

                when (outcome) {
                    is SyncOutcome.KeyRejected,
                    is SyncOutcome.DatabaseUnreadable,
                    -> {
                        return outcome
                    }

                    is SyncOutcome.Completed -> {
                        allEntries.addAll(outcome.report.entries)
                        if (outcome.partial) anyPartial = true
                    }
                }

                val countAfter = dayStatsDao.dayCount()
                val earliestAfter = dayStatsDao.earliestDay()
                val madeProgress = countAfter > countBefore || (earliestAfter != null && earliestAfter != earliestBefore)
                if (!madeProgress) {
                    return SyncOutcome.Completed(partial = anyPartial, report = SyncReport(allEntries))
                }

                chunkEnd = chunkStart.minusDays(1L)
                if (chunkDelayMillis > 0L) delay(chunkDelayMillis)
            }
            return SyncOutcome.Completed(partial = anyPartial, report = SyncReport(allEntries))
        }

        private suspend fun initialChunkEnd(today: LocalDate): LocalDate {
            val earliest = dayStatsDao.earliestDay() ?: return today
            val recentCutoff = today.minusDays(RECENT_WINDOW_DAYS).toEpochDay()
            return if (earliest >= recentCutoff) {
                today
            } else {
                LocalDate.ofEpochDay(earliest).minusDays(1L)
            }
        }

        companion object {
            const val HISTORY_DAYS_BACK = 30L
            private const val CHUNK_DAYS_BACK = 30L
            private const val RECENT_WINDOW_DAYS = 5L
            private const val MAX_CHUNKS = 12
            private const val DEFAULT_CHUNK_DELAY_MS = 1_500L
        }
    }
