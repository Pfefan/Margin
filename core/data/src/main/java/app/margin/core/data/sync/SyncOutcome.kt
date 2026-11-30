package app.margin.core.data.sync

import app.margin.core.data.repo.SyncReport

internal sealed interface SyncOutcome {
    val report: SyncReport

    data class Completed(
        val partial: Boolean,
        override val report: SyncReport,
    ) : SyncOutcome

    data class KeyRejected(
        override val report: SyncReport,
    ) : SyncOutcome

    data class DatabaseUnreadable(
        override val report: SyncReport,
    ) : SyncOutcome
}
