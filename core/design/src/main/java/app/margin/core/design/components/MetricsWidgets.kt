package app.margin.core.design.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import app.margin.core.design.theme.Palette
import app.margin.core.design.theme.Shapes
import app.margin.core.design.theme.Spacing
import app.margin.core.design.theme.TypeRamp
import kotlin.math.roundToInt

enum class TrendDirection {
    POSITIVE,
    NEGATIVE,
    NEUTRAL,
}

@Composable
fun KeyMetricTile(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
    unit: String? = null,
    deltaText: String? = null,
    trend: TrendDirection = TrendDirection.NEUTRAL,
) {
    Surface(
        modifier = modifier,
        shape = Shapes.Card,
        color = Palette.Surface,
        border = BorderStroke(1.dp, Palette.BorderSubtle),
    ) {
        Column(
            modifier = Modifier.padding(Spacing.Double),
            verticalArrangement = Arrangement.spacedBy(Spacing.Half),
        ) {
            Text(text = label.uppercase(), style = TypeRamp.MicroLabel, color = Palette.OnCanvasMid)
            Row(
                verticalAlignment = Alignment.Bottom,
                horizontalArrangement = Arrangement.spacedBy(Spacing.Half),
            ) {
                Text(text = value, style = TypeRamp.MetricValue, color = Palette.OnCanvasHigh)
                if (unit != null) {
                    Text(
                        text = unit,
                        style = TypeRamp.BodySmall,
                        color = Palette.OnCanvasMid,
                        modifier = Modifier.padding(bottom = 2.dp),
                    )
                }
            }
            if (deltaText != null) {
                val (bg, fg) =
                    when (trend) {
                        TrendDirection.POSITIVE -> Palette.TrendPositiveBg to Palette.TrendPositive
                        TrendDirection.NEGATIVE -> Palette.TrendNegativeBg to Palette.TrendNegative
                        TrendDirection.NEUTRAL -> Palette.TrackEmpty to Palette.OnCanvasMid
                    }
                Box(
                    modifier =
                        Modifier
                            .clip(Shapes.Pill)
                            .background(bg)
                            .padding(horizontal = Spacing.Base, vertical = Spacing.Hair),
                ) {
                    Text(text = deltaText, style = TypeRamp.MicroLabel, color = fg)
                }
            }
        }
    }
}

data class ChartPoint(
    val label: String,
    val value: Double,
)

data class IntradayPoint(
    val epochMillis: Long,
    val value: Double,
)

@Composable
fun BaselineBandLineChart(
    points: List<ChartPoint>,
    lineColor: Color,
    modifier: Modifier = Modifier,
    bandLow: Double? = null,
    bandHigh: Double? = null,
    valueFormatter: (Double) -> String = { it.roundToInt().toString() },
) {
    if (points.size < 2) return
    var scrubbedIndex by remember(points) { mutableStateOf<Int?>(null) }
    val bounds = remember(points, bandLow, bandHigh) { computeChartBounds(points, bandLow, bandHigh) }

    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(Spacing.Base)) {
        val activePoint = scrubbedIndex?.let { points.getOrNull(it) } ?: points.last()
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(text = activePoint.label.uppercase(), style = TypeRamp.MicroLabel, color = Palette.OnCanvasMid)
            Text(text = valueFormatter(activePoint.value), style = TypeRamp.MetricValue, color = lineColor)
        }
        Canvas(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .height(CHART_HEIGHT)
                    .pointerInput(points) {
                        detectHorizontalDragGestures(
                            onDragEnd = { scrubbedIndex = null },
                            onDragCancel = { scrubbedIndex = null },
                            onHorizontalDrag = { change, _ ->
                                val fraction = (change.position.x / size.width).coerceIn(0f, 1f)
                                scrubbedIndex = (fraction * (points.size - 1)).roundToInt()
                            },
                        )
                    },
        ) {
            drawBaselineChart(points, bounds, lineColor, scrubbedIndex)
        }
    }
}

private data class ChartBounds(
    val padMin: Double,
    val padSpan: Double,
    val bandLow: Double?,
    val bandHigh: Double?,
)

private fun computeChartBounds(
    points: List<ChartPoint>,
    bandLow: Double?,
    bandHigh: Double?,
): ChartBounds {
    val minVal = minOf(points.minOf { it.value }, bandLow ?: Double.MAX_VALUE)
    val maxVal = maxOf(points.maxOf { it.value }, bandHigh ?: Double.MIN_VALUE)
    val span = (maxVal - minVal).takeIf { it > MIN_CHART_SPAN } ?: 1.0
    return ChartBounds(
        padMin = minVal - span * CHART_PAD_RATIO,
        padSpan = span * CHART_SPAN_MULTIPLIER,
        bandLow = bandLow,
        bandHigh = bandHigh,
    )
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawBaselineChart(
    points: List<ChartPoint>,
    bounds: ChartBounds,
    lineColor: Color,
    scrubbedIndex: Int?,
) {
    val w = size.width
    val h = size.height

    fun yFor(v: Double): Float = (h - ((v - bounds.padMin) / bounds.padSpan) * h).toFloat().coerceIn(0f, h)

    fun xFor(i: Int): Float = i.toFloat() / (points.size - 1).coerceAtLeast(1) * w

    if (bounds.bandLow != null && bounds.bandHigh != null) {
        val top = yFor(bounds.bandHigh)
        val bottom = yFor(bounds.bandLow)
        drawRect(
            color = lineColor.copy(alpha = BAND_ALPHA),
            topLeft = Offset(0f, top),
            size = Size(w, (bottom - top).coerceAtLeast(1f)),
        )
    }

    val linePath = Path()
    val fillPath = Path()
    points.forEachIndexed { idx, pt ->
        val x = xFor(idx)
        val y = yFor(pt.value)
        if (idx == 0) {
            linePath.moveTo(x, y)
            fillPath.moveTo(x, h)
        } else {
            linePath.lineTo(x, y)
        }
        fillPath.lineTo(x, y)
    }
    fillPath.lineTo(xFor(points.lastIndex), h)
    fillPath.close()

    drawPath(
        path = fillPath,
        brush = Brush.verticalGradient(listOf(lineColor.copy(alpha = FILL_ALPHA), Color.Transparent)),
    )
    drawPath(
        path = linePath,
        color = lineColor,
        style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round),
    )
    points.forEachIndexed { idx, pt ->
        drawCircle(color = lineColor, radius = 3.dp.toPx(), center = Offset(xFor(idx), yFor(pt.value)))
    }
    scrubbedIndex?.let { idx ->
        val sx = xFor(idx)
        val sy = yFor(points[idx].value)
        drawLine(color = Palette.BorderDefault, start = Offset(sx, 0f), end = Offset(sx, h), strokeWidth = 1.dp.toPx())
        drawCircle(color = Palette.OnCanvasHigh, radius = 5.dp.toPx(), center = Offset(sx, sy))
    }
}

@Composable
fun DivergingImpactBar(
    label: String,
    deltaPoints: Int,
    sampleCount: Int,
    modifier: Modifier = Modifier,
) {
    val positive = deltaPoints >= 0
    val barColor = if (positive) Palette.TrendPositive else Palette.TrendNegative
    val fraction = (kotlin.math.abs(deltaPoints) / MAX_IMPACT_POINTS).coerceIn(MIN_IMPACT_FRACTION, 1f)
    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(Spacing.Half)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(text = label, style = TypeRamp.Body, color = Palette.OnCanvasHigh)
            val sign = if (positive) "+" else ""
            Text(
                text = "$sign$deltaPoints% (n=$sampleCount)",
                style = TypeRamp.MetricValueSmall,
                color = barColor,
            )
        }
        Canvas(modifier = Modifier.fillMaxWidth().height(IMPACT_BAR_HEIGHT)) {
            val mid = size.width / 2f
            drawRect(color = Palette.TrackEmpty, size = size)
            val barWidth = mid * fraction
            val left = if (positive) mid else mid - barWidth
            drawRect(color = barColor, topLeft = Offset(left, 0f), size = Size(barWidth, size.height))
            drawLine(color = Palette.BorderDefault, start = Offset(mid, 0f), end = Offset(mid, size.height), strokeWidth = 1.dp.toPx())
        }
    }
}

private val CHART_HEIGHT = 156.dp
private val IMPACT_BAR_HEIGHT = 8.dp
private const val MAX_IMPACT_POINTS = 20f
private const val MIN_IMPACT_FRACTION = 0.08f
private const val MIN_CHART_SPAN = 0.001
private const val CHART_PAD_RATIO = 0.12
private const val CHART_SPAN_MULTIPLIER = 1.24
private const val BAND_ALPHA = 0.14f
private const val FILL_ALPHA = 0.22f
