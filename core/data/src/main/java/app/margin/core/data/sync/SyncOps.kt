package app.margin.core.data.sync

import app.margin.core.data.api.ApiResult
import app.margin.core.data.repo.SyncReport
import app.margin.core.data.repo.SyncReportEntry
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.coroutines.cancellation.CancellationException

internal inline fun <T> runCatchingSuspend(block: () -> T): Result<T> =
    try {
        Result.success(block())
    } catch (cancelled: CancellationException) {
        throw cancelled
    } catch (failure: Exception) {
        Result.failure(failure)
    }

internal class RunContext {
    val entries = mutableListOf<SyncReportEntry>()
    val restingHrSources = mutableMapOf<SyncUpserts.RestingHeartRateSource, Int>()
}

@Singleton
internal class SyncOps
    @Inject
    constructor() {
        fun record(
            run: RunContext,
            endpoint: String,
            result: ApiResult<*>,
        ) {
            val outcome =
                when (result) {
                    is ApiResult.Success -> SyncReportEntry.OUTCOME_SUCCESS
                    is ApiResult.NoContent -> SyncReportEntry.OUTCOME_NO_CONTENT
                    is ApiResult.KeyRejected -> SyncReportEntry.OUTCOME_KEY_REJECTED
                    is ApiResult.NetworkFailure -> SyncReportEntry.OUTCOME_NETWORK
                    is ApiResult.ParseFailure -> SyncReportEntry.OUTCOME_PARSE
                    is ApiResult.HttpFailure -> "http_${result.code}"
                }
            run.entries.add(SyncReportEntry(endpoint, outcome))
            if (result is ApiResult.ParseFailure && result.cause.isNotBlank()) {
                run.entries.add(SyncReportEntry(endpoint, SyncReportEntry.OUTCOME_REASON_PREFIX + result.cause))
            }
        }

        fun buildOutcome(run: RunContext): SyncOutcome {
            val restingHrSources = run.restingHrSources
            val entries = run.entries
            if (restingHrSources.isNotEmpty()) {
                val text =
                    restingHrSources.entries
                        .sortedBy { it.key.ordinal }
                        .joinToString(";") { "${it.key.name.lowercase()}=${it.value}" }
                entries.add(SyncReportEntry(SyncCoordinator.ENDPOINT_RESTING_HR_SOURCES, text))
            }
            val report = SyncReport(entries.toList())
            val rejected = entries.firstOrNull { it.outcome == SyncReportEntry.OUTCOME_KEY_REJECTED }
            if (rejected != null) return SyncOutcome.KeyRejected(report)
            val partial = report.failedEndpoints().isNotEmpty()
            return SyncOutcome.Completed(partial = partial, report = report)
        }
    }
