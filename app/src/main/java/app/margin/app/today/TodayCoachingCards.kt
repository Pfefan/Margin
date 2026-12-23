package app.margin.app.today

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLocale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import app.margin.app.R
import app.margin.core.design.components.IntradayLineChart
import app.margin.core.design.components.SectionCard
import app.margin.core.design.theme.Palette
import app.margin.core.design.theme.Shapes
import app.margin.core.design.theme.Spacing
import app.margin.core.design.theme.TypeRamp
import app.margin.core.domain.insights.GuidanceItem
import app.margin.core.domain.insights.GuidanceTone
import app.margin.core.domain.insights.SleepGoalMode
import app.margin.core.domain.insights.SleepPlanSummary
import app.margin.core.domain.insights.StrainMode
import app.margin.core.domain.model.JournalHabit
import kotlin.math.roundToInt

@Composable
internal fun DailyGuidanceCard(items: List<GuidanceItem>) {
    if (items.isEmpty()) return
    SectionCard(title = stringResource(R.string.guidance_title)) {
        items.forEachIndexed { index, item ->
            if (index > 0) HorizontalDivider(color = Palette.Divider)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(Spacing.OneHalf),
                verticalAlignment = Alignment.Top,
            ) {
                Box(
                    modifier =
                        Modifier
                            .padding(top = DOT_TOP_OFFSET)
                            .size(DOT_SIZE)
                            .clip(CircleShape)
                            .background(toneColor(item.tone)),
                )
                Text(
                    text = guidanceText(item),
                    style = TypeRamp.Body,
                    color = Palette.OnCanvasHigh,
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

@Composable
internal fun SleepPlannerCard(
    plan: SleepPlanSummary,
    onSelectGoal: (SleepGoalMode) -> Unit,
    onAdjustWakeMinutes: (Int) -> Unit,
) {
    SectionCard(title = stringResource(R.string.sleep_planner_title)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(Spacing.Half)) {
                Text(
                    text = stringResource(R.string.sleep_planner_bedtime).uppercase(),
                    style = TypeRamp.MicroLabel,
                    color = Palette.OnCanvasMid,
                )
                Text(
                    text = formatClockTime(plan.recommendedBedtimeMinutesOfDay),
                    style = TypeRamp.GaugeValue,
                    color = Palette.Sleep,
                )
            }
            WakeTargetStepper(
                wakeMinutes = plan.targetWakeMinutesOfDay,
                onAdjust = onAdjustWakeMinutes,
            )
        }
        SleepGoalSelector(selected = plan.goal, onSelect = onSelectGoal)
        HorizontalDivider(color = Palette.Divider)
        PlanStatRow(stringResource(R.string.sleep_planner_tonight_need), formatDurationMinutes(plan.tonightNeedMinutes))
        PlanStatRow(stringResource(R.string.sleep_planner_time_in_bed), formatDurationMinutes(plan.timeInBedMinutes))
        PlanStatRow(
            label = stringResource(R.string.sleep_planner_debt),
            value = if (plan.sleepDebtMinutes > 0) "+${formatDurationMinutes(plan.sleepDebtMinutes)}" else "0m",
            valueColor = if (plan.sleepDebtMinutes >= HIGH_DEBT_MINUTES) Palette.StatusWarn else Palette.OnCanvasHigh,
        )
        if (plan.strainAddMinutes > 0) {
            PlanStatRow(stringResource(R.string.sleep_planner_strain_add), "+${plan.strainAddMinutes}m")
        }
        plan.consistencyPercent?.let { pct ->
            val color = if (pct >= GOOD_CONSISTENCY) Palette.StatusGood else Palette.StatusWarn
            PlanStatRow(stringResource(R.string.sleep_planner_consistency), "$pct%", color)
        }
    }
}

@Composable
private fun WakeTargetStepper(
    wakeMinutes: Int,
    onAdjust: (Int) -> Unit,
) {
    val earlierCd = stringResource(R.string.sleep_planner_wake_earlier)
    val laterCd = stringResource(R.string.sleep_planner_wake_later)
    Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(Spacing.Half)) {
        Text(
            text = stringResource(R.string.sleep_planner_wake).uppercase(),
            style = TypeRamp.MicroLabel,
            color = Palette.OnCanvasMid,
        )
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Spacing.Base),
        ) {
            StepPill(symbol = "−", description = earlierCd) { onAdjust(-WAKE_STEP_MINUTES) }
            Text(
                text = formatClockTime(wakeMinutes),
                style = TypeRamp.MetricValue,
                color = Palette.OnCanvasHigh,
            )
            StepPill(symbol = "+", description = laterCd) { onAdjust(WAKE_STEP_MINUTES) }
        }
    }
}

@Composable
private fun StepPill(
    symbol: String,
    description: String,
    onClick: () -> Unit,
) {
    Box(
        modifier =
            Modifier
                .size(STEP_PILL_SIZE)
                .clip(CircleShape)
                .background(Palette.Canvas)
                .border(1.dp, Palette.BorderSubtle, CircleShape)
                .clickable(onClick = onClick)
                .semantics { contentDescription = description },
        contentAlignment = Alignment.Center,
    ) {
        Text(text = symbol, style = TypeRamp.MetricValueSmall, color = Palette.OnCanvasHigh)
    }
}

@Composable
private fun SleepGoalSelector(
    selected: SleepGoalMode,
    onSelect: (SleepGoalMode) -> Unit,
) {
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .clip(Shapes.Pill)
                .background(Palette.Canvas)
                .padding(Spacing.Half),
        horizontalArrangement = Arrangement.spacedBy(Spacing.Half),
    ) {
        SleepGoalMode.entries.forEach { goal ->
            val isSelected = goal == selected
            Box(
                modifier =
                    Modifier
                        .weight(1f)
                        .clip(Shapes.Pill)
                        .background(if (isSelected) Palette.Sleep.copy(alpha = GOAL_SELECTED_ALPHA) else Color.Transparent)
                        .clickable { onSelect(goal) }
                        .padding(vertical = Spacing.Base),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = sleepGoalLabel(goal),
                    style = TypeRamp.MicroLabel,
                    color = if (isSelected) Palette.Sleep else Palette.OnCanvasMid,
                )
            }
        }
    }
}

@Composable
private fun PlanStatRow(
    label: String,
    value: String,
    valueColor: Color = Palette.OnCanvasHigh,
) {
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(text = label, style = TypeRamp.Body, color = Palette.OnCanvasMid)
        Text(text = value, style = TypeRamp.MetricValueSmall, color = valueColor)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun WorkoutDetailSheet(
    workout: WorkoutSummaryUi,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = Palette.Surface,
    ) {
        WorkoutDetailBody(workout)
    }
}

@Composable
private fun WorkoutDetailBody(workout: WorkoutSummaryUi) {
    val locale = LocalLocale.current.platformLocale
    val title = workout.name?.takeIf { it.isNotBlank() } ?: stringResource(R.string.today_workout_unnamed)
    Column(
        modifier =
            Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = Spacing.Double, vertical = Spacing.Base),
        verticalArrangement = Arrangement.spacedBy(Spacing.OneHalf),
    ) {
        Text(text = title, style = TypeRamp.SectionTitle, color = Palette.OnCanvasHigh)
        WorkoutStatsSection(workout, locale)
        if (workout.hrSamples.size >= 2) {
            HorizontalDivider(color = Palette.Divider)
            WorkoutHrCurveSection(workout)
        }
        HorizontalDivider(color = Palette.Divider)
        Text(
            text = stringResource(R.string.workout_detail_zones).uppercase(),
            style = TypeRamp.MicroLabel,
            color = Palette.OnCanvasMid,
        )
        WorkoutZoneBreakdown(workout.zoneSeconds)
        Spacer(modifier = Modifier.height(Spacing.Triple))
    }
}

@Composable
private fun WorkoutStatsSection(
    workout: WorkoutSummaryUi,
    locale: java.util.Locale,
) {
    PlanStatRow(
        stringResource(R.string.workout_detail_duration),
        stringResource(R.string.today_workout_minutes, workout.durationMinutes),
        Palette.Strain,
    )
    workout.activityStrain21?.let {
        PlanStatRow(
            stringResource(R.string.workout_detail_strain),
            String.format(locale, "%.1f", it),
            Palette.Strain,
        )
    }
    workout.avgHrBpm?.let {
        PlanStatRow(stringResource(R.string.workout_detail_avg_hr), "$it bpm")
    }
    workout.maxHrBpm?.let {
        PlanStatRow(stringResource(R.string.workout_detail_max_hr), "$it bpm")
    }
    workout.trainingLoad?.let {
        PlanStatRow(stringResource(R.string.workout_detail_load), it.toString())
    }
    workout.aerobicTe?.let {
        PlanStatRow(stringResource(R.string.workout_detail_aerobic), String.format(locale, "%.1f", it))
    }
    workout.anaerobicTe?.let {
        PlanStatRow(stringResource(R.string.workout_detail_anaerobic), String.format(locale, "%.1f", it))
    }
    workout.bodyBatteryDrain?.let {
        PlanStatRow(stringResource(R.string.workout_detail_bb_drain), "-$it")
    }
}

@Composable
private fun WorkoutHrCurveSection(workout: WorkoutSummaryUi) {
    val formatter =
        remember {
            java.time.format.DateTimeFormatter
                .ofPattern("HH:mm")
                .withZone(java.time.ZoneId.systemDefault())
        }
    Text(
        text = stringResource(R.string.workout_detail_hr_curve).uppercase(),
        style = TypeRamp.MicroLabel,
        color = Palette.OnCanvasMid,
    )
    IntradayLineChart(
        points = workout.hrSamples,
        lineColor = Palette.Strain,
        referenceValue = workout.avgHrBpm?.toDouble(),
        valueFormatter = { "${it.roundToInt()} bpm" },
        timeFormatter = { millis -> formatter.format(java.time.Instant.ofEpochMilli(millis)) },
    )
}

@Composable
private fun WorkoutZoneBreakdown(zoneSeconds: List<Int>) {
    val total = zoneSeconds.sum()
    if (total <= 0) {
        Text(text = stringResource(R.string.workout_zones_empty), style = TypeRamp.BodySmall, color = Palette.OnCanvasFaint)
        return
    }
    val labels =
        listOf(
            stringResource(R.string.workout_zone_1),
            stringResource(R.string.workout_zone_2),
            stringResource(R.string.workout_zone_3),
            stringResource(R.string.workout_zone_4),
            stringResource(R.string.workout_zone_5),
        )
    val colors =
        listOf(
            Palette.StrainZone1,
            Palette.StrainZone2,
            Palette.StrainZone3,
            Palette.StrainZone4,
            Palette.StrainZone5,
        )
    Column(verticalArrangement = Arrangement.spacedBy(Spacing.Base)) {
        labels.forEachIndexed { idx, label ->
            val secs = zoneSeconds.getOrElse(idx) { 0 }
            val pct = ((secs.toDouble() / total) * PERCENT_SCALE).roundToInt()
            val mins = (secs / SECONDS_PER_MINUTE.toDouble()).roundToInt()
            ZoneDetailRow(label = label, minutes = mins, percent = pct, color = colors[idx])
        }
    }
}

@Composable
private fun ZoneDetailRow(
    label: String,
    minutes: Int,
    percent: Int,
    color: Color,
) {
    val fraction = (percent / PERCENT_SCALE.toFloat()).coerceIn(MIN_BAR_FRACTION, 1f)
    Column(verticalArrangement = Arrangement.spacedBy(Spacing.Half)) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(text = label, style = TypeRamp.Body, color = Palette.OnCanvasHigh)
            Text(text = "${minutes}m · $percent%", style = TypeRamp.MetricValueSmall, color = color)
        }
        Box(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .height(ZONE_DETAIL_BAR_HEIGHT)
                    .clip(Shapes.Pill)
                    .background(Palette.TrackEmpty),
        ) {
            if (percent > 0) {
                Box(
                    modifier =
                        Modifier
                            .fillMaxWidth(fraction)
                            .height(ZONE_DETAIL_BAR_HEIGHT)
                            .clip(Shapes.Pill)
                            .background(color),
                )
            }
        }
    }
}

@Composable
private fun sleepGoalLabel(goal: SleepGoalMode): String =
    when (goal) {
        SleepGoalMode.PEAK -> stringResource(R.string.sleep_goal_peak)
        SleepGoalMode.PERFORM -> stringResource(R.string.sleep_goal_perform)
        SleepGoalMode.GET_BY -> stringResource(R.string.sleep_goal_get_by)
    }

@Composable
private fun guidanceText(item: GuidanceItem): String =
    when (item) {
        GuidanceItem.IllnessRest -> {
            stringResource(R.string.guidance_illness)
        }

        GuidanceItem.LateHrDipAction -> {
            stringResource(R.string.guidance_late_hr_dip)
        }

        is GuidanceItem.StrainTarget -> {
            strainGuidanceText(item)
        }

        is GuidanceItem.SleepDebtAction -> {
            stringResource(
                R.string.guidance_sleep_debt,
                formatDurationMinutes(item.debtMinutes),
                formatClockTime(item.bedtimeMinutesOfDay),
            )
        }

        is GuidanceItem.BedtimeConsistencyAction -> {
            stringResource(
                R.string.guidance_sleep_consistency,
                item.consistencyPercent,
                formatClockTime(item.bedtimeMinutesOfDay),
            )
        }

        is GuidanceItem.HabitDriverAction -> {
            val habitName = habitLabel(item.habit)
            if (item.deltaPoints < 0) {
                stringResource(R.string.guidance_habit_negative, habitName, item.deltaPoints, item.sampleCount)
            } else {
                stringResource(R.string.guidance_habit_positive, habitName, item.deltaPoints, item.sampleCount)
            }
        }
    }

@Composable
private fun strainGuidanceText(item: GuidanceItem.StrainTarget): String =
    when (item.mode) {
        StrainMode.PUSH -> stringResource(R.string.guidance_strain_push, item.low, item.high)
        StrainMode.MODERATE -> stringResource(R.string.guidance_strain_moderate, item.low, item.high)
        StrainMode.RECOVER -> stringResource(R.string.guidance_strain_recover, item.high)
        StrainMode.TARGET_HIT -> stringResource(R.string.guidance_strain_hit, item.low, item.high)
        StrainMode.OVERREACH -> stringResource(R.string.guidance_strain_overreach, item.high)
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

private fun toneColor(tone: GuidanceTone): Color =
    when (tone) {
        GuidanceTone.POSITIVE -> Palette.StatusGood
        GuidanceTone.CAUTION -> Palette.StatusWarn
        GuidanceTone.WARNING -> Palette.StatusAlert
        GuidanceTone.NEUTRAL -> Palette.Strain
    }

internal fun formatClockTime(minutesOfDay: Int): String {
    val wrapped = Math.floorMod(minutesOfDay, MINUTES_PER_DAY)
    val h = wrapped / MINUTES_PER_HOUR
    val m = wrapped % MINUTES_PER_HOUR
    return "%02d:%02d".format(h, m)
}

internal fun formatDurationMinutes(minutes: Int): String {
    val h = minutes / MINUTES_PER_HOUR
    val m = minutes % MINUTES_PER_HOUR
    return if (h > 0) "${h}h ${m}m" else "${m}m"
}

private val DOT_SIZE = 8.dp
private val DOT_TOP_OFFSET = 6.dp
private val STEP_PILL_SIZE = 28.dp
private val ZONE_DETAIL_BAR_HEIGHT = 7.dp
private const val WAKE_STEP_MINUTES = 15
private const val GOAL_SELECTED_ALPHA = 0.22f
private const val HIGH_DEBT_MINUTES = 45
private const val GOOD_CONSISTENCY = 75
private const val MINUTES_PER_HOUR = 60
private const val MINUTES_PER_DAY = 1440
private const val SECONDS_PER_MINUTE = 60
private const val PERCENT_SCALE = 100.0
private const val MIN_BAR_FRACTION = 0.03f
