package app.margin.core.design.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import app.margin.core.design.theme.MarginTheme
import app.margin.core.design.theme.Palette
import app.margin.core.design.theme.Shapes
import app.margin.core.design.theme.Spacing
import app.margin.core.design.theme.TypeRamp

@Composable
fun SectionCard(
    title: String,
    modifier: Modifier = Modifier,
    contentDescriptionText: String = title,
    titleStyle: TextStyle = TypeRamp.Label,
    content: @Composable ColumnScope.() -> Unit,
) {
    Surface(
        modifier =
            modifier
                .fillMaxWidth()
                .semantics { contentDescription = contentDescriptionText },
        shape = Shapes.Card,
        color = Palette.Surface,
        border = BorderStroke(1.dp, Palette.BorderSubtle),
    ) {
        Column(
            modifier = Modifier.padding(Spacing.Double),
            verticalArrangement = Arrangement.spacedBy(Spacing.OneHalf),
        ) {
            Text(text = title.uppercase(), style = titleStyle, color = Palette.OnCanvasMid)
            content()
        }
    }
}

@Preview(showBackground = true)
@Composable
private fun SectionCardPreview() {
    MarginTheme {
        SectionCard(title = "API Key") {
            Text(text = "Stored", style = TypeRamp.Body, color = Palette.OnCanvasMid)
        }
    }
}
