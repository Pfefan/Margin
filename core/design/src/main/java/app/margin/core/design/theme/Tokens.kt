package app.margin.core.design.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.unit.dp

object Spacing {
    val Hair = 2.dp
    val Half = 4.dp
    val Base = 8.dp
    val OneHalf = 12.dp
    val Double = 16.dp
    val DoubleHalf = 20.dp
    val Triple = 24.dp
    val Quintuple = 40.dp
    val Sextuple = 48.dp
    val Wide = 72.dp
}

object Shapes {
    val Row = RoundedCornerShape(12.dp)
    val Card = RoundedCornerShape(12.dp)
    val Pill = RoundedCornerShape(percent = 50)
}

object Motion {
    const val SCREEN_TRANSITION_MILLIS = 200
    const val NAVIGATION_MILLIS = 300
    const val DIAL_UPDATE_MILLIS = 300
    const val DIAL_FIRST_LOAD_MILLIS = 1000
    const val TRACK_GAP_DEGREES = 10f
    const val GOAL_TICK_DEGREES = 1f
}

object GaugeGeometry {
    const val FULL_CIRCLE_DEGREES = 360f
    const val TWELVE_OCLOCK_START_DEGREES = -90f
}
