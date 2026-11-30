package app.margin.app.settings

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import app.margin.app.R
import app.margin.core.data.repo.ConnectionTestOutcome
import app.margin.core.data.repo.SyncReport
import app.margin.core.data.repo.SyncReportEntry
import app.margin.core.design.theme.Palette
import java.time.Instant
import java.time.LocalDate

@Composable
internal fun connectionDisplay(state: SettingsUiState): Pair<String, Color> =
    when {
        state.connectionTesting -> {
            stringResource(R.string.settings_connection_testing) to Palette.OnCanvasMid
        }

        state.connectionOutcome == null -> {
            stringResource(R.string.settings_connection_not_tested) to Palette.OnCanvasMid
        }

        else -> {
            outcomeDisplay(state.connectionOutcome)
        }
    }

@Composable
internal fun outcomeDisplay(outcome: ConnectionTestOutcome): Pair<String, Color> =
    when (outcome) {
        ConnectionTestOutcome.CONNECTED -> {
            stringResource(R.string.settings_connection_connected) to Palette.StatusGood
        }

        ConnectionTestOutcome.KEY_REJECTED -> {
            stringResource(R.string.settings_connection_key_rejected) to Palette.StatusAlert
        }

        ConnectionTestOutcome.NO_CONNECTION -> {
            stringResource(R.string.settings_connection_no_connection) to Palette.StatusWarn
        }

        ConnectionTestOutcome.UNEXPECTED_ERROR -> {
            stringResource(R.string.settings_connection_unexpected_error) to Palette.StatusAlert
        }
    }

@Composable
internal fun resultLabel(raw: String): String = stringResource(resultKey(raw))

internal fun resultKey(raw: String): Int =
    when (raw.lowercase()) {
        "success" -> R.string.settings_sync_last_result_success
        "partial" -> R.string.settings_sync_last_result_partial
        "network", "retry" -> R.string.settings_sync_last_result_network
        "key_rejected" -> R.string.settings_sync_last_result_key_rejected
        "parse" -> R.string.settings_sync_last_result_parse
        "db_unreadable" -> R.string.settings_sync_last_result_db_unreadable
        "failure", "failed", "error" -> R.string.settings_sync_last_result_http_error
        else -> if (raw.startsWith("http_")) R.string.settings_sync_last_result_http_error else 0
    }

@Composable
internal fun endpointLabel(endpoint: String): String =
    when (endpoint) {
        "sleep" -> stringResource(R.string.settings_sync_endpoint_sleep)
        "hrv" -> stringResource(R.string.settings_sync_endpoint_hrv)
        "body_battery" -> stringResource(R.string.settings_sync_endpoint_body_battery)
        "steps" -> stringResource(R.string.settings_sync_endpoint_steps)
        "stress" -> stringResource(R.string.settings_sync_endpoint_stress)
        "heart_rate" -> stringResource(R.string.settings_sync_endpoint_heart_rate)
        "user_summary" -> stringResource(R.string.settings_sync_endpoint_user_summary)
        "activities" -> stringResource(R.string.settings_sync_endpoint_activities)
        "hr_zones" -> stringResource(R.string.settings_sync_endpoint_hr_zones)
        else -> endpoint
    }

@Composable
internal fun outcomeLabel(outcome: String): String =
    when (outcome) {
        SyncReportEntry.OUTCOME_SUCCESS -> stringResource(R.string.settings_sync_outcome_success)
        SyncReportEntry.OUTCOME_NO_CONTENT -> stringResource(R.string.settings_sync_outcome_no_content)
        SyncReportEntry.OUTCOME_NO_BODY_BATTERY_WAKE -> stringResource(R.string.settings_sync_outcome_no_body_battery_wake)
        SyncReportEntry.OUTCOME_PARSE -> stringResource(R.string.settings_sync_last_result_parse)
        SyncReportEntry.OUTCOME_NETWORK -> stringResource(R.string.settings_sync_last_result_network)
        SyncReportEntry.OUTCOME_KEY_REJECTED -> stringResource(R.string.settings_sync_last_result_key_rejected)
        else -> if (outcome.startsWith("http_")) outcome else outcome
    }

internal fun formatMillis(millis: Long): String = SettingsViewModel.syncTimeFormatter().format(Instant.ofEpochMilli(millis))

internal fun formatRange(
    first: LocalDate,
    last: LocalDate,
): String {
    val formatter = SettingsViewModel.syncDateFormatter()
    return "${formatter.format(first)} – ${formatter.format(last)}"
}

internal fun SyncReport.hasFailures(): Boolean = failedEndpoints().isNotEmpty()
