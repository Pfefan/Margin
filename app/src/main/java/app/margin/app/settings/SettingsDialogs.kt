package app.margin.app.settings

import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import app.margin.app.R
import app.margin.core.design.theme.Palette
import app.margin.core.design.theme.TypeRamp
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

@Composable
internal fun SettingsConfirmDialog(
    state: SettingsUiState,
    events: SettingsEvents,
) {
    when (state.confirmAction) {
        ConfirmAction.NONE -> {}

        ConfirmAction.DELETE_KEY -> {
            SettingsConfirmDialog(
                title = stringResource(R.string.settings_api_key_delete_confirm_title),
                message = stringResource(R.string.settings_api_key_delete_confirm_message),
                onConfirm = events::onConfirmAction,
                onDismiss = events::onCancelConfirm,
            )
        }

        ConfirmAction.REPLACE_KEY -> {
            SettingsConfirmDialog(
                title = stringResource(R.string.settings_api_key_replace_confirm_title),
                message = stringResource(R.string.settings_api_key_replace_confirm_message),
                onConfirm = events::onConfirmAction,
                onDismiss = events::onCancelConfirm,
            )
        }

        ConfirmAction.RESET_DATA -> {
            SettingsConfirmDialog(
                title = stringResource(R.string.settings_database_reset_confirm_title),
                message = stringResource(R.string.settings_database_reset_confirm_message),
                onConfirm = events::onConfirmAction,
                onDismiss = events::onCancelConfirm,
            )
        }
    }
}

@Composable
private fun SettingsConfirmDialog(
    title: String,
    message: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title, style = TypeRamp.SectionTitle, color = Palette.OnCanvasHigh) },
        text = { Text(message, style = TypeRamp.Body, color = Palette.OnCanvasMid) },
        confirmButton = {
            TextButton(onClick = onConfirm) {
                Text(stringResource(R.string.settings_confirm), color = Palette.StatusAlert)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.settings_cancel), color = Palette.OnCanvasHigh)
            }
        },
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ExpiryPickerDialog(
    initialDate: LocalDate?,
    onConfirm: (LocalDate) -> Unit,
    onDismiss: () -> Unit,
) {
    val initialMillis = initialDate?.atStartOfDay(ZoneOffset.UTC)?.toInstant()?.toEpochMilli()
    val pickerState = rememberDatePickerState(initialSelectedDateMillis = initialMillis)
    DatePickerDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(onClick = {
                pickerState.selectedDateMillis?.let { millis ->
                    onConfirm(Instant.ofEpochMilli(millis).atZone(ZoneOffset.UTC).toLocalDate())
                }
            }) {
                Text(stringResource(R.string.settings_confirm))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.settings_cancel))
            }
        },
    ) {
        DatePicker(state = pickerState)
    }
}
