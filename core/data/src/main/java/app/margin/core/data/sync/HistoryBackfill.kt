package app.margin.core.data.sync

import java.time.LocalDate
import java.time.ZoneId
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
internal class HistoryBackfill
    @Inject
    constructor(
        private val coordinator: SyncCoordinator,
    ) : SyncRunner {
        override suspend fun run(
            today: LocalDate,
            zone: ZoneId,
        ): SyncOutcome =
            coordinator.syncWindow(
                today = today,
                zone = zone,
                daysBack = HISTORY_DAYS_BACK,
                includeZones = false,
                trackBodyBatteryAtWake = false,
            )

        companion object {
            const val HISTORY_DAYS_BACK = 30L
        }
    }
