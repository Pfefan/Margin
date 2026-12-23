package app.margin.app.today

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import app.margin.app.R
import app.margin.core.design.components.IntradayLineChart
import app.margin.core.design.components.SectionCard
import app.margin.core.design.theme.Palette
import app.margin.core.design.theme.Shapes
import app.margin.core.design.theme.Spacing
import app.margin.core.design.theme.TypeRamp
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import kotlin.math.roundToInt

private enum class IntradaySeriesTab {
    BODY_BATTERY,
    HEART_RATE,
}

@Composable
internal fun IntradayEnergyCard(energy: IntradayEnergyUi?) {
    if (energy == null || !energy.hasAny) return
    var selected by remember(energy.hasBodyBattery, energy.hasHeartRate) {
        mutableStateOf(
            if (energy.hasBodyBattery) IntradaySeriesTab.BODY_BATTERY else IntradaySeriesTab.HEART_RATE,
        )
    }
    val formatter = remember { DateTimeFormatter.ofPattern("HH:mm").withZone(ZoneId.systemDefault()) }
    val timeFormatter: (Long) -> String = { millis -> formatter.format(Instant.ofEpochMilli(millis)) }

    SectionCard(title = stringResource(R.string.intraday_card_title)) {
        if (energy.hasBodyBattery && energy.hasHeartRate) {
            IntradaySeriesToggle(selected = selected, onSelect = { selected = it })
        }
        when (selected) {
            IntradaySeriesTab.BODY_BATTERY -> {
                IntradayBodyBatteryContent(energy, timeFormatter)
            }

            IntradaySeriesTab.HEART_RATE -> {
                IntradayHeartRateContent(energy, timeFormatter)
            }
        }
    }
}

@Composable
private fun IntradaySeriesToggle(
    selected: IntradaySeriesTab,
    onSelect: (IntradaySeriesTab) -> Unit,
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
        IntradayTabPill(
            label = stringResource(R.string.intraday_tab_body_battery),
            selected = selected == IntradaySeriesTab.BODY_BATTERY,
            accent = Palette.TrendSufficient,
            modifier = Modifier.weight(1f),
            onClick = { onSelect(IntradaySeriesTab.BODY_BATTERY) },
        )
        IntradayTabPill(
            label = stringResource(R.string.intraday_tab_heart_rate),
            selected = selected == IntradaySeriesTab.HEART_RATE,
            accent = Palette.Strain,
            modifier = Modifier.weight(1f),
            onClick = { onSelect(IntradaySeriesTab.HEART_RATE) },
        )
    }
}

@Composable
private fun IntradayTabPill(
    label: String,
    selected: Boolean,
    accent: Color,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    Box(
        modifier =
            modifier
                .clip(Shapes.Pill)
                .background(if (selected) accent.copy(alpha = TAB_SELECTED_ALPHA) else Color.Transparent)
                .clickable(onClick = onClick)
                .padding(vertical = Spacing.Base),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label.uppercase(),
            style = TypeRamp.MicroLabel,
            color = if (selected) accent else Palette.OnCanvasMid,
        )
    }
}

@Composable
private fun IntradayBodyBatteryContent(
    energy: IntradayEnergyUi,
    timeFormatter: (Long) -> String,
) {
    val peak = energy.bbPeak
    val low = energy.bbLow
    if (peak != null && low != null) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            IntradayStatChip(stringResource(R.string.intraday_bb_peak), "$peak", Palette.TrendSufficient)
            IntradayStatChip(stringResource(R.string.intraday_bb_low), "$low", Palette.OnCanvasHigh)
            IntradayStatChip(stringResource(R.string.intraday_bb_net), "-${(peak - low).coerceAtLeast(0)}", Palette.OnCanvasMid)
        }
    }
    IntradayLineChart(
        points = energy.bodyBattery,
        lineColor = Palette.TrendSufficient,
        yMin = 0.0,
        yMax = BODY_BATTERY_MAX,
        valueFormatter = { "${it.roundToInt()}" },
        timeFormatter = timeFormatter,
    )
}

@Composable
private fun IntradayHeartRateContent(
    energy: IntradayEnergyUi,
    timeFormatter: (Long) -> String,
) {
    val avg = energy.hrAvg
    val max = energy.hrMax
    if (avg != null && max != null) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            IntradayStatChip(stringResource(R.string.intraday_hr_avg), "$avg bpm", Palette.Strain)
            IntradayStatChip(stringResource(R.string.intraday_hr_max), "$max bpm", Palette.OnCanvasHigh)
            energy.restingHrBpm?.let { rhr ->
                IntradayStatChip(stringResource(R.string.intraday_hr_resting), "$rhr bpm", Palette.OnCanvasMid)
            }
        }
    }
    IntradayLineChart(
        points = energy.heartRate,
        lineColor = Palette.Strain,
        referenceValue = energy.restingHrBpm?.toDouble(),
        valueFormatter = { "${it.roundToInt()} bpm" },
        timeFormatter = timeFormatter,
    )
}

@Composable
private fun IntradayStatChip(
    label: String,
    value: String,
    color: Color,
) {
    Column(horizontalAlignment = Alignment.Start) {
        Text(text = label.uppercase(), style = TypeRamp.MicroLabel, color = Palette.OnCanvasMid)
        Text(text = value, style = TypeRamp.MetricValueSmall, color = color)
    }
}

private const val TAB_SELECTED_ALPHA = 0.22f
private const val BODY_BATTERY_MAX = 100.0
