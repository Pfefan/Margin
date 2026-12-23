package app.margin.app.settings

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import app.margin.app.R
import app.margin.core.design.components.SecondaryButton
import app.margin.core.design.components.SectionCard
import app.margin.core.design.components.StatusRow
import app.margin.core.design.theme.Palette
import app.margin.core.design.theme.Spacing
import app.margin.core.design.theme.TypeRamp
import java.util.Locale

@Composable
internal fun LocalAiSettingsSection(
    state: SettingsUiState,
    events: SettingsEvents,
) {
    val filePicker =
        rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
            if (uri != null) events.onImportLocalAiModel(uri)
        }

    SectionCard(title = stringResource(R.string.settings_local_ai_section)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Spacing.Base),
        ) {
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Spacing.Hair)) {
                Text(
                    text = stringResource(R.string.settings_local_ai_enable_title),
                    style = TypeRamp.Body,
                    color = Palette.OnCanvasHigh,
                )
                Text(
                    text = stringResource(R.string.settings_local_ai_enable_desc),
                    style = TypeRamp.BodySmall,
                    color = Palette.OnCanvasMid,
                )
            }
            Switch(
                checked = state.localAiEnabled,
                onCheckedChange = events::onToggleLocalAi,
            )
        }
        if (state.localAiEnabled || state.localAiModelName != null) {
            HorizontalDivider(color = Palette.Divider)
            LocalAiModelDetails(state, events) {
                filePicker.launch(arrayOf("*/*"))
            }
        }
    }
}

@Composable
private fun LocalAiModelDetails(
    state: SettingsUiState,
    events: SettingsEvents,
    onPickFile: () -> Unit,
) {
    if (state.localAiModelName != null) {
        StatusRow(
            label = stringResource(R.string.settings_local_ai_model_label),
            value = state.localAiModelName,
        )
        StatusRow(
            label = stringResource(R.string.settings_local_ai_size_label),
            value = formatBytes(state.localAiModelSizeBytes),
        )
    } else {
        Text(
            text = stringResource(R.string.settings_local_ai_recommended),
            style = TypeRamp.BodySmall,
            color = Palette.OnCanvasMid,
        )
    }
    state.localAiError?.let { error ->
        Text(text = error, style = TypeRamp.BodySmall, color = Palette.StatusAlert)
    }
    SecondaryButton(
        text =
            if (state.localAiImporting) {
                stringResource(R.string.settings_local_ai_importing)
            } else {
                stringResource(R.string.settings_local_ai_import_action)
            },
        enabled = !state.localAiImporting,
        onClick = onPickFile,
    )
    if (state.localAiModelName != null && !state.localAiImporting) {
        SecondaryButton(
            text = stringResource(R.string.settings_local_ai_remove_action),
            onClick = events::onDeleteLocalAiModel,
        )
    }
}

private fun formatBytes(bytes: Long): String {
    if (bytes <= 0L) return "0 MB"
    val mb = bytes / BYTES_PER_MB
    return if (mb >= MB_PER_GB) {
        String.format(Locale.getDefault(), "%.2f GB", mb / MB_PER_GB)
    } else {
        String.format(Locale.getDefault(), "%.0f MB", mb)
    }
}

private const val BYTES_PER_MB = 1024.0 * 1024.0
private const val MB_PER_GB = 1024.0
