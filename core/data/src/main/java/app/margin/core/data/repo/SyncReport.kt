package app.margin.core.data.repo

import kotlinx.serialization.Serializable

@Serializable
data class SyncReportEntry(
    val endpoint: String,
    val outcome: String,
) {
    companion object {
        const val OUTCOME_SUCCESS = "success"
        const val OUTCOME_PARSE = "parse"
        const val OUTCOME_DB = "db"
        const val OUTCOME_NETWORK = "network"
        const val OUTCOME_KEY_REJECTED = "key_rejected"
        const val OUTCOME_NO_CONTENT = "no_content"
        const val OUTCOME_NO_BODY_BATTERY_WAKE = "no_body_battery_wake"
        const val OUTCOME_REASON_PREFIX = "reason:"
    }
}

@Serializable
data class SyncReport(
    val entries: List<SyncReportEntry> = emptyList(),
) {
    fun outcomeFor(endpoint: String): String? =
        entries
            .filter { it.endpoint == endpoint }
            .firstOrNull { !it.outcome.startsWith(SyncReportEntry.OUTCOME_REASON_PREFIX) }
            ?.outcome

    fun reasonFor(endpoint: String): String? =
        entries
            .firstOrNull { it.endpoint == endpoint && it.outcome.startsWith(SyncReportEntry.OUTCOME_REASON_PREFIX) }
            ?.outcome
            ?.removePrefix(SyncReportEntry.OUTCOME_REASON_PREFIX)

    fun hasNoSuccessfulEndpoint(): Boolean =
        entries.isNotEmpty() &&
            entries.none {
                it.outcome == SyncReportEntry.OUTCOME_SUCCESS || it.outcome == SyncReportEntry.OUTCOME_NO_CONTENT
            }

    fun failedEndpoints(): List<String> =
        entries
            .filter { it.endpoint != DIAGNOSTIC_ENDPOINT_RESTING_HR_SOURCES }
            .filter { !it.outcome.startsWith(SyncReportEntry.OUTCOME_REASON_PREFIX) }
            .filter {
                it.outcome != SyncReportEntry.OUTCOME_SUCCESS &&
                    it.outcome != SyncReportEntry.OUTCOME_NO_CONTENT &&
                    it.outcome != SyncReportEntry.OUTCOME_NO_BODY_BATTERY_WAKE
            }.map { it.endpoint }

    companion object {
        const val DIAGNOSTIC_ENDPOINT_RESTING_HR_SOURCES = "resting_hr_sources"

        val EMPTY = SyncReport()
    }
}
