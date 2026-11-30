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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import app.margin.app.R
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
import app.margin.core.domain.model.HabitEntry
import app.margin.core.domain.model.JournalHabit
import app.margin.core.domain.model.LocalDate

@Composable
fun JournalScreen(
    viewModel: JournalViewModel = hiltViewModel(),
    onBack: () -> Unit = {},
) {
    val state by viewModel.state.collectAsState()
    // Entries are dated today: habits describe yesterday, the rating describes this morning.
    LaunchedEffect(Unit) {
        viewModel.load(
            LocalDate(
                java.time.LocalDate
                    .now()
                    .toEpochDay(),
            ),
        )
    }
    JournalScreenContent(state, viewModel, onBack)
}

@Composable
internal fun JournalScreenContent(
    state: JournalUiState,
    events: JournalEvents,
    onBack: () -> Unit = {},
) {
    EdgeToEdgeScaffold {
        Column(
            modifier =
                Modifier
                    .verticalScroll(rememberScrollState())
                    .padding(Spacing.Triple),
            verticalArrangement = Arrangement.spacedBy(Spacing.Triple),
        ) {
            JournalHeader(onBack)
            Text(text = stringResource(R.string.journal_hint), style = TypeRamp.BodySmall, color = Palette.OnCanvasMid)
            SectionCard(title = stringResource(R.string.journal_habits_section)) {
                JournalHabit.entries.forEachIndexed { index, habit ->
                    if (index > 0) HorizontalDivider(color = Palette.Divider)
                    HabitRow(habit, state.entries[habit], events)
                }
            }
            SectionCard(title = stringResource(R.string.journal_morning_section)) {
                MorningRatingRow(state.morningRating, events)
            }
            PrimaryButton(
                text = stringResource(R.string.journal_save),
                onClick = {
                    events.onSave()
                    onBack()
                },
            )
            CorrelationsCard(state)
        }
    }
}

@Composable
private fun JournalHeader(onBack: () -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Spacing.Double),
    ) {
        SecondaryButton(text = stringResource(R.string.settings_back), onClick = onBack, fillWidth = false)
        Text(
            text = stringResource(R.string.journal_habits_section).uppercase(),
            style = TypeRamp.SectionTitle,
            color = Palette.OnCanvasHigh,
        )
    }
}

@Composable
private fun CorrelationsCard(state: JournalUiState) {
    SectionCard(title = stringResource(R.string.journal_correlations_section)) {
        when {
            !state.correlationsReady -> {
                Text(
                    text = stringResource(R.string.journal_correlations_progress, state.entryCount, JournalCorrelations.MIN_ENTRIES),
                    style = TypeRamp.Body,
                    color = Palette.OnCanvasMid,
                )
            }

            state.correlationLines.isEmpty() -> {
                Text(text = stringResource(R.string.journal_correlations_none), style = TypeRamp.Body, color = Palette.OnCanvasMid)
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
    val logged = entry?.logged == true
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = Spacing.Half),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Spacing.Half),
    ) {
        Text(
            text = habitLabel(habit),
            style = TypeRamp.Body,
            color = Palette.OnCanvasHigh,
            modifier = Modifier.weight(1f),
        )
        if (logged && (habit == JournalHabit.ALCOHOL || habit == JournalHabit.LATE_CAFFEINE)) {
            TextField(
                value = entry?.quantity?.toString() ?: "",
                onValueChange = { events.onQuantityChanged(habit, it.toIntOrNull()) },
                modifier = Modifier.size(width = 80.dp, height = 56.dp),
                singleLine = true,
            )
        }
        Switch(checked = logged, onCheckedChange = { events.onToggleHabit(habit) })
    }
}

@Composable
private fun MorningRatingRow(
    rating: Int?,
    events: JournalEvents,
) {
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
                            .clickable { events.onMorningRating(value) },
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

private val MORNING_RATING_RANGE = 1..5
private const val PREVIEW_ALCOHOL_QUANTITY = 2
private const val PREVIEW_MORNING_RATING = 4
private const val PREVIEW_DATE_EPOCH_DAY = 20000L
