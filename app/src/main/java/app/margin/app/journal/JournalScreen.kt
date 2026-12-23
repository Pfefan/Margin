package app.margin.app.journal

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import app.margin.app.R
import app.margin.core.design.components.DivergingImpactBar
import app.margin.core.design.components.EdgeToEdgeScaffold
import app.margin.core.design.components.PrimaryButton
import app.margin.core.design.components.SecondaryButton
import app.margin.core.design.components.SectionCard
import app.margin.core.design.theme.MarginTheme
import app.margin.core.design.theme.Palette
import app.margin.core.design.theme.Shapes
import app.margin.core.design.theme.Spacing
import app.margin.core.design.theme.TypeRamp
import app.margin.core.domain.journal.JournalCorrelations
import app.margin.core.domain.journal.MorningRatingCalibration
import app.margin.core.domain.model.HabitEntry
import app.margin.core.domain.model.JournalHabit
import app.margin.core.domain.model.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import kotlinx.coroutines.launch

@Composable
fun JournalScreen(
    viewModel: JournalViewModel = hiltViewModel(),
    targetEpochDay: Long? = null,
    onBack: (() -> Unit)? = null,
    includeBottomInset: Boolean = true,
) {
    val state by viewModel.state.collectAsState()
    val epochDay =
        targetEpochDay ?: java.time.LocalDate
            .now()
            .toEpochDay()
    // Entries are dated to the morning they belong to: habits describe yesterday, rating describes this morning.
    LaunchedEffect(epochDay) { viewModel.load(LocalDate(epochDay)) }
    JournalScreenContent(state, viewModel, onBack, includeBottomInset)
}

@Composable
internal fun JournalScreenContent(
    state: JournalUiState,
    events: JournalEvents,
    onBack: (() -> Unit)? = null,
    includeBottomInset: Boolean = true,
) {
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val savedMessage = stringResource(R.string.journal_saved)
    val autoFillMessage = stringResource(R.string.journal_autofill_done)
    var showAddHabitDialog by remember { mutableStateOf(false) }

    EdgeToEdgeScaffold(includeBottomInset = includeBottomInset) {
        Box(modifier = Modifier.fillMaxSize()) {
            JournalScrollBody(
                state = state,
                events = events,
                onBack = onBack,
                onShowAddHabit = { showAddHabitDialog = true },
                onNotify = { msg -> scope.launch { snackbarHostState.showSnackbar(msg) } },
                savedMessage = savedMessage,
                autoFillMessage = autoFillMessage,
            )
            SnackbarHost(
                hostState = snackbarHostState,
                modifier = Modifier.align(Alignment.BottomCenter).padding(Spacing.Double),
            )
        }
    }

    if (showAddHabitDialog) {
        AddCustomHabitDialog(
            onConfirm = { name, trackQty, trackTime ->
                events.onAddCustomHabit(name, trackQty, trackTime)
                showAddHabitDialog = false
            },
            onDismiss = { showAddHabitDialog = false },
        )
    }
}

@Suppress("LongParameterList")
@Composable
private fun JournalScrollBody(
    state: JournalUiState,
    events: JournalEvents,
    onBack: (() -> Unit)?,
    onShowAddHabit: () -> Unit,
    onNotify: (String) -> Unit,
    savedMessage: String,
    autoFillMessage: String,
) {
    val haptics = LocalHapticFeedback.current
    Column(
        modifier =
            Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = Spacing.Double, vertical = Spacing.Double),
        verticalArrangement = Arrangement.spacedBy(Spacing.Double),
    ) {
        JournalHeader(state.date, onBack)
        Text(text = stringResource(R.string.journal_hint), style = TypeRamp.BodySmall, color = Palette.OnCanvasMid)
        if (state.canAutoFillYesterday) {
            SecondaryButton(
                text = stringResource(R.string.journal_autofill_yesterday),
                onClick = {
                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    events.onAutoFillYesterday()
                    onNotify(autoFillMessage)
                },
            )
        }
        SectionCard(title = stringResource(R.string.journal_habits_section)) {
            JournalHabit.entries.forEachIndexed { index, habit ->
                if (index > 0) HorizontalDivider(color = Palette.Divider)
                HabitRow(habit, state.entries[habit], events)
            }
        }
        CustomHabitsCard(
            habits = state.customHabits,
            entries = state.customEntries,
            events = events,
            onAddClick = onShowAddHabit,
        )
        SectionCard(title = stringResource(R.string.journal_morning_section)) {
            MorningRatingRow(state.morningRating, events)
        }
        JournalNoteCard(note = state.note, onNoteChanged = events::onNoteChanged)
        PrimaryButton(
            text = stringResource(R.string.journal_save),
            onClick = {
                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                events.onSave()
                if (onBack != null) onBack() else onNotify(savedMessage)
            },
        )
        CalibrationCard(state)
        CorrelationsCard(state)
    }
}

@Composable
private fun JournalHeader(
    date: LocalDate,
    onBack: (() -> Unit)?,
) {
    val subtitle =
        if (date.epochDay > 0L) {
            java.time.LocalDate
                .ofEpochDay(date.epochDay)
                .format(DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM))
        } else {
            null
        }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Spacing.Double),
    ) {
        if (onBack != null) {
            SecondaryButton(text = stringResource(R.string.settings_back), onClick = onBack, fillWidth = false)
        }
        Column {
            Text(
                text = stringResource(R.string.nav_journal).uppercase(),
                style = TypeRamp.SectionTitle,
                color = Palette.OnCanvasHigh,
            )
            if (subtitle != null) {
                Text(text = subtitle.uppercase(), style = TypeRamp.MicroLabel, color = Palette.OnCanvasMid)
            }
        }
    }
}

@Composable
private fun CalibrationCard(state: JournalUiState) {
    SectionCard(title = stringResource(R.string.journal_calibration_section)) {
        if (!state.calibrationReady) {
            Text(
                text =
                    stringResource(
                        R.string.journal_calibration_progress,
                        state.calibrationCount,
                        MorningRatingCalibration.MIN_RATED_DAYS,
                    ),
                style = TypeRamp.Body,
                color = Palette.OnCanvasMid,
            )
            return@SectionCard
        }
        state.calibrationBuckets.forEachIndexed { index, bucket ->
            if (index > 0) HorizontalDivider(color = Palette.Divider)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = stringResource(R.string.journal_calibration_row, bucket.rating),
                    style = TypeRamp.Body,
                    color = Palette.OnCanvasHigh,
                )
                Text(
                    text = stringResource(R.string.journal_calibration_recovery, bucket.meanRecovery, bucket.count),
                    style = TypeRamp.MetricValueSmall,
                    color = Palette.Recovery,
                )
            }
        }
    }
}

@Composable
private fun CorrelationsCard(state: JournalUiState) {
    SectionCard(title = stringResource(R.string.journal_correlations_section)) {
        val hasAnyBars = state.correlationBars.isNotEmpty() || state.customCorrelationBars.isNotEmpty()
        when {
            !state.correlationsReady -> {
                Text(
                    text = stringResource(R.string.journal_correlations_progress, state.entryCount, JournalCorrelations.MIN_ENTRIES),
                    style = TypeRamp.Body,
                    color = Palette.OnCanvasMid,
                )
            }

            !hasAnyBars && state.correlationLines.isEmpty() -> {
                Text(text = stringResource(R.string.journal_correlations_none), style = TypeRamp.Body, color = Palette.OnCanvasMid)
            }

            hasAnyBars -> {
                state.correlationBars.forEach { bar ->
                    DivergingImpactBar(
                        label = habitLabel(bar.habit),
                        deltaPoints = bar.deltaPoints,
                        sampleCount = bar.sampleCount,
                    )
                }
                state.customCorrelationBars.forEach { bar ->
                    DivergingImpactBar(
                        label = bar.habitName,
                        deltaPoints = bar.deltaPoints,
                        sampleCount = bar.sampleCount,
                    )
                }
            }

            else -> {
                state.correlationLines.forEach { line ->
                    Text(text = line, style = TypeRamp.Body, color = Palette.OnCanvasHigh)
                }
            }
        }
    }
}

@Composable
private fun HabitRow(
    habit: JournalHabit,
    entry: HabitEntry?,
    events: JournalEvents,
) {
    val haptics = LocalHapticFeedback.current
    val activeEntry = entry?.takeIf { it.logged }
    Column(verticalArrangement = Arrangement.spacedBy(Spacing.Half)) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(vertical = Spacing.Half),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Spacing.Base),
        ) {
            Text(
                text = habitLabel(habit),
                style = TypeRamp.Body,
                color = Palette.OnCanvasHigh,
                modifier = Modifier.weight(1f),
            )
            if (activeEntry != null && habit.hasQuantity()) {
                JournalQuantityStepper(
                    quantity = activeEntry.quantity ?: DEFAULT_QUANTITY,
                    onChange = { next ->
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        events.onQuantityChanged(habit, next)
                    },
                )
            }
            Switch(
                checked = activeEntry != null,
                onCheckedChange = {
                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    events.onToggleHabit(habit)
                },
            )
        }
        if (activeEntry != null && habit.hasTime()) {
            TimeOfDayStepperRow(
                label = stringResource(R.string.journal_last_time_label),
                minutesOfDay = activeEntry.timeMinutesOfDay ?: DEFAULT_BUILT_IN_TIME,
                onChange = { events.onTimeChanged(habit, it) },
            )
        }
    }
}

private fun JournalHabit.hasQuantity(): Boolean = this == JournalHabit.ALCOHOL || this == JournalHabit.LATE_CAFFEINE

private fun JournalHabit.hasTime(): Boolean =
    this == JournalHabit.LATE_CAFFEINE || this == JournalHabit.LATE_MEAL || this == JournalHabit.ALCOHOL

@Composable
private fun MorningRatingRow(
    rating: Int?,
    events: JournalEvents,
) {
    val haptics = LocalHapticFeedback.current
    Column(verticalArrangement = Arrangement.spacedBy(Spacing.OneHalf)) {
        Text(
            text = stringResource(R.string.journal_morning_rating),
            style = TypeRamp.Body,
            color = Palette.OnCanvasMid,
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(Spacing.Base),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            for (value in MORNING_RATING_RANGE) {
                val selected = rating == value
                Surface(
                    modifier =
                        Modifier
                            .weight(1f)
                            .size(height = Spacing.Sextuple, width = Spacing.Sextuple)
                            .clickable {
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                events.onMorningRating(value)
                            },
                    shape = Shapes.Pill,
                    color = if (selected) Palette.PrimaryActionTint15 else Palette.Canvas,
                    border = BorderStroke(1.dp, if (selected) Palette.PrimaryAction else Palette.Divider),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Text(
                            text = value.toString(),
                            style = TypeRamp.MetricValue,
                            color = if (selected) Palette.PrimaryAction else Palette.OnCanvasMid,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun habitLabel(habit: JournalHabit): String =
    when (habit) {
        JournalHabit.ALCOHOL -> stringResource(R.string.journal_habit_alcohol)
        JournalHabit.LATE_CAFFEINE -> stringResource(R.string.journal_habit_late_caffeine)
        JournalHabit.LATE_MEAL -> stringResource(R.string.journal_habit_late_meal)
        JournalHabit.SCREENS_BEFORE_BED -> stringResource(R.string.journal_habit_screens_before_bed)
        JournalHabit.ILLNESS -> stringResource(R.string.journal_habit_illness)
        JournalHabit.INJURED -> stringResource(R.string.journal_habit_injured)
    }

@Preview(showBackground = true)
@Composable
private fun JournalScreenPreview() {
    MarginTheme {
        JournalScreenContent(
            state =
                JournalUiState(
                    date = LocalDate(PREVIEW_DATE_EPOCH_DAY),
                    entries = mapOf(JournalHabit.ALCOHOL to HabitEntry(logged = true, quantity = PREVIEW_ALCOHOL_QUANTITY)),
                    morningRating = PREVIEW_MORNING_RATING,
                ),
            events = NoOpEvents,
        )
    }
}

private object NoOpEvents : JournalEvents {
    override fun onToggleHabit(habit: JournalHabit) = Unit

    override fun onQuantityChanged(
        habit: JournalHabit,
        quantity: Int?,
    ) = Unit

    override fun onMorningRating(rating: Int) = Unit

    override fun onSave() = Unit
}

private val MORNING_RATING_RANGE = JournalViewModel.MORNING_RATING_RANGE
private const val DEFAULT_QUANTITY = 1
private const val DEFAULT_BUILT_IN_TIME = 20 * 60
private const val PREVIEW_DATE_EPOCH_DAY = 20_000L
private const val PREVIEW_ALCOHOL_QUANTITY = 2
private const val PREVIEW_MORNING_RATING = 4
