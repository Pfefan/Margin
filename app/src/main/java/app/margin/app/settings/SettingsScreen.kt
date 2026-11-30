package app.margin.app.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.margin.app.R
import app.margin.core.data.db.DatabaseState
import app.margin.core.data.repo.SyncReportEntry
import app.margin.core.design.components.Banner
import app.margin.core.design.components.BannerSeverity
import app.margin.core.design.components.EdgeToEdgeScaffold
import app.margin.core.design.components.LabeledTextField
import app.margin.core.design.components.PrimaryButton
import app.margin.core.design.components.SecondaryButton
import app.margin.core.design.components.SectionCard
import app.margin.core.design.components.StatusRow
import app.margin.core.design.theme.Palette
import app.margin.core.design.theme.Spacing
import app.margin.core.design.theme.TypeRamp

@Composable
fun SettingsScreen(
    viewModel: SettingsViewModel = hiltViewModel(),
    onBack: (() -> Unit)? = null,
    includeBottomInset: Boolean = true,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    SettingsScreenContent(state, viewModel, onBack, includeBottomInset)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SettingsScreenContent(
    state: SettingsUiState,
    events: SettingsEvents,
    onBack: (() -> Unit)?,
    includeBottomInset: Boolean,
) {
    EdgeToEdgeScaffold(includeBottomInset = includeBottomInset) {
        Column(
            modifier =
                Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = Spacing.Double, vertical = Spacing.Double),
            verticalArrangement = Arrangement.spacedBy(Spacing.Double),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(Spacing.Double),
            ) {
                if (onBack != null) {
                    SecondaryButton(text = stringResource(R.string.settings_back), onClick = onBack, fillWidth = false)
                }
                Text(
                    text = stringResource(R.string.settings_title).uppercase(),
                    style = TypeRamp.SectionTitle,
                    color = Palette.OnCanvasHigh,
                )
            }

            ExpiryBanner(state)

            DatabaseRecoverySection(state, events)

            ApiKeySection(state, events)
            ExpirySection(state, events)
            ConnectionSection(state)
            SyncSection(state, events)
            SyncReportSection(state)
            Spacer(modifier = Modifier.height(Spacing.Triple))
        }
    }

    SettingsConfirmDialog(state, events)
}

@Composable
private fun DatabaseRecoverySection(
    state: SettingsUiState,
    events: SettingsEvents,
) {
    if (state.databaseState != DatabaseState.UNREADABLE) return
    SectionCard(title = stringResource(R.string.settings_database_section)) {
        Text(
            text = stringResource(R.string.settings_database_unreadable_message),
            style = TypeRamp.Body,
            color = Palette.OnCanvasMid,
        )
        SecondaryButton(
            text = stringResource(R.string.settings_database_reset_action),
            onClick = { events.onRequestConfirmAction(ConfirmAction.RESET_DATA) },
        )
    }
}

@Composable
private fun ExpiryBanner(state: SettingsUiState) {
    when (state.expiryBanner) {
        ExpiryBanner.NONE -> {}

        ExpiryBanner.WARN -> {
            Banner(
                title = stringResource(R.string.settings_banner_warning_title),
                message = stringResource(R.string.settings_banner_warning_message, state.expiryDaysRemaining?.toInt() ?: 0),
                severity = BannerSeverity.WARNING,
            )
        }

        ExpiryBanner.SOON -> {
            Banner(
                title = stringResource(R.string.settings_banner_soon_title),
                message = stringResource(R.string.settings_banner_soon_message, state.expiryDaysRemaining?.toInt() ?: 0),
                severity = BannerSeverity.WARNING,
            )
        }

        ExpiryBanner.EXPIRED -> {
            Banner(
                title = stringResource(R.string.settings_banner_expired_title),
                message = stringResource(R.string.settings_banner_expired_message),
                severity = BannerSeverity.ERROR,
            )
        }
    }
}

@Composable
private fun ApiKeySection(
    state: SettingsUiState,
    events: SettingsEvents,
) {
    SectionCard(title = stringResource(R.string.settings_api_key_section)) {
        when (state.keyDisplayState) {
            KeyDisplayState.NOT_SET -> {
                ApiKeyNotSet(state, events)
            }

            KeyDisplayState.STORED -> {
                Text(
                    text = stringResource(R.string.settings_api_key_stored),
                    style = TypeRamp.Body,
                    color = Palette.OnCanvasMid,
                )
                SecondaryButton(text = stringResource(R.string.settings_api_key_replace), onClick = {
                    events.onRequestConfirmAction(ConfirmAction.REPLACE_KEY)
                })
                SecondaryButton(text = stringResource(R.string.settings_api_key_delete), onClick = {
                    events.onRequestConfirmAction(ConfirmAction.DELETE_KEY)
                })
            }
        }
    }
}

@Composable
private fun ApiKeyNotSet(
    state: SettingsUiState,
    events: SettingsEvents,
) {
    if (state.keyFieldVisible) {
        LabeledTextField(
            value = state.keyInput,
            onValueChange = events::onKeyInputChanged,
            label = stringResource(R.string.settings_api_key_label),
            masked = true,
            placeholder = stringResource(R.string.settings_api_key_placeholder),
            helperText = stringResource(R.string.settings_api_key_helper),
            errorText = state.keyError?.let { stringResource(R.string.settings_api_key_error_empty) },
        )
        PrimaryButton(text = stringResource(R.string.settings_api_key_save), onClick = events::onSaveKey)
    } else {
        Text(
            text = stringResource(R.string.settings_api_key_not_set),
            style = TypeRamp.Body,
            color = Palette.OnCanvasMid,
        )
        PrimaryButton(text = stringResource(R.string.settings_api_key_save), onClick = { events.onKeyFieldVisibility(true) })
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ExpirySection(
    state: SettingsUiState,
    events: SettingsEvents,
) {
    var pickerOpen by remember { mutableStateOf(false) }
    SectionCard(title = stringResource(R.string.settings_expiry_section)) {
        StatusRow(
            label = stringResource(R.string.settings_expiry_label),
            value = state.expiryDate?.toString() ?: stringResource(R.string.settings_expiry_not_set),
        )
        state.expiryDaysRemaining?.let { days ->
            StatusRow(
                label = stringResource(R.string.settings_expiry_days_remaining),
                value = days.toString(),
                valueColor = expiryColor(state),
            )
        }
        SecondaryButton(text = stringResource(R.string.settings_expiry_pick), onClick = { pickerOpen = true })
    }
    if (pickerOpen) {
        ExpiryPickerDialog(
            initialDate = state.expiryDate,
            onConfirm = { date ->
                events.onExpiryPicked(date)
                pickerOpen = false
            },
            onDismiss = { pickerOpen = false },
        )
    }
}

@Composable
private fun expiryColor(state: SettingsUiState) =
    when (state.expiryBanner) {
        ExpiryBanner.NONE, ExpiryBanner.WARN -> Palette.OnCanvasHigh
        ExpiryBanner.SOON -> Palette.StatusWarn
        ExpiryBanner.EXPIRED -> Palette.StatusAlert
    }

@Composable
private fun ConnectionSection(state: SettingsUiState) {
    SectionCard(title = stringResource(R.string.settings_connection_section)) {
        val (label, color) = connectionDisplay(state)
        StatusRow(
            label = stringResource(R.string.settings_connection_label),
            value = label,
            valueColor = color,
        )
        if (state.connectionOutcome != null && !state.connectionTesting) {
            state.connectionMillis?.let { millis ->
                StatusRow(
                    label = stringResource(R.string.settings_connection_last_check),
                    value = formatMillis(millis),
                )
            }
        }
    }
}

@Composable
private fun SyncSection(
    state: SettingsUiState,
    events: SettingsEvents,
) {
    SectionCard(title = stringResource(R.string.settings_sync_section)) {
        StatusRow(
            label = stringResource(R.string.settings_sync_last_time_label),
            value = state.lastSyncMillis?.let { formatMillis(it) } ?: stringResource(R.string.settings_sync_last_time_never),
        )
        StatusRow(
            label = stringResource(R.string.settings_sync_last_result_label),
            value = state.lastSyncResult?.let { resultLabel(it) } ?: stringResource(R.string.settings_sync_last_result_none),
        )
        StatusRow(label = stringResource(R.string.settings_sync_days_stored_label), value = state.daysStored.toString())
        StatusRow(
            label = stringResource(R.string.settings_sync_range_label),
            value =
                state.storedRangeFirst?.let { first ->
                    formatRange(
                        first,
                        state.storedRangeLast ?: first,
                    )
                } ?: stringResource(R.string.settings_sync_range_none),
        )
        StatusRow(
            label = stringResource(R.string.settings_sync_periodic_label),
            value = stringResource(R.string.settings_sync_periodic_on),
            valueColor = Palette.StatusGood,
        )
        SyncActions(state, events)
    }
}

@Composable
private fun SyncActions(
    state: SettingsUiState,
    events: SettingsEvents,
) {
    PrimaryButton(
        text =
            if (state.syncNowRunning) {
                stringResource(R.string.settings_sync_now_running)
            } else {
                stringResource(R.string.settings_sync_now)
            },
        onClick = events::onSyncNow,
        enabled = !state.syncNowRunning,
    )
    PrimaryButton(
        text =
            if (state.syncNowRunning) {
                stringResource(R.string.settings_sync_history_running)
            } else {
                stringResource(R.string.settings_sync_history)
            },
        onClick = events::onLoadHistory,
        enabled = !state.syncNowRunning,
    )
}

@Composable
private fun SyncReportSection(state: SettingsUiState) {
    val failed = state.syncReport.failedEndpoints()
    if (state.lastSyncMillis == null) return
    if (failed.isEmpty()) return
    SectionCard(title = stringResource(R.string.settings_sync_report_failed_only)) {
        failed.forEach { endpoint -> FailedEndpointRow(state, endpoint) }
    }
}

@Composable
private fun FailedEndpointRow(
    state: SettingsUiState,
    endpoint: String,
) {
    val outcome = state.syncReport.outcomeFor(endpoint) ?: SyncReportEntry.OUTCOME_SUCCESS
    StatusRow(
        label = endpointLabel(endpoint),
        value = outcomeLabel(outcome),
        valueColor = Palette.StatusAlert,
    )
    state.syncReport.reasonFor(endpoint)?.let { reason ->
        Text(
            text = reason,
            style = TypeRamp.BodySmall,
            color = Palette.OnCanvasMid,
        )
    }
}
