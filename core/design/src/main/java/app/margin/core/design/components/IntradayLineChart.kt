package app.margin.core.design.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import app.margin.core.design.theme.Palette
import app.margin.core.design.theme.Spacing
import app.margin.core.design.theme.TypeRamp
import kotlin.math.roundToInt

@Composable
fun IntradayLineChart(
    points: List<IntradayPoint>,
    lineColor: Color,
    modifier: Modifier = Modifier,
    yMin: Double? = null,
    yMax: Double? = null,
    referenceValue: Double? = null,
    valueFormatter: (Double) -> String = { it.roundToInt().toString() },
    timeFormatter: (Long) -> String = { "" },
) {
    if (points.size < 2) return
    var scrubbedIndex by remember(points) { mutableStateOf<Int?>(null) }
    val bounds = remember(points, yMin, yMax, referenceValue) { computeIntradayBounds(points, yMin, yMax, referenceValue) }
    val activePoint = scrubbedIndex?.let { points.getOrNull(it) } ?: points.last()

    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(Spacing.Base)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = timeFormatter(activePoint.epochMillis),
                style = TypeRamp.MicroLabel,
                color = Palette.OnCanvasMid,
            )
            Text(
                text = valueFormatter(activePoint.value),
                style = TypeRamp.MetricValueSmall,
                color = lineColor,
            )
        }
        Canvas(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .height(INTRADAY_CHART_HEIGHT)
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
            drawIntradaySeries(points, bounds, lineColor, referenceValue, scrubbedIndex)
        }
        IntradayTimeAxis(points, timeFormatter)
    }
}

@Composable
private fun IntradayTimeAxis(
    points: List<IntradayPoint>,
    timeFormatter: (Long) -> String,
) {
    val first = points.first().epochMillis
    val mid = points[points.size / 2].epochMillis
    val last = points.last().epochMillis
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(text = timeFormatter(first), style = TypeRamp.MicroLabel, color = Palette.OnCanvasFaint)
        Text(text = timeFormatter(mid), style = TypeRamp.MicroLabel, color = Palette.OnCanvasFaint)
        Text(text = timeFormatter(last), style = TypeRamp.MicroLabel, color = Palette.OnCanvasFaint)
    }
}

private data class IntradayBounds(
    val minY: Double,
    val spanY: Double,
    val minTime: Long,
    val spanTime: Double,
)

private fun computeIntradayBounds(
    points: List<IntradayPoint>,
    yMin: Double?,
    yMax: Double?,
    referenceValue: Double?,
): IntradayBounds {
    val dataMin = points.minOf { it.value }
    val dataMax = points.maxOf { it.value }
    val low = yMin ?: minOf(dataMin, referenceValue ?: Double.MAX_VALUE)
    val high = yMax ?: maxOf(dataMax, referenceValue ?: Double.MIN_VALUE)
    val rawSpan = (high - low).takeIf { it > MIN_SPAN } ?: 1.0
    val padMin = if (yMin != null) low else low - rawSpan * PAD_RATIO
    val padSpan = if (yMin != null && yMax != null) rawSpan else rawSpan * SPAN_MULTIPLIER
    val minT = points.first().epochMillis
    val maxT = points.last().epochMillis
    val spanT = (maxT - minT).toDouble().takeIf { it > 0.0 } ?: 1.0
    return IntradayBounds(padMin, padSpan, minT, spanT)
}

private fun DrawScope.drawIntradaySeries(
    points: List<IntradayPoint>,
    bounds: IntradayBounds,
    lineColor: Color,
    referenceValue: Double?,
    scrubbedIndex: Int?,
) {
    val w = size.width
    val h = size.height

    fun xFor(pt: IntradayPoint): Float = (((pt.epochMillis - bounds.minTime) / bounds.spanTime) * w).toFloat().coerceIn(0f, w)

    fun yFor(v: Double): Float = (h - ((v - bounds.minY) / bounds.spanY) * h).toFloat().coerceIn(0f, h)

    if (referenceValue != null) {
        val refY = yFor(referenceValue)
        drawLine(
            color = Palette.BorderDefault,
            start = Offset(0f, refY),
            end = Offset(w, refY),
            strokeWidth = 1.dp.toPx(),
            pathEffect = PathEffect.dashPathEffect(floatArrayOf(DASH_ON_PX, DASH_OFF_PX), 0f),
        )
    }

    val linePath = Path()
    val fillPath = Path()
    points.forEachIndexed { idx, pt ->
        val x = xFor(pt)
        val y = yFor(pt.value)
        if (idx == 0) {
            linePath.moveTo(x, y)
            fillPath.moveTo(x, h)
        } else {
            linePath.lineTo(x, y)
        }
        fillPath.lineTo(x, y)
    }
    fillPath.lineTo(xFor(points.last()), h)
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

    scrubbedIndex?.let { idx ->
        val pt = points[idx]
        val sx = xFor(pt)
        val sy = yFor(pt.value)
        drawLine(color = Palette.BorderDefault, start = Offset(sx, 0f), end = Offset(sx, h), strokeWidth = 1.dp.toPx())
        drawCircle(color = Palette.OnCanvasHigh, radius = SCRUB_DOT_RADIUS.toPx(), center = Offset(sx, sy))
    }
}

private val INTRADAY_CHART_HEIGHT = 136.dp
private val SCRUB_DOT_RADIUS = 4.5.dp
private const val MIN_SPAN = 0.001
private const val PAD_RATIO = 0.1
private const val SPAN_MULTIPLIER = 1.2
private const val FILL_ALPHA = 0.20f
private const val DASH_ON_PX = 8f
private const val DASH_OFF_PX = 6f
