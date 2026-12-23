package app.margin.core.data.sync

import app.margin.core.data.db.DayStatsDao
import java.time.LocalDate
import java.time.ZoneId
import javax.inject.Inject
import javax.inject.Named
import javax.inject.Singleton

internal enum class SyncMode {
    STANDARD,
    HISTORY,
}

@Singleton
internal class SyncRunnerRouter
    @Inject
    constructor(
        @param:Named("standard") private val standard: SyncRunner,
        @param:Named("history") private val history: SyncRunner,
        private val dayStatsDao: DayStatsDao,
    ) : SyncRunner {
        override suspend fun run(
            today: LocalDate,
            zone: ZoneId,
        ): SyncOutcome = runForMode(mode = SyncMode.STANDARD, today = today, zone = zone)

        suspend fun runForMode(
            mode: SyncMode,
            today: LocalDate,
            zone: ZoneId,
        ): SyncOutcome =
            if (mode == SyncMode.HISTORY || dayStatsDao.dayCount() < MIN_STORED_DAYS) {
                history.run(today, zone)
            } else {
                standard.run(today, zone)
            }

        companion object {
            const val MIN_STORED_DAYS = 7
        }
    }
