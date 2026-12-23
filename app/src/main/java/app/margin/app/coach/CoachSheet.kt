package app.margin.app.coach

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import app.margin.app.R
import app.margin.app.today.TodayUiState
import app.margin.core.design.components.PrimaryButton
import app.margin.core.design.components.SecondaryButton
import app.margin.core.design.components.SectionCard
import app.margin.core.design.theme.Palette
import app.margin.core.design.theme.Shapes
import app.margin.core.design.theme.Spacing
import app.margin.core.design.theme.TypeRamp
import app.margin.core.domain.coach.CoachPromptPreset

@Composable
internal fun LocalCoachOverviewCard(onOpenCoach: () -> Unit) {
    SectionCard(
        title = stringResource(R.string.coach_card_title),
        modifier = Modifier.clickable(onClick = onOpenCoach),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = stringResource(R.string.coach_card_subtitle),
                style = TypeRamp.BodySmall,
                color = Palette.OnCanvasMid,
                modifier = Modifier.weight(1f),
            )
            Text(
                text = stringResource(R.string.coach_card_action).uppercase(),
                style = TypeRamp.MicroLabel,
                color = Palette.PrimaryAction,
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun CoachSheet(
    todayState: TodayUiState,
    onDismiss: () -> Unit,
    viewModel: CoachViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsState()
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = Palette.Surface,
    ) {
        CoachSheetBody(
            state = state,
            onInputChanged = viewModel::onInputChanged,
            onSend = { prompt -> viewModel.sendPrompt(prompt, todayState) },
            onStop = viewModel::stopGeneration,
            onClear = viewModel::clearChat,
        )
    }
}

@Composable
private fun CoachSheetBody(
    state: CoachUiState,
    onInputChanged: (String) -> Unit,
    onSend: (String) -> Unit,
    onStop: () -> Unit,
    onClear: () -> Unit,
) {
    val listState = rememberLazyListState()
    LaunchedEffect(
        state.messages.size,
        state.messages
            .lastOrNull()
            ?.text
            ?.length,
    ) {
        if (state.messages.isNotEmpty()) {
            listState.animateScrollToItem(state.messages.lastIndex)
        }
    }

    Column(
        modifier =
            Modifier
                .fillMaxWidth()
                .padding(horizontal = Spacing.Double, vertical = Spacing.Base),
        verticalArrangement = Arrangement.spacedBy(Spacing.OneHalf),
    ) {
        CoachSheetHeader(state, onClear)
        HorizontalDivider(color = Palette.Divider)
        if (state.messages.isEmpty()) {
            CoachPresetChips(onSelect = onSend)
        } else {
            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxWidth().heightIn(max = CHAT_LIST_MAX_HEIGHT),
                verticalArrangement = Arrangement.spacedBy(Spacing.Base),
            ) {
                items(state.messages, key = { it.id }) { msg ->
                    CoachMessageBubble(msg)
                }
            }
        }
        state.errorMessage?.let { error ->
            Text(text = error, style = TypeRamp.BodySmall, color = Palette.StatusAlert)
        }
        CoachInputBar(
            inputText = state.inputText,
            isGenerating = state.isGenerating,
            onInputChanged = onInputChanged,
            onSend = { onSend(state.inputText) },
            onStop = onStop,
        )
        Spacer(modifier = Modifier.height(Spacing.Double))
    }
}

@Composable
private fun CoachSheetHeader(
    state: CoachUiState,
    onClear: () -> Unit,
) {
    val statusText =
        when (val rt = state.runtimeState) {
            LocalAiRuntimeState.Idle -> state.modelName ?: stringResource(R.string.coach_status_ready)
            LocalAiRuntimeState.Loading -> stringResource(R.string.coach_status_loading)
            is LocalAiRuntimeState.Ready -> stringResource(R.string.coach_status_backend, rt.backendName)
            is LocalAiRuntimeState.Error -> stringResource(R.string.coach_status_error)
        }
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Spacing.Hair)) {
            Text(
                text = stringResource(R.string.coach_card_title).uppercase(),
                style = TypeRamp.SectionTitle,
                color = Palette.OnCanvasHigh,
            )
            Text(text = statusText, style = TypeRamp.MicroLabel, color = Palette.OnCanvasMid)
        }
        if (state.messages.isNotEmpty()) {
            SecondaryButton(text = stringResource(R.string.coach_clear), onClick = onClear, fillWidth = false)
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CoachPresetChips(onSelect: (String) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(Spacing.Base)) {
        Text(
            text = stringResource(R.string.coach_presets_hint),
            style = TypeRamp.BodySmall,
            color = Palette.OnCanvasMid,
        )
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(Spacing.Base),
            verticalArrangement = Arrangement.spacedBy(Spacing.Base),
        ) {
            CoachPromptPreset.entries.forEach { preset ->
                val text = stringResource(presetStringRes(preset))
                Surface(
                    modifier = Modifier.clip(Shapes.Pill).clickable { onSelect(text) },
                    shape = Shapes.Pill,
                    color = Palette.Canvas,
                    border = BorderStroke(1.dp, Palette.BorderSubtle),
                ) {
                    Text(
                        text = text,
                        style = TypeRamp.BodySmall,
                        color = Palette.OnCanvasHigh,
                        modifier = Modifier.padding(horizontal = Spacing.OneHalf, vertical = Spacing.Base),
                    )
                }
            }
        }
    }
}

@Composable
private fun CoachMessageBubble(message: CoachChatMessage) {
    val bg = if (message.isUser) Palette.PrimaryActionTint15 else Palette.Canvas
    val border = if (message.isUser) Palette.PrimaryAction else Palette.BorderSubtle
    val display =
        if (message.text.isBlank() && message.isStreaming) {
            stringResource(R.string.coach_thinking)
        } else {
            message.text
        }
    Box(
        modifier = Modifier.fillMaxWidth(),
        contentAlignment = if (message.isUser) Alignment.CenterEnd else Alignment.CenterStart,
    ) {
        Surface(
            shape = Shapes.Card,
            color = bg,
            border = BorderStroke(1.dp, border),
            modifier = Modifier.fillMaxWidth(if (message.isUser) USER_BUBBLE_WIDTH_FRACTION else 1f),
        ) {
            Text(
                text = display,
                style = TypeRamp.Body,
                color = Palette.OnCanvasHigh,
                modifier = Modifier.padding(Spacing.OneHalf),
            )
        }
    }
}

@Composable
private fun CoachInputBar(
    inputText: String,
    isGenerating: Boolean,
    onInputChanged: (String) -> Unit,
    onSend: () -> Unit,
    onStop: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(Spacing.Base),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        OutlinedTextField(
            value = inputText,
            onValueChange = onInputChanged,
            modifier = Modifier.weight(1f),
            singleLine = true,
            enabled = !isGenerating,
            placeholder = {
                Text(
                    text = stringResource(R.string.coach_input_placeholder),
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
        if (isGenerating) {
            SecondaryButton(text = stringResource(R.string.coach_stop), onClick = onStop, fillWidth = false)
        } else {
            PrimaryButton(
                text = stringResource(R.string.coach_send),
                onClick = onSend,
                enabled = inputText.trim().isNotEmpty(),
                fillWidth = false,
            )
        }
    }
}

private fun presetStringRes(preset: CoachPromptPreset): Int =
    when (preset) {
        CoachPromptPreset.WHY_RECOVERY -> R.string.coach_preset_why_recovery
        CoachPromptPreset.TRAIN_TODAY -> R.string.coach_preset_train_today
        CoachPromptPreset.SLEEP_TONIGHT -> R.string.coach_preset_sleep_tonight
        CoachPromptPreset.WEEKLY_CHECKIN -> R.string.coach_preset_weekly
    }

private val CHAT_LIST_MAX_HEIGHT = 340.dp
private const val USER_BUBBLE_WIDTH_FRACTION = 0.88f
