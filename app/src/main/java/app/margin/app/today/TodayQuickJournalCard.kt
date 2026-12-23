package app.margin.app.today

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import app.margin.app.R
import app.margin.core.design.components.SecondaryButton
import app.margin.core.design.components.SectionCard
import app.margin.core.design.theme.Palette
import app.margin.core.design.theme.Spacing
import app.margin.core.design.theme.TypeRamp
import app.margin.core.domain.model.CustomHabitDefinition
import app.margin.core.domain.model.JournalDay
import app.margin.core.domain.model.JournalHabit

internal fun buildQuickJournalUi(
    journal: JournalDay?,
    yesterdayJournal: JournalDay?,
    customHabits: List<CustomHabitDefinition>,
): QuickJournalUi {
    val customById = customHabits.associateBy { it.id }
    val loggedBuiltIn =
        journal
            ?.entries
            ?.filterValues { it.logged }
            ?.keys
            ?.toList()
            .orEmpty()
    val loggedCustom =
        journal
            ?.customEntries
            ?.filterValues { it.logged }
            ?.keys
            ?.mapNotNull { customById[it]?.name }
            .orEmpty()
    val hasAnything =
        loggedBuiltIn.isNotEmpty() ||
            loggedCustom.isNotEmpty() ||
            journal?.morningRating != null ||
            !journal?.note.isNullOrBlank()
    val yesterdayHasHabits =
        yesterdayJournal != null &&
            (yesterdayJournal.entries.values.any { it.logged } || yesterdayJournal.customEntries.values.any { it.logged })
    return QuickJournalUi(
        logged = hasAnything,
        loggedBuiltInHabits = loggedBuiltIn,
        loggedCustomNames = loggedCustom,
        morningRating = journal?.morningRating,
        hasNote = !journal?.note.isNullOrBlank(),
        canAutoFillYesterday = !hasAnything && yesterdayHasHabits,
    )
}

@Composable
internal fun QuickJournalCard(
    journal: QuickJournalUi?,
    onOpenJournal: () -> Unit,
    onAutoFillYesterday: () -> Unit,
) {
    if (journal == null) return
    SectionCard(
        title = stringResource(R.string.today_quick_journal_title),
        modifier = Modifier.clickable(onClick = onOpenJournal),
    ) {
        if (journal.logged) {
            LoggedJournalSummary(journal)
        } else {
            UnloggedJournalPrompt(
                canAutoFill = journal.canAutoFillYesterday,
                onOpenJournal = onOpenJournal,
                onAutoFillYesterday = onAutoFillYesterday,
            )
        }
    }
}

@Composable
private fun LoggedJournalSummary(journal: QuickJournalUi) {
    val labels =
        buildList {
            journal.loggedBuiltInHabits.forEach { add(quickHabitLabel(it)) }
            addAll(journal.loggedCustomNames)
        }
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Spacing.Hair)) {
            val summaryText =
                if (labels.isNotEmpty()) {
                    labels.joinToString(" · ")
                } else {
                    stringResource(R.string.today_quick_journal_clean)
                }
            Text(text = summaryText, style = TypeRamp.Body, color = Palette.OnCanvasHigh)
            if (journal.hasNote) {
                Text(
                    text = stringResource(R.string.today_quick_journal_note_saved),
                    style = TypeRamp.BodySmall,
                    color = Palette.OnCanvasMid,
                )
            }
        }
        journal.morningRating?.let { rating ->
            Text(
                text = "$rating/5",
                style = TypeRamp.MetricValueSmall,
                color = Palette.PrimaryAction,
            )
        }
    }
}

@Composable
private fun UnloggedJournalPrompt(
    canAutoFill: Boolean,
    onOpenJournal: () -> Unit,
    onAutoFillYesterday: () -> Unit,
) {
    Text(
        text = stringResource(R.string.today_quick_journal_prompt),
        style = TypeRamp.BodySmall,
        color = Palette.OnCanvasMid,
    )
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(Spacing.Base),
    ) {
        if (canAutoFill) {
            SecondaryButton(
                text = stringResource(R.string.today_quick_journal_autofill),
                onClick = onAutoFillYesterday,
                modifier = Modifier.weight(1f),
            )
        }
        SecondaryButton(
            text = stringResource(R.string.today_quick_journal_open),
            onClick = onOpenJournal,
            modifier = Modifier.weight(1f),
        )
    }
}

@Composable
private fun quickHabitLabel(habit: JournalHabit): String =
    when (habit) {
        JournalHabit.ALCOHOL -> stringResource(R.string.journal_habit_alcohol)
        JournalHabit.LATE_CAFFEINE -> stringResource(R.string.journal_habit_late_caffeine)
        JournalHabit.LATE_MEAL -> stringResource(R.string.journal_habit_late_meal)
        JournalHabit.SCREENS_BEFORE_BED -> stringResource(R.string.journal_habit_screens_before_bed)
        JournalHabit.ILLNESS -> stringResource(R.string.journal_habit_illness)
        JournalHabit.INJURED -> stringResource(R.string.journal_habit_injured)
    }
