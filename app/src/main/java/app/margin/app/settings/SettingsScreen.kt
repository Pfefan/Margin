package app.margin.app.settings

import android.Manifest
import android.app.LocaleManager
import android.content.pm.PackageManager
import android.os.LocaleList
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.core.content.ContextCompat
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
import app.margin.core.design.theme.Shapes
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
            NotificationsSection(state, events)
            LocalAiSettingsSection(state, events)
            LanguageSection()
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

private enum class AppLanguageOption(
    val tag: String?,
    val labelRes: Int,
) {
    SYSTEM(null, R.string.settings_language_system),
    ENGLISH("en", R.string.settings_language_en),
    GERMAN("de", R.string.settings_language_de),
}

@Composable
private fun LanguageSection() {
    val context = LocalContext.current
    val localeManager = remember(context) { context.getSystemService(LocaleManager::class.java) }
    val currentTag =
        localeManager
            ?.applicationLocales
            ?.takeIf { !it.isEmpty }
            ?.get(0)
            ?.language
    val selected = AppLanguageOption.entries.firstOrNull { it.tag == currentTag } ?: AppLanguageOption.SYSTEM

    SectionCard(title = stringResource(R.string.settings_language_section)) {
        Row(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .clip(Shapes.Pill)
                    .background(Palette.Canvas)
                    .padding(Spacing.Half),
            horizontalArrangement = Arrangement.spacedBy(Spacing.Half),
        ) {
            AppLanguageOption.entries.forEach { option ->
                val isSelected = option == selected
                Box(
                    modifier =
                        Modifier
                            .weight(1f)
                            .clip(Shapes.Pill)
                            .background(if (isSelected) Palette.PrimaryActionTint15 else Color.Transparent)
                            .clickable {
                                localeManager?.applicationLocales =
                                    if (option.tag == null) {
                                        LocaleList.getEmptyLocaleList()
                                    } else {
                                        LocaleList.forLanguageTags(option.tag)
                                    }
                            }.padding(vertical = Spacing.Base),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = stringResource(option.labelRes).uppercase(),
                        style = TypeRamp.MicroLabel,
                        color = if (isSelected) Palette.PrimaryAction else Palette.OnCanvasMid,
                    )
                }
            }
        }
    }
}

@Composable
private fun NotificationsSection(
    state: SettingsUiState,
    events: SettingsEvents,
) {
    val context = LocalContext.current
    var pendingEnable by remember { mutableStateOf<(() -> Unit)?>(null) }
    val permissionLauncher =
        rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            if (granted) pendingEnable?.invoke()
            pendingEnable = null
        }

    fun requestAndRun(onAllowed: () -> Unit) {
        val granted =
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
                PackageManager.PERMISSION_GRANTED
        if (granted) {
            onAllowed()
        } else {
            pendingEnable = onAllowed
            permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    SectionCard(title = stringResource(R.string.settings_notifications_section)) {
        NotificationToggleRow(
            title = stringResource(R.string.settings_notifications_morning_title),
            subtitle = stringResource(R.string.settings_notifications_morning_desc),
            checked = state.morningRecoveryNotificationsEnabled,
            onCheckedChange = { enabled ->
                if (enabled) {
                    requestAndRun { events.onToggleMorningRecoveryNotifications(true) }
                } else {
                    events.onToggleMorningRecoveryNotifications(false)
                }
            },
        )
        HorizontalDivider(color = Palette.Divider)
        NotificationToggleRow(
            title = stringResource(R.string.settings_notifications_bedtime_title),
            subtitle = stringResource(R.string.settings_notifications_bedtime_desc),
            checked = state.bedtimeReminderNotificationsEnabled,
            onCheckedChange = { enabled ->
                if (enabled) {
                    requestAndRun { events.onToggleBedtimeReminderNotifications(true) }
                } else {
                    events.onToggleBedtimeReminderNotifications(false)
                }
            },
        )
    }
}

@Composable
private fun NotificationToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Spacing.Base),
    ) {
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Spacing.Hair)) {
            Text(text = title, style = TypeRamp.Body, color = Palette.OnCanvasHigh)
            Text(text = subtitle, style = TypeRamp.BodySmall, color = Palette.OnCanvasMid)
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}
