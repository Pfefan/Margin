package app.margin.core.design.components

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.Measurable
import androidx.compose.ui.layout.MeasureResult
import androidx.compose.ui.layout.MeasureScope
import androidx.compose.ui.layout.Placeable
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import app.margin.core.design.theme.MarginTheme
import app.margin.core.design.theme.Palette
import app.margin.core.design.theme.Spacing
import app.margin.core.design.theme.TypeRamp

private val MinLabelGap = 12.dp
private val MinTouchHeight = 48.dp

@Composable
fun StatusRow(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
    valueColor: Color? = null,
    contentDescriptionText: String = "$label: $value",
) {
    Layout(
        content = {
            Text(
                text = label.uppercase(),
                style = TypeRamp.Label,
                color = Palette.OnCanvasMid,
            )
            Text(
                text = value,
                style = TypeRamp.Body,
                color = valueColor ?: Palette.OnCanvasHigh,
            )
        },
        modifier =
            modifier
                .testTag("status_row")
                .fillMaxWidth()
                .heightIn(min = MinTouchHeight)
                .padding(vertical = Spacing.Half)
                .semantics { contentDescription = contentDescriptionText },
    ) { measurables, constraints ->
        measureStatusRow(measurables, constraints)
    }
}

private fun MeasureScope.measureStatusRow(
    measurables: List<Measurable>,
    constraints: Constraints,
): MeasureResult {
    val gap = MinLabelGap.roundToPx()
    val label = measurables[0].measure(Constraints(maxWidth = constraints.maxWidth))
    val value = measurables[1].measure(Constraints(maxWidth = constraints.maxWidth))
    val fitsInline = label.width + gap + value.width <= constraints.maxWidth
    return if (fitsInline) {
        measureSideBySide(label, value, constraints)
    } else {
        measureStacked(label, value, constraints)
    }
}

private fun MeasureScope.measureStacked(
    label: Placeable,
    value: Placeable,
    constraints: Constraints,
): MeasureResult {
    val height = maxOf(label.height + value.height, constraints.minHeight)
    return layout(constraints.maxWidth, height) {
        label.placeRelative(0, 0)
        value.placeRelative(0, label.height)
    }
}

private fun MeasureScope.measureSideBySide(
    label: Placeable,
    value: Placeable,
    constraints: Constraints,
): MeasureResult {
    val width = constraints.maxWidth
    val height = maxOf(label.height, value.height, constraints.minHeight)
    return layout(width, height) {
        label.placeRelative(0, (height - label.height) / 2)
        value.placeRelative(width - value.width, (height - value.height) / 2)
    }
}

@Preview(showBackground = true)
@Composable
private fun StatusRowPreview() {
    MarginTheme {
        Column {
            StatusRow(label = "Connection", value = "Connected", valueColor = Palette.StatusGood)
            StatusRow(label = "Key expires in", value = "23 days", valueColor = Palette.StatusWarn)
            StatusRow(label = "Letzte Synchronisierung", value = "22.11.2026, 08:14:32", valueColor = Palette.StatusIdle)
        }
    }
}

@Preview(showBackground = true, widthDp = 160)
@Composable
private fun StatusRowNarrowPreview() {
    MarginTheme {
        Column {
            StatusRow(label = "Letzte Synchronisierung", value = "22.11.2026, 08:14:32")
            StatusRow(label = "Date range", value = "2026-11-01 – 2026-11-22")
        }
    }
}

@Preview(showBackground = true, fontScale = 1.8f, widthDp = 200)
@Composable
private fun StatusRowLargeFontPreview() {
    MarginTheme {
        Column {
            StatusRow(label = "Letzte Synchronisierung", value = "22.11.2026, 08:14:32")
            StatusRow(label = "Connection", value = "Verbunden")
        }
    }
}
