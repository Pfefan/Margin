package app.margin.app.today

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import app.margin.app.R
import app.margin.core.design.components.SectionCard
import app.margin.core.design.theme.Palette
import app.margin.core.design.theme.Shapes
import app.margin.core.design.theme.Spacing
import app.margin.core.design.theme.TypeRamp
import app.margin.core.domain.insights.BodyBatteryDrainSummary
import app.margin.core.domain.insights.DayWindow
import app.margin.core.domain.insights.HrDipTiming
import app.margin.core.domain.insights.NocturnalHrSummary

@Composable
internal fun WorkoutsCard(
    workouts: List<WorkoutSummaryUi>,
    onSelectWorkout: (WorkoutSummaryUi) -> Unit = {},
) {
    if (workouts.isEmpty()) return
    SectionCard(title = stringResource(R.string.today_workouts_title)) {
        workouts.forEachIndexed { index, workout ->
            if (index > 0) HorizontalDivider(color = Palette.Divider)
            WorkoutRow(workout, onClick = { onSelectWorkout(workout) })
        }
    }
}

@Composable
private fun WorkoutRow(
    workout: WorkoutSummaryUi,
    onClick: () -> Unit,
) {
    val meta =
        buildList {
            add(stringResource(R.string.today_workout_minutes, workout.durationMinutes))
            workout.trainingLoad?.let { add(stringResource(R.string.today_workout_load, it)) }
            workout.aerobicTe?.let { add(stringResource(R.string.today_workout_te, it)) }
        }.joinToString(" · ")
    Column(
        modifier =
            Modifier
                .fillMaxWidth()
                .clip(Shapes.Card)
                .clickable(onClick = onClick)
                .padding(vertical = Spacing.Half),
        verticalArrangement = Arrangement.spacedBy(Spacing.Half),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = workout.name?.takeIf { it.isNotBlank() } ?: stringResource(R.string.today_workout_unnamed),
                style = TypeRamp.Body,
                color = Palette.OnCanvasHigh,
                modifier = Modifier.weight(1f),
            )
            Text(text = meta, style = TypeRamp.MetricValueSmall, color = Palette.Strain)
        }
        ZoneBar(workout.zoneSeconds)
    }
}

@Composable
private fun ZoneBar(zoneSeconds: List<Int>) {
    val total = zoneSeconds.sum()
    if (total <= 0) return
    val colors = listOf(Palette.StrainZone1, Palette.StrainZone2, Palette.StrainZone3, Palette.StrainZone4, Palette.StrainZone5)
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .height(ZONE_BAR_HEIGHT)
                .clip(Shapes.Pill)
                .background(Palette.TrackEmpty),
    ) {
        zoneSeconds.take(colors.size).forEachIndexed { index, seconds ->
            if (seconds > 0) {
                Box(
                    modifier =
                        Modifier
                            .weight(seconds.toFloat() / total)
                            .height(ZONE_BAR_HEIGHT)
                            .background(colors[index]),
                )
            }
        }
    }
}

@Composable
internal fun DerivedSignalsCard(
    nocturnalHr: NocturnalHrSummary?,
    bodyBatteryDrain: BodyBatteryDrainSummary?,
) {
    if (nocturnalHr == null && bodyBatteryDrain == null) return
    SectionCard(title = stringResource(R.string.today_signals_title)) {
        if (nocturnalHr != null) {
            NocturnalHrRow(nocturnalHr)
        }
        if (nocturnalHr != null && bodyBatteryDrain != null) {
            HorizontalDivider(color = Palette.Divider)
        }
        if (bodyBatteryDrain != null) {
            BodyBatteryDrainRow(bodyBatteryDrain)
        }
    }
}

@Composable
private fun NocturnalHrRow(summary: NocturnalHrSummary) {
    val timingText =
        when (summary.timing) {
            HrDipTiming.EARLY -> stringResource(R.string.today_hr_dip_early)
            HrDipTiming.MID -> stringResource(R.string.today_hr_dip_mid)
            HrDipTiming.LATE -> stringResource(R.string.today_hr_dip_late)
        }
    val valueColor =
        when (summary.timing) {
            HrDipTiming.EARLY -> Palette.StatusGood
            HrDipTiming.MID -> Palette.OnCanvasHigh
            HrDipTiming.LATE -> Palette.StatusWarn
        }
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(text = stringResource(R.string.today_hr_dip_label), style = TypeRamp.Body, color = Palette.OnCanvasMid)
        Text(
            text = stringResource(R.string.today_hr_dip_value, summary.lowestBpm, timingText),
            style = TypeRamp.MetricValueSmall,
            color = valueColor,
        )
    }
}

@Composable
private fun BodyBatteryDrainRow(summary: BodyBatteryDrainSummary) {
    Column(verticalArrangement = Arrangement.spacedBy(Spacing.Half)) {
        Text(text = stringResource(R.string.today_bb_drain_label), style = TypeRamp.Body, color = Palette.OnCanvasMid)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            DrainWindowCell(
                label = stringResource(R.string.today_bb_morning),
                drain = summary.morningDrain,
                isPeak = summary.peakWindow == DayWindow.MORNING,
            )
            DrainWindowCell(
                label = stringResource(R.string.today_bb_afternoon),
                drain = summary.afternoonDrain,
                isPeak = summary.peakWindow == DayWindow.AFTERNOON,
            )
            DrainWindowCell(
                label = stringResource(R.string.today_bb_evening),
                drain = summary.eveningDrain,
                isPeak = summary.peakWindow == DayWindow.EVENING,
            )
        }
    }
}

@Composable
private fun DrainWindowCell(
    label: String,
    drain: Int,
    isPeak: Boolean,
) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            text = "-$drain",
            style = TypeRamp.MetricValueSmall,
            color = if (isPeak) Palette.Strain else Palette.OnCanvasHigh,
        )
        Text(
            text = label.uppercase(),
            style = TypeRamp.MicroLabel,
            color = if (isPeak) Palette.OnCanvasHigh else Palette.OnCanvasMid,
        )
    }
}

private val ZONE_BAR_HEIGHT = 6.dp
