package app.margin.core.data.sync

import app.margin.core.data.repo.SyncReport
import java.time.LocalDate
import java.time.ZoneId

internal interface SyncRunner {
    suspend fun run(
        today: LocalDate,
        zone: ZoneId,
    ): SyncOutcome

    companion object {
        val EMPTY_REPORT: SyncReport = SyncReport.EMPTY
    }
}
