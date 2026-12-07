package app.margin.app.trends

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLocale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import app.margin.app.R
import app.margin.app.today.formatDurationMinutes
import app.margin.core.design.components.BaselineBandLineChart
import app.margin.core.design.components.ChartPoint
import app.margin.core.design.components.EdgeToEdgeScaffold
import app.margin.core.design.components.KeyMetricTile
import app.margin.core.design.components.SectionCard
import app.margin.core.design.components.TrendDirection
import app.margin.core.design.theme.Palette
import app.margin.core.design.theme.Shapes
import app.margin.core.design.theme.Spacing
import app.margin.core.design.theme.TypeRamp
import app.margin.core.domain.insights.WeeklyFocus
import app.margin.core.domain.insights.WeeklyReviewSummary
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.roundToInt

@Composable
fun TrendsScreen(
    viewModel: TrendsViewModel = hiltViewModel(),
    includeBottomInset: Boolean = true,
) {
    val state by viewModel.state.collectAsState()
    LifecycleResumeEffect(viewModel) {
        viewModel.refreshIfDateChanged()
        onPauseOrDispose {}
    }
    EdgeToEdgeScaffold(includeBottomInset = includeBottomInset) {
        Column(
            modifier =
                Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = Spacing.Double, vertical = Spacing.Double),
            verticalArrangement = Arrangement.spacedBy(Spacing.Double),
        ) {
            Text(
                text = stringResource(R.string.nav_trends).uppercase(),
                style = TypeRamp.SectionTitle,
                color = Palette.OnCanvasHigh,
            )
            MetricSelectorRow(selected = state.metric, onSelect = viewModel::selectMetric)
            RangeSelectorRow(selected = state.range, onSelect = viewModel::selectRange)
            TrendsBody(state)
            Spacer(modifier = Modifier.height(Spacing.Triple))
        }
    }
}

@Composable
private fun MetricSelectorRow(
    selected: TrendMetric,
    onSelect: (TrendMetric) -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(Spacing.Base),
    ) {
        TrendMetric.entries.forEach { metric ->
            val active = metric == selected
            val color = metricColor(metric)
            Surface(
                modifier = Modifier.clip(Shapes.Pill).clickable { onSelect(metric) },
                shape = Shapes.Pill,
                color = if (active) color.copy(alpha = 0.16f) else Palette.Surface,
                border = BorderStroke(1.dp, if (active) color else Palette.BorderSubtle),
            ) {
                Text(
                    text = stringResource(metricLabel(metric)).uppercase(),
                    style = TypeRamp.MicroLabel,
                    color = if (active) color else Palette.OnCanvasMid,
                    modifier = Modifier.padding(horizontal = Spacing.Double, vertical = Spacing.Base),
                )
            }
        }
    }
}

@Composable
private fun RangeSelectorRow(
    selected: TrendRange,
    onSelect: (TrendRange) -> Unit,
) {
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Spacing.Base)) {
        TrendRange.entries.forEach { range ->
            val active = range == selected
            Surface(
                modifier = Modifier.weight(1f).clip(Shapes.Pill).clickable { onSelect(range) },
                shape = Shapes.Pill,
                color = if (active) Palette.Surface else Palette.Canvas,
                border = BorderStroke(1.dp, if (active) Palette.BorderDefault else Palette.BorderSubtle),
            ) {
                Box(modifier = Modifier.padding(vertical = Spacing.Base), contentAlignment = Alignment.Center) {
                    Text(
                        text = stringResource(rangeLabel(range)),
                        style = TypeRamp.Label,
                        color = if (active) Palette.OnCanvasHigh else Palette.OnCanvasMid,
                    )
                }
            }
        }
    }
}

@Composable
private fun TrendsBody(state: TrendsUiState) {
    val locale = LocalLocale.current.platformLocale
    when {
        state.isLoading -> {
            Box(modifier = Modifier.fillMaxWidth().padding(vertical = Spacing.Wide), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(
                    modifier = Modifier.size(Spacing.Quintuple),
                    color = Palette.PrimaryAction,
                    trackColor = Palette.TrackEmpty,
                    strokeWidth = 2.dp,
                )
            }
        }

        state.points.size < 2 -> {
            Text(text = stringResource(R.string.trends_empty), style = TypeRamp.Body, color = Palette.OnCanvasMid)
        }

        else -> {
            val fmt = DateTimeFormatter.ofPattern("d MMM", locale)
            val color = metricColor(state.metric)
            SectionCard(title = stringResource(metricLabel(state.metric))) {
                BaselineBandLineChart(
                    points = state.points.map { ChartPoint(LocalDate.ofEpochDay(it.epochDay).format(fmt), it.value) },
                    lineColor = color,
                    bandLow = state.bandLow,
                    bandHigh = state.bandHigh,
                    valueFormatter = { formatMetricValue(state.metric, it, locale) },
                )
            }
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Spacing.OneHalf)) {
                KeyMetricTile(
                    label = stringResource(R.string.trends_avg),
                    value = state.average?.let { formatMetricValue(state.metric, it, locale) } ?: "--",
                    modifier = Modifier.weight(1f),
                )
                KeyMetricTile(
                    label = stringResource(R.string.trends_min),
                    value = state.min?.let { formatMetricValue(state.metric, it, locale) } ?: "--",
                    modifier = Modifier.weight(1f),
                )
                KeyMetricTile(
                    label = stringResource(R.string.trends_max),
                    value = state.max?.let { formatMetricValue(state.metric, it, locale) } ?: "--",
                    modifier = Modifier.weight(1f),
                )
            }
            state.weeklyReview?.let { WeeklyReviewCard(it, locale) }
        }
    }
}

@Composable
private fun WeeklyReviewCard(
    review: WeeklyReviewSummary,
    locale: Locale,
) {
    SectionCard(title = stringResource(R.string.weekly_review_title)) {
        Text(
            text = stringResource(R.string.weekly_review_zones, review.greenDays, review.yellowDays, review.redDays),
            style = TypeRamp.BodySmall,
            color = Palette.OnCanvasMid,
        )
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Spacing.OneHalf)) {
            KeyMetricTile(
                label = stringResource(R.string.pillar_recovery),
                value = review.avgRecovery?.let { "$it%" } ?: "--",
                deltaText = formatIntDelta(review.recoveryDelta, "%"),
                trend = deltaTrend(review.recoveryDelta),
                modifier = Modifier.weight(1f),
            )
            KeyMetricTile(
                label = stringResource(R.string.pillar_strain),
                value = review.avgStrain21?.let { String.format(locale, "%.1f", it) } ?: "--",
                deltaText = review.strainDelta21?.let { formatDoubleDelta(it, locale) },
                modifier = Modifier.weight(1f),
            )
        }
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Spacing.OneHalf)) {
            KeyMetricTile(
                label = stringResource(R.string.pillar_sleep),
                value = review.avgSleepHours?.let { String.format(locale, "%.1f h", it) } ?: "--",
                deltaText = formatIntDelta(review.sleepDeltaMinutes, "m"),
                trend = deltaTrend(review.sleepDeltaMinutes),
                modifier = Modifier.weight(1f),
            )
            KeyMetricTile(
                label = stringResource(R.string.metric_hrv),
                value = review.avgHrvMs?.let { "$it ms" } ?: "--",
                deltaText = formatIntDelta(review.hrvDeltaMs, " ms"),
                trend = deltaTrend(review.hrvDeltaMs),
                modifier = Modifier.weight(1f),
            )
        }
        HorizontalDivider(color = Palette.Divider)
        Column(verticalArrangement = Arrangement.spacedBy(Spacing.Half)) {
            Text(
                text = stringResource(R.string.weekly_focus_label).uppercase(),
                style = TypeRamp.MicroLabel,
                color = Palette.PrimaryAction,
            )
            Text(
                text = weeklyFocusText(review),
                style = TypeRamp.Body,
                color = Palette.OnCanvasHigh,
            )
        }
    }
}

@Composable
private fun weeklyFocusText(review: WeeklyReviewSummary): String =
    when (review.focus) {
        WeeklyFocus.REDUCE_SLEEP_DEBT -> {
            stringResource(R.string.weekly_focus_debt, formatDurationMinutes(review.sleepDebtMinutes))
        }

        WeeklyFocus.STABILIZE_BEDTIME -> {
            stringResource(R.string.weekly_focus_consistency, review.sleepConsistencyPercent ?: 0)
        }

        WeeklyFocus.EASE_LOAD -> {
            stringResource(R.string.weekly_focus_ease, review.avgRecovery ?: 0)
        }

        WeeklyFocus.BUILD_LOAD -> {
            stringResource(R.string.weekly_focus_build)
        }

        WeeklyFocus.MAINTAIN_MOMENTUM -> {
            stringResource(R.string.weekly_focus_maintain)
        }
    }

private fun formatIntDelta(
    delta: Int?,
    suffix: String,
): String? =
    delta?.let {
        if (it >= 0) "\u25B2 +$it$suffix" else "\u25BC $it$suffix"
    }

private fun formatDoubleDelta(
    delta: Double,
    locale: Locale,
): String =
    if (delta >= 0.0) {
        String.format(locale, "\u25B2 +%.1f", delta)
    } else {
        String.format(locale, "\u25BC %.1f", delta)
    }

private fun deltaTrend(delta: Int?): TrendDirection =
    when {
        delta == null || delta == 0 -> TrendDirection.NEUTRAL
        delta > 0 -> TrendDirection.POSITIVE
        else -> TrendDirection.NEGATIVE
    }

private fun rangeLabel(range: TrendRange): Int =
    when (range) {
        TrendRange.WEEK -> R.string.trends_range_7d
        TrendRange.MONTH -> R.string.trends_range_30d
        TrendRange.QUARTER -> R.string.trends_range_90d
        TrendRange.HALF_YEAR -> R.string.trends_range_180d
    }

private fun metricLabel(metric: TrendMetric): Int =
    when (metric) {
        TrendMetric.RECOVERY -> R.string.pillar_recovery
        TrendMetric.STRAIN -> R.string.pillar_strain
        TrendMetric.HRV -> R.string.metric_hrv
        TrendMetric.RHR -> R.string.metric_rhr
        TrendMetric.SLEEP -> R.string.pillar_sleep
    }

private fun metricColor(metric: TrendMetric): Color =
    when (metric) {
        TrendMetric.RECOVERY -> Palette.RecoveryHigh
        TrendMetric.STRAIN -> Palette.Strain
        TrendMetric.HRV -> Palette.TrendPositive
        TrendMetric.RHR -> Palette.Recovery
        TrendMetric.SLEEP -> Palette.Sleep
    }

private fun formatMetricValue(
    metric: TrendMetric,
    value: Double,
    locale: Locale,
): String =
    when (metric) {
        TrendMetric.RECOVERY -> "${value.roundToInt()}%"
        TrendMetric.STRAIN -> String.format(locale, "%.1f", value)
        TrendMetric.HRV -> "${value.roundToInt()} ms"
        TrendMetric.RHR -> "${value.roundToInt()} bpm"
        TrendMetric.SLEEP -> String.format(locale, "%.1f h", value)
    }
