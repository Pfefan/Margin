package app.margin.core.design.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.margin.core.design.theme.GaugeGeometry
import app.margin.core.design.theme.Motion
import app.margin.core.design.theme.Palette
import app.margin.core.design.theme.TypeRamp

@Composable
fun ProgressDial(
    progress: Float,
    color: Color,
    valueText: String,
    modifier: Modifier = Modifier,
    diameter: Dp = DEFAULT_DIAMETER,
    stroke: Dp = DEFAULT_STROKE,
    goalProgress: Float? = null,
    optimalRange: ClosedFloatingPointRange<Float>? = null,
    valueStyle: TextStyle = TypeRamp.GaugeValue,
) {
    var firstLoad by remember { mutableStateOf(true) }
    val duration = if (firstLoad) Motion.DIAL_FIRST_LOAD_MILLIS else Motion.DIAL_UPDATE_MILLIS
    val animated by animateFloatAsState(
        targetValue = progress.coerceIn(0f, 1f),
        animationSpec = tween(durationMillis = duration, easing = FastOutSlowInEasing),
        label = "dial-sweep",
        finishedListener = { firstLoad = false },
    )
    Box(
        modifier =
            modifier
                .size(diameter)
                .semantics { contentDescription = valueText },
        contentAlignment = Alignment.Center,
    ) {
        Canvas(modifier = Modifier.size(diameter)) {
            drawDialArcs(animated, color, stroke.toPx(), goalProgress, optimalRange)
        }
        Text(text = valueText, style = valueStyle, color = Palette.OnCanvasHigh)
    }
}

private fun DrawScope.drawDialArcs(
    animated: Float,
    color: Color,
    strokePx: Float,
    goalProgress: Float?,
    optimalRange: ClosedFloatingPointRange<Float>?,
) {
    val inset = strokePx / 2
    val canvas =
        DialCanvas(
            topLeft = Offset(inset, inset),
            arcSize = Size(size.width - strokePx, size.height - strokePx),
            strokePx = strokePx,
        )
    val gap = Motion.TRACK_GAP_DEGREES
    val startAngle = GaugeGeometry.TWELVE_OCLOCK_START_DEGREES
    val sweep = animated * GaugeGeometry.FULL_CIRCLE_DEGREES
    if (sweep <= 0f) {
        drawTrackArc(canvas, startAngle, GaugeGeometry.FULL_CIRCLE_DEGREES)
    } else {
        val trackStart = startAngle + sweep + gap
        val trackSweep = (1f - animated) * GaugeGeometry.FULL_CIRCLE_DEGREES - gap * 2f
        if (trackSweep > 0f) {
            drawTrackArc(canvas, trackStart, trackSweep)
        }
    }
    optimalRange?.let { range ->
        val optStart = startAngle + range.start.coerceIn(0f, 1f) * GaugeGeometry.FULL_CIRCLE_DEGREES
        val optSweep = (range.endInclusive.coerceIn(0f, 1f) - range.start.coerceIn(0f, 1f)) * GaugeGeometry.FULL_CIRCLE_DEGREES
        if (optSweep > 0f) {
            drawArc(
                color = Palette.OptimalBand,
                startAngle = optStart,
                sweepAngle = optSweep,
                useCenter = false,
                topLeft = canvas.topLeft,
                size = canvas.arcSize,
                style = Stroke(width = canvas.strokePx, cap = StrokeCap.Butt),
            )
        }
    }
    if (sweep > 0f) {
        drawProgressArc(canvas, color, startAngle, sweep)
    }
    goalProgress?.let { goal -> drawGoalTick(canvas, startAngle, goal) }
}

private data class DialCanvas(
    val topLeft: Offset,
    val arcSize: Size,
    val strokePx: Float,
)

private fun DrawScope.drawProgressArc(
    canvas: DialCanvas,
    color: Color,
    startAngle: Float,
    sweep: Float,
) {
    drawArc(
        color = color,
        startAngle = startAngle,
        sweepAngle = sweep,
        useCenter = false,
        topLeft = canvas.topLeft,
        size = canvas.arcSize,
        style = Stroke(width = canvas.strokePx, cap = StrokeCap.Butt),
    )
}

private fun DrawScope.drawTrackArc(
    canvas: DialCanvas,
    startAngle: Float,
    sweep: Float,
) {
    drawArc(
        color = Palette.TrackEmpty,
        startAngle = startAngle,
        sweepAngle = sweep,
        useCenter = false,
        topLeft = canvas.topLeft,
        size = canvas.arcSize,
        style = Stroke(width = canvas.strokePx, cap = StrokeCap.Butt),
    )
}

private fun DrawScope.drawGoalTick(
    canvas: DialCanvas,
    startAngle: Float,
    goal: Float,
) {
    drawArc(
        color = Palette.OnCanvasMid,
        startAngle = startAngle + goal * GaugeGeometry.FULL_CIRCLE_DEGREES,
        sweepAngle = Motion.GOAL_TICK_DEGREES,
        useCenter = false,
        topLeft = canvas.topLeft,
        size = canvas.arcSize,
        style = Stroke(width = canvas.strokePx, cap = StrokeCap.Butt),
    )
}

private const val DEFAULT_DIAMETER_DP = 160
private val DEFAULT_DIAMETER = DEFAULT_DIAMETER_DP.dp
private const val DEFAULT_STROKE_DP = 8
private val DEFAULT_STROKE = DEFAULT_STROKE_DP.dp
