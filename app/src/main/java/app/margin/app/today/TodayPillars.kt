package app.margin.app.today

import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLocale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import app.margin.app.R
import app.margin.app.coach.LocalCoachOverviewCard
import app.margin.core.design.components.BaselineBandLineChart
import app.margin.core.design.components.ChartPoint
import app.margin.core.design.components.KeyMetricTile
import app.margin.core.design.components.ProgressDial
import app.margin.core.design.components.SectionCard
import app.margin.core.design.components.TrendDirection
import app.margin.core.design.theme.Palette
import app.margin.core.design.theme.Shapes
import app.margin.core.design.theme.Spacing
import app.margin.core.design.theme.TypeRamp
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import kotlin.math.roundToInt

@Composable
internal fun OverviewPillar(
    state: TodayUiState,
    onSelectPillar: (HomePillar) -> Unit,
    onSelectWorkout: (WorkoutSummaryUi) -> Unit = {},
    onOpenJournal: () -> Unit = {},
    onAutoFillYesterdayJournal: () -> Unit = {},
    onOpenCoach: () -> Unit = {},
) {
    Column(
        modifier =
            Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = Spacing.Double, vertical = Spacing.Base),
        verticalArrangement = Arrangement.spacedBy(Spacing.Double),
    ) {
        StatusNotes(state)
        ScoreGaugeRow(state, onSelectPillar)
        DailyGuidanceCard(state.guidance)
        if (state.localAiAvailable) {
            LocalCoachOverviewCard(onOpenCoach = onOpenCoach)
        }
        QuickJournalCard(
            journal = state.quickJournal,
            onOpenJournal = onOpenJournal,
            onAutoFillYesterday = onAutoFillYesterdayJournal,
        )
        KeyMetricsGrid(state.keyMetrics)
        IntradayEnergyCard(state.intradayEnergy)
        SummaryCard(state.summaryLines)
        WorkoutsCard(state.workouts, onSelectWorkout)
        AlertsCard(state.alerts)
        Spacer(modifier = Modifier.height(Spacing.Triple))
    }
}

@Composable
private fun ScoreGaugeRow(
    state: TodayUiState,
    onSelectPillar: (HomePillar) -> Unit,
) {
    val locale = LocalLocale.current.platformLocale
    val sleepPct = state.sleepPerformancePercent
    val sleepValue = sleepPct?.let { "$it%" } ?: stringResource(R.string.today_value_missing)
    val recoveryValue = state.recovery?.let { "$it%" } ?: stringResource(R.string.today_value_missing)
    val strainValue = state.strain21?.let { String.format(locale, "%.1f", it) } ?: stringResource(R.string.today_value_missing)
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = Spacing.Base),
        horizontalArrangement = Arrangement.SpaceEvenly,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RingButton(
            label = stringResource(R.string.today_sleep),
            progress = (sleepPct ?: 0) / SCALE_100,
            color = Palette.Sleep,
            valueText = sleepValue,
            onClick = { onSelectPillar(HomePillar.SLEEP) },
        )
        RingButton(
            label = stringResource(R.string.today_recovery),
            progress = (state.recovery ?: 0) / SCALE_100,
            color = recoveryColor(state),
            valueText = recoveryValue,
            onClick = { onSelectPillar(HomePillar.RECOVERY) },
        )
        RingButton(
            label = stringResource(R.string.today_strain),
            progress = ((state.strain21 ?: 0.0) / MAX_STRAIN_21).toFloat(),
            color = Palette.Strain,
            valueText = strainValue,
            onClick = { onSelectPillar(HomePillar.STRAIN) },
        )
    }
}

@Composable
private fun RingButton(
    label: String,
    progress: Float,
    color: Color,
    valueText: String,
    onClick: () -> Unit,
) {
    Column(
        modifier = Modifier.clip(Shapes.Card).clickable(onClick = onClick).padding(Spacing.Half),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(Spacing.Base),
    ) {
        ProgressDial(
            progress = progress,
            color = color,
            valueText = valueText,
            diameter = ROW_RING_DIAMETER,
            stroke = ROW_RING_STROKE,
            valueStyle = TypeRamp.MetricValue,
        )
        Text(text = label.uppercase(), style = TypeRamp.MicroLabel, color = Palette.OnCanvasMid)
    }
}

@Composable
private fun KeyMetricsGrid(metrics: KeyMetricsUi) {
    val missing = stringResource(R.string.today_value_missing)
    val (hrvDelta, hrvTrend) = formatHigherIsBetterDelta(metrics.hrvDeltaPercent, "%")
    val (rhrDelta, rhrTrend) = formatLowerIsBetterDelta(metrics.rhrDeltaBpm, " bpm")
    Column(verticalArrangement = Arrangement.spacedBy(Spacing.OneHalf)) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Spacing.OneHalf)) {
            KeyMetricTile(
                label = stringResource(R.string.metric_hrv),
                value = metrics.hrvMs?.toString() ?: missing,
                unit = metrics.hrvMs?.let { "ms" },
                deltaText = hrvDelta,
                trend = hrvTrend,
                modifier = Modifier.weight(1f),
            )
            KeyMetricTile(
                label = stringResource(R.string.metric_rhr),
                value = metrics.rhrBpm?.toString() ?: missing,
                unit = metrics.rhrBpm?.let { "bpm" },
                deltaText = rhrDelta,
                trend = rhrTrend,
                modifier = Modifier.weight(1f),
            )
        }
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Spacing.OneHalf)) {
            KeyMetricTile(
                label = stringResource(R.string.metric_body_battery),
                value = metrics.bodyBatteryAtWake?.toString() ?: missing,
                unit = metrics.bodyBatteryAtWake?.let { "%" },
                modifier = Modifier.weight(1f),
            )
            KeyMetricTile(
                label = stringResource(R.string.metric_steps),
                value = metrics.steps?.toString() ?: missing,
                modifier = Modifier.weight(1f),
            )
        }
    }
}

private fun formatHigherIsBetterDelta(
    delta: Int?,
    suffix: String,
): Pair<String?, TrendDirection> =
    when {
        delta == null -> null to TrendDirection.NEUTRAL
        delta >= 0 -> "\u25B2 +$delta$suffix" to TrendDirection.POSITIVE
        else -> "\u25BC $delta$suffix" to TrendDirection.NEGATIVE
    }

private fun formatLowerIsBetterDelta(
    delta: Int?,
    suffix: String,
): Pair<String?, TrendDirection> =
    when {
        delta == null -> null to TrendDirection.NEUTRAL
        delta <= 0 -> "\u25BC $delta$suffix" to TrendDirection.POSITIVE
        else -> "\u25B2 +$delta$suffix" to TrendDirection.NEGATIVE
    }

@Composable
internal fun SleepPillar(
    state: TodayUiState,
    onSelectSleepGoal: (app.margin.core.domain.insights.SleepGoalMode) -> Unit = {},
    onAdjustWakeMinutes: (Int) -> Unit = {},
) {
    val perf = state.sleepPerformancePercent
    val valueText = perf?.let { "$it%" } ?: stringResource(R.string.today_value_missing)
    Column(
        modifier =
            Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = Spacing.Double, vertical = Spacing.Base),
        verticalArrangement = Arrangement.spacedBy(Spacing.Double),
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(vertical = Spacing.Base),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(Spacing.Base),
        ) {
            ProgressDial(
                progress = (perf ?: 0) / SCALE_100,
                color = Palette.Sleep,
                valueText = valueText,
                diameter = HERO_RING_DIAMETER,
                stroke = HERO_RING_STROKE,
                valueStyle = if (perf != null) TypeRamp.HeroValue else TypeRamp.MetricValue,
            )
            Text(text = stringResource(R.string.pillar_sleep).uppercase(), style = TypeRamp.Label, color = Palette.OnCanvasMid)
            if (state.sleepHours != null && state.sleepNeedHours != null) {
                Text(
                    text = stringResource(R.string.sleep_vs_need, state.sleepHours, state.sleepNeedHours),
                    style = TypeRamp.Body,
                    color = Palette.OnCanvasHigh,
                )
            }
        }
        state.sleepPlan?.let { SleepPlannerCard(it, onSelectSleepGoal, onAdjustWakeMinutes) }
        state.sleepStages?.let { SleepStagesCard(it) }
        DerivedSignalsCard(nocturnalHr = state.nocturnalHr, bodyBatteryDrain = null)
        Spacer(modifier = Modifier.height(Spacing.Triple))
    }
}

private enum class SleepStageKind {
    AWAKE,
    LIGHT,
    REM,
    DEEP,
}

private data class StageEntry(
    val kind: SleepStageKind,
    val labelRes: Int,
    val descRes: Int,
    val minutes: Int,
    val color: Color,
)

@Composable
private fun SleepStagesCard(stages: SleepStagesUi) {
    val total = (stages.awakeMinutes + stages.lightMinutes + stages.remMinutes + stages.deepMinutes).coerceAtLeast(1)
    val haptics = LocalHapticFeedback.current
    var selected by remember(stages) { mutableStateOf<SleepStageKind?>(null) }
    val entries =
        listOf(
            StageEntry(
                SleepStageKind.AWAKE,
                R.string.sleep_stage_awake,
                R.string.sleep_stage_awake_desc,
                stages.awakeMinutes,
                Palette.SleepAwake,
            ),
            StageEntry(
                SleepStageKind.LIGHT,
                R.string.sleep_stage_light,
                R.string.sleep_stage_light_desc,
                stages.lightMinutes,
                Palette.SleepLight,
            ),
            StageEntry(SleepStageKind.REM, R.string.sleep_stage_rem, R.string.sleep_stage_rem_desc, stages.remMinutes, Palette.SleepRem),
            StageEntry(
                SleepStageKind.DEEP,
                R.string.sleep_stage_deep,
                R.string.sleep_stage_deep_desc,
                stages.deepMinutes,
                Palette.SleepDeep,
            ),
        )
    val onToggle: (SleepStageKind) -> Unit = { kind ->
        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        selected = if (selected == kind) null else kind
    }
    SectionCard(title = stringResource(R.string.sleep_stages_title)) {
        StackedStagesBar(entries = entries, totalMinutes = total, selected = selected, onSelect = onToggle)
        entries.forEach { entry ->
            val isSelected = selected == entry.kind
            val dimmed = selected != null && !isSelected
            StageBarRow(entry = entry, totalMinutes = total, selected = isSelected, dimmed = dimmed) {
                onToggle(entry.kind)
            }
        }
        HorizontalDivider(color = Palette.Divider)
        SleepQualityStats(stages)
    }
}

@Composable
private fun StackedStagesBar(
    entries: List<StageEntry>,
    totalMinutes: Int,
    selected: SleepStageKind?,
    onSelect: (SleepStageKind) -> Unit,
) {
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .height(STACKED_STAGE_HEIGHT)
                .clip(Shapes.Pill)
                .background(Palette.TrackEmpty),
        horizontalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        entries.filter { it.minutes > 0 }.forEach { entry ->
            val alpha = if (selected == null || selected == entry.kind) 1f else DIMMED_ALPHA
            Box(
                modifier =
                    Modifier
                        .weight(entry.minutes.toFloat() / totalMinutes)
                        .height(STACKED_STAGE_HEIGHT)
                        .alpha(alpha)
                        .background(entry.color)
                        .clickable { onSelect(entry.kind) },
            )
        }
    }
}

@Composable
private fun StageBarRow(
    entry: StageEntry,
    totalMinutes: Int,
    selected: Boolean,
    dimmed: Boolean,
    onClick: () -> Unit,
) {
    val hours = entry.minutes / MINUTES_PER_HOUR
    val mins = entry.minutes % MINUTES_PER_HOUR
    val duration = if (hours > 0) "${hours}h ${mins}m" else "${mins}m"
    val pct = ((entry.minutes.toDouble() / totalMinutes) * SCALE_100).roundToInt()
    val fraction = (entry.minutes.toFloat() / totalMinutes).coerceIn(MIN_BAR_FRACTION, 1f)
    Column(
        modifier =
            Modifier
                .fillMaxWidth()
                .clip(Shapes.Row)
                .alpha(if (dimmed) DIMMED_ALPHA else 1f)
                .clickable(onClick = onClick)
                .padding(vertical = Spacing.Half),
        verticalArrangement = Arrangement.spacedBy(Spacing.Half),
    ) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(text = stringResource(entry.labelRes), style = TypeRamp.Body, color = Palette.OnCanvasHigh)
            Text(text = "$duration · $pct%", style = TypeRamp.MetricValueSmall, color = entry.color)
        }
        Box(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .height(STAGE_BAR_HEIGHT)
                    .clip(Shapes.Pill)
                    .background(Palette.TrackEmpty),
        ) {
            Box(
                modifier =
                    Modifier
                        .fillMaxWidth(fraction)
                        .height(STAGE_BAR_HEIGHT)
                        .clip(Shapes.Pill)
                        .background(entry.color),
            )
        }
        AnimatedVisibility(visible = selected) {
            Text(
                text = stringResource(entry.descRes),
                style = TypeRamp.BodySmall,
                color = Palette.OnCanvasMid,
                modifier = Modifier.padding(top = Spacing.Half),
            )
        }
    }
}

@Composable
private fun SleepQualityStats(stages: SleepStagesUi) {
    stages.overallSleepScore?.let { score ->
        val color =
            when {
                score >= SLEEP_QUALITY_HIGH -> Palette.StatusGood
                score >= SLEEP_QUALITY_MED -> Palette.StatusWarn
                else -> Palette.StatusAlert
            }
        SleepStatLine(stringResource(R.string.sleep_quality_score), "$score / 100", color)
    }
    stages.averageSleepStress?.let { stress ->
        SleepStatLine(stringResource(R.string.sleep_stress), stress.roundToInt().toString())
    }
    stages.restorativePercent?.let { SleepStatLine(stringResource(R.string.sleep_restorative), "$it%") }
    stages.efficiencyPercent?.let { SleepStatLine(stringResource(R.string.sleep_efficiency), "$it%") }
    stages.averageRespiration?.let {
        val locale = LocalLocale.current.platformLocale
        SleepStatLine(stringResource(R.string.sleep_respiration), String.format(locale, "%.1f rpm", it))
    }
    stages.awakeCount?.let { SleepStatLine(stringResource(R.string.sleep_awakenings), it.toString()) }
}

@Composable
private fun SleepStatLine(
    label: String,
    value: String,
    valueColor: Color = Palette.OnCanvasHigh,
) {
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(text = label, style = TypeRamp.Body, color = Palette.OnCanvasMid)
        Text(text = value, style = TypeRamp.MetricValueSmall, color = valueColor)
    }
}

@Composable
internal fun RecoveryPillar(state: TodayUiState) {
    val color = recoveryColor(state)
    val valueText = state.recovery?.let { "$it%" } ?: stringResource(stateLabel(state.recoveryState))
    val locale = LocalLocale.current.platformLocale
    Column(
        modifier =
            Modifier
                .fillMaxSize()
                .background(Brush.verticalGradient(listOf(color.copy(alpha = 0.10f), Color.Transparent), endY = GLOW_HEIGHT_PX))
                .verticalScroll(rememberScrollState())
                .padding(horizontal = Spacing.Double, vertical = Spacing.Base),
        verticalArrangement = Arrangement.spacedBy(Spacing.Double),
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(vertical = Spacing.Base),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(Spacing.Base),
        ) {
            ProgressDial(
                progress = (state.recovery ?: 0) / SCALE_100,
                color = color,
                valueText = valueText,
                diameter = HERO_RING_DIAMETER,
                stroke = HERO_RING_STROKE,
                valueStyle = if (state.recovery != null) TypeRamp.HeroValue else TypeRamp.MetricValue,
            )
            Text(text = stringResource(R.string.pillar_recovery).uppercase(), style = TypeRamp.Label, color = Palette.OnCanvasMid)
            if (state.optimalStrainLow != null && state.optimalStrainHigh != null) {
                Text(
                    text = stringResource(R.string.strain_optimal_range, state.optimalStrainLow, state.optimalStrainHigh),
                    style = TypeRamp.BodySmall,
                    color = Palette.Strain,
                )
            }
        }
        SummaryCard(state.summaryLines)
        DriversCard(state.drivers)
        if (state.recentRecoveryPoints.size >= 2) {
            val fmt = DateTimeFormatter.ofPattern("d MMM", locale)
            SectionCard(title = stringResource(R.string.recovery_trend_7d)) {
                BaselineBandLineChart(
                    points =
                        state.recentRecoveryPoints.map { (epoch, score) ->
                            ChartPoint(LocalDate.ofEpochDay(epoch).format(fmt), score.toDouble())
                        },
                    lineColor = color,
                    bandLow = 34.0,
                    bandHigh = 67.0,
                    valueFormatter = { "${it.toInt()}%" },
                )
            }
        }
        AlertsCard(state.alerts)
        Spacer(modifier = Modifier.height(Spacing.Triple))
    }
}

@Composable
internal fun StrainPillar(
    state: TodayUiState,
    onSelectWorkout: (WorkoutSummaryUi) -> Unit = {},
) {
    val locale = LocalLocale.current.platformLocale
    val strain21 = state.strain21
    val valueText = strain21?.let { String.format(locale, "%.1f", it) } ?: stringResource(R.string.today_value_missing)
    val optimalArc =
        if (state.optimalStrainLow != null && state.optimalStrainHigh != null) {
            (state.optimalStrainLow / MAX_STRAIN_21).toFloat()..(state.optimalStrainHigh / MAX_STRAIN_21).toFloat()
        } else {
            null
        }
    Column(
        modifier =
            Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = Spacing.Double, vertical = Spacing.Base),
        verticalArrangement = Arrangement.spacedBy(Spacing.Double),
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(vertical = Spacing.Base),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(Spacing.Base),
        ) {
            ProgressDial(
                progress = ((strain21 ?: 0.0) / MAX_STRAIN_21).toFloat(),
                color = Palette.Strain,
                valueText = valueText,
                diameter = HERO_RING_DIAMETER,
                stroke = HERO_RING_STROKE,
                optimalRange = optimalArc,
                valueStyle = if (strain21 != null) TypeRamp.HeroValue else TypeRamp.MetricValue,
            )
            Text(text = stringResource(R.string.pillar_strain).uppercase(), style = TypeRamp.Label, color = Palette.OnCanvasMid)
            if (strain21 != null) {
                Text(text = stringResource(strainLevelLabel(strain21)).uppercase(), style = TypeRamp.MicroLabel, color = Palette.Strain)
            }
            if (state.optimalStrainLow != null && state.optimalStrainHigh != null) {
                Text(
                    text = stringResource(R.string.strain_optimal_range, state.optimalStrainLow, state.optimalStrainHigh),
                    style = TypeRamp.BodySmall,
                    color = Palette.OnCanvasMid,
                )
            }
        }
        WorkoutsCard(state.workouts, onSelectWorkout)
        IntradayEnergyCard(state.intradayEnergy)
        DerivedSignalsCard(nocturnalHr = null, bodyBatteryDrain = state.bodyBatteryDrain)
        Spacer(modifier = Modifier.height(Spacing.Triple))
    }
}

private fun strainLevelLabel(strain21: Double): Int =
    when {
        strain21 < STRAIN_LIGHT -> R.string.strain_level_restorative
        strain21 < STRAIN_MODERATE -> R.string.strain_level_light
        strain21 < STRAIN_STRENUOUS -> R.string.strain_level_moderate
        strain21 < STRAIN_ALL_OUT -> R.string.strain_level_strenuous
        else -> R.string.strain_level_all_out
    }

private val ROW_RING_DIAMETER = 94.dp
private val ROW_RING_STROKE = 7.dp
private val HERO_RING_DIAMETER = 176.dp
private val HERO_RING_STROKE = 10.dp
private val STAGE_BAR_HEIGHT = 8.dp
private val STACKED_STAGE_HEIGHT = 12.dp
private const val DIMMED_ALPHA = 0.35f
private const val SLEEP_QUALITY_HIGH = 80
private const val SLEEP_QUALITY_MED = 60
private const val GLOW_HEIGHT_PX = 420f
private const val SCALE_100 = 100f
private const val MAX_STRAIN_21 = 21.0
private const val MINUTES_PER_HOUR = 60
private const val MIN_BAR_FRACTION = 0.02f
private const val STRAIN_LIGHT = 6.0
private const val STRAIN_MODERATE = 10.0
private const val STRAIN_STRENUOUS = 14.0
private const val STRAIN_ALL_OUT = 18.0
