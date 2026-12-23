package app.margin.app.journal

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import app.margin.app.R
import app.margin.app.today.formatClockTime
import app.margin.core.design.components.SecondaryButton
import app.margin.core.design.components.SectionCard
import app.margin.core.design.theme.Palette
import app.margin.core.design.theme.Shapes
import app.margin.core.design.theme.Spacing
import app.margin.core.design.theme.TypeRamp
import app.margin.core.domain.model.CustomHabitDefinition
import app.margin.core.domain.model.HabitEntry

@Composable
internal fun TimeOfDayStepperRow(
    label: String,
    minutesOfDay: Int,
    onChange: (Int) -> Unit,
) {
    val haptics = LocalHapticFeedback.current
    val earlierDesc = stringResource(R.string.journal_time_earlier)
    val laterDesc = stringResource(R.string.journal_time_later)
    Row(
        modifier = Modifier.fillMaxWidth().padding(bottom = Spacing.Half),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(text = label, style = TypeRamp.BodySmall, color = Palette.OnCanvasMid)
        Surface(
            shape = Shapes.Pill,
            color = Palette.Canvas,
            border = BorderStroke(1.dp, Palette.Divider),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier =
                        Modifier
                            .size(TIME_STEP_BUTTON_SIZE)
                            .semantics { contentDescription = earlierDesc }
                            .clickable {
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onChange(Math.floorMod(minutesOfDay - TIME_STEP_MINUTES, MINUTES_PER_DAY))
                            },
                    contentAlignment = Alignment.Center,
                ) {
                    Text(text = "\u2212", style = TypeRamp.MetricValueSmall, color = Palette.OnCanvasHigh)
                }
                Text(
                    text = formatClockTime(minutesOfDay),
                    style = TypeRamp.MetricValueSmall,
                    color = Palette.PrimaryAction,
                    modifier = Modifier.padding(horizontal = Spacing.Base),
                )
                Box(
                    modifier =
                        Modifier
                            .size(TIME_STEP_BUTTON_SIZE)
                            .semantics { contentDescription = laterDesc }
                            .clickable {
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onChange(Math.floorMod(minutesOfDay + TIME_STEP_MINUTES, MINUTES_PER_DAY))
                            },
                    contentAlignment = Alignment.Center,
                ) {
                    Text(text = "+", style = TypeRamp.MetricValueSmall, color = Palette.OnCanvasHigh)
                }
            }
        }
    }
}

@Composable
internal fun CustomHabitsCard(
    habits: List<CustomHabitDefinition>,
    entries: Map<String, HabitEntry>,
    events: JournalEvents,
    onAddClick: () -> Unit,
) {
    SectionCard(title = stringResource(R.string.journal_custom_section)) {
        if (habits.isEmpty()) {
            Text(
                text = stringResource(R.string.journal_custom_empty),
                style = TypeRamp.BodySmall,
                color = Palette.OnCanvasMid,
            )
        } else {
            habits.forEachIndexed { index, habit ->
                if (index > 0) HorizontalDivider(color = Palette.Divider)
                CustomHabitRow(habit = habit, entry = entries[habit.id], events = events)
            }
        }
        SecondaryButton(
            text = stringResource(R.string.journal_custom_add),
            onClick = onAddClick,
        )
    }
}

@Composable
private fun CustomHabitRow(
    habit: CustomHabitDefinition,
    entry: HabitEntry?,
    events: JournalEvents,
) {
    val haptics = LocalHapticFeedback.current
    val logged = entry?.logged == true
    val deleteDesc = stringResource(R.string.journal_custom_delete, habit.name)
    Column(verticalArrangement = Arrangement.spacedBy(Spacing.Half)) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(vertical = Spacing.Half),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Spacing.Base),
        ) {
            Text(
                text = habit.name,
                style = TypeRamp.Body,
                color = Palette.OnCanvasHigh,
                modifier = Modifier.weight(1f),
            )
            if (entry != null && entry.logged && habit.supportsQuantity) {
                JournalQuantityStepper(
                    quantity = entry.quantity ?: DEFAULT_CUSTOM_QTY,
                    onChange = { next ->
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        events.onCustomQuantityChanged(habit.id, next)
                    },
                )
            }
            Switch(
                checked = logged,
                onCheckedChange = {
                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    events.onToggleCustomHabit(habit.id)
                },
            )
            Text(
                text = "\u00D7",
                style = TypeRamp.MetricValueSmall,
                color = Palette.OnCanvasFaint,
                modifier =
                    Modifier
                        .semantics { contentDescription = deleteDesc }
                        .clickable { events.onDeleteCustomHabit(habit.id) }
                        .padding(horizontal = Spacing.Half, vertical = Spacing.Half),
            )
        }
        if (entry != null && entry.logged && habit.supportsTime) {
            TimeOfDayStepperRow(
                label = stringResource(R.string.journal_time_label),
                minutesOfDay = entry.timeMinutesOfDay ?: DEFAULT_CUSTOM_TIME,
                onChange = { events.onCustomTimeChanged(habit.id, it) },
            )
        }
    }
}

@Composable
internal fun JournalNoteCard(
    note: String,
    onNoteChanged: (String) -> Unit,
) {
    SectionCard(title = stringResource(R.string.journal_note_section)) {
        OutlinedTextField(
            value = note,
            onValueChange = onNoteChanged,
            modifier = Modifier.fillMaxWidth(),
            minLines = NOTE_MIN_LINES,
            maxLines = NOTE_MAX_LINES,
            placeholder = {
                Text(
                    text = stringResource(R.string.journal_note_placeholder),
                    style = TypeRamp.BodySmall,
                    color = Palette.OnCanvasFaint,
                )
            },
            textStyle = TypeRamp.Body.copy(color = Palette.OnCanvasHigh),
            shape = Shapes.Card,
            colors =
                OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = Palette.PrimaryAction,
                    unfocusedBorderColor = Palette.BorderSubtle,
                    focusedContainerColor = Palette.Canvas,
                    unfocusedContainerColor = Palette.Canvas,
                    cursorColor = Palette.PrimaryAction,
                ),
        )
    }
}

private data class HabitDraft(
    val name: String = "",
    val trackQty: Boolean = false,
    val trackTime: Boolean = false,
)

@Composable
internal fun AddCustomHabitDialog(
    onConfirm: (name: String, supportsQuantity: Boolean, supportsTime: Boolean) -> Unit,
    onDismiss: () -> Unit,
) {
    var draft by remember { mutableStateOf(HabitDraft()) }
    val valid = draft.name.trim().isNotEmpty()
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Palette.Surface,
        title = {
            Text(
                text = stringResource(R.string.journal_custom_dialog_title),
                style = TypeRamp.SectionTitle,
                color = Palette.OnCanvasHigh,
            )
        },
        text = { AddHabitDialogFields(draft = draft, onDraftChange = { draft = it }) },
        confirmButton = {
            TextButton(enabled = valid, onClick = { onConfirm(draft.name.trim(), draft.trackQty, draft.trackTime) }) {
                Text(
                    text = stringResource(R.string.journal_custom_dialog_add),
                    color = if (valid) Palette.PrimaryAction else Palette.OnCanvasFaint,
                )
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(text = stringResource(R.string.settings_cancel), color = Palette.OnCanvasMid)
            }
        },
    )
}

@Composable
private fun AddHabitDialogFields(
    draft: HabitDraft,
    onDraftChange: (HabitDraft) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(Spacing.OneHalf)) {
        OutlinedTextField(
            value = draft.name,
            onValueChange = { onDraftChange(draft.copy(name = it.take(MAX_HABIT_NAME_LENGTH))) },
            singleLine = true,
            placeholder = {
                Text(
                    text = stringResource(R.string.journal_custom_name_placeholder),
                    style = TypeRamp.BodySmall,
                    color = Palette.OnCanvasFaint,
                )
            },
            textStyle = TypeRamp.Body.copy(color = Palette.OnCanvasHigh),
            colors =
                OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = Palette.PrimaryAction,
                    unfocusedBorderColor = Palette.BorderSubtle,
                    focusedContainerColor = Palette.Canvas,
                    unfocusedContainerColor = Palette.Canvas,
                    cursorColor = Palette.PrimaryAction,
                ),
        )
        DialogSwitchRow(stringResource(R.string.journal_custom_track_qty), draft.trackQty) {
            onDraftChange(draft.copy(trackQty = it))
        }
        DialogSwitchRow(stringResource(R.string.journal_custom_track_time), draft.trackTime) {
            onDraftChange(draft.copy(trackTime = it))
        }
    }
}

@Composable
private fun DialogSwitchRow(
    label: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(text = label, style = TypeRamp.Body, color = Palette.OnCanvasHigh)
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@Composable
internal fun JournalQuantityStepper(
    quantity: Int,
    onChange: (Int) -> Unit,
) {
    val decreaseDesc = stringResource(R.string.journal_qty_decrease)
    val increaseDesc = stringResource(R.string.journal_qty_increase)
    Surface(
        shape = Shapes.Pill,
        color = Palette.Canvas,
        border = BorderStroke(1.dp, Palette.Divider),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier =
                    Modifier
                        .size(TIME_STEP_BUTTON_SIZE)
                        .semantics { contentDescription = decreaseDesc }
                        .clickable(enabled = quantity > MIN_CUSTOM_QTY) { onChange(quantity - 1) },
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = "\u2212",
                    style = TypeRamp.MetricValueSmall,
                    color = if (quantity > MIN_CUSTOM_QTY) Palette.OnCanvasHigh else Palette.OnCanvasFaint,
                )
            }
            Text(
                text = quantity.toString(),
                style = TypeRamp.MetricValueSmall,
                color = Palette.PrimaryAction,
                modifier = Modifier.padding(horizontal = Spacing.Half),
            )
            Box(
                modifier =
                    Modifier
                        .size(TIME_STEP_BUTTON_SIZE)
                        .semantics { contentDescription = increaseDesc }
                        .clickable(enabled = quantity < MAX_CUSTOM_QTY) { onChange(quantity + 1) },
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = "+",
                    style = TypeRamp.MetricValueSmall,
                    color = if (quantity < MAX_CUSTOM_QTY) Palette.OnCanvasHigh else Palette.OnCanvasFaint,
                )
            }
        }
    }
}

private val TIME_STEP_BUTTON_SIZE = 36.dp
private const val TIME_STEP_MINUTES = 30
private const val MINUTES_PER_DAY = 1440
private const val DEFAULT_CUSTOM_QTY = 1
private const val MIN_CUSTOM_QTY = 1
private const val MAX_CUSTOM_QTY = 12
private const val DEFAULT_CUSTOM_TIME = 18 * 60
private const val NOTE_MIN_LINES = 2
private const val NOTE_MAX_LINES = 4
private const val MAX_HABIT_NAME_LENGTH = 40
