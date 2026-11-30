package app.margin.core.design.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import app.margin.core.design.theme.MarginTheme
import app.margin.core.design.theme.Palette
import app.margin.core.design.theme.Shapes
import app.margin.core.design.theme.Spacing
import app.margin.core.design.theme.TypeRamp

@Composable
fun PrimaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    contentDescriptionText: String = text,
    fillWidth: Boolean = true,
) {
    Button(
        onClick = onClick,
        modifier =
            modifier
                .then(if (fillWidth) Modifier.fillMaxWidth() else Modifier)
                .heightIn(min = Spacing.Sextuple)
                .semantics { contentDescription = contentDescriptionText },
        enabled = enabled,
        shape = Shapes.Pill,
        contentPadding = PaddingValues(horizontal = Spacing.DoubleHalf, vertical = Spacing.OneHalf),
    ) {
        Text(text = text.uppercase(), style = TypeRamp.ButtonText, color = Palette.Canvas)
    }
}

@Composable
fun SecondaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    contentDescriptionText: String = text,
    fillWidth: Boolean = true,
) {
    OutlinedButton(
        onClick = onClick,
        modifier =
            modifier
                .then(if (fillWidth) Modifier.fillMaxWidth() else Modifier)
                .heightIn(min = Spacing.Sextuple)
                .semantics { contentDescription = contentDescriptionText },
        enabled = enabled,
        shape = Shapes.Pill,
        border = BorderStroke(1.dp, Palette.Divider),
        contentPadding = PaddingValues(horizontal = Spacing.DoubleHalf, vertical = Spacing.OneHalf),
    ) {
        Text(text = text.uppercase(), style = TypeRamp.ButtonText, color = Palette.OnCanvasHigh)
    }
}

@Preview(showBackground = true)
@Composable
private fun ButtonsPreview() {
    MarginTheme {
        Column {
            PrimaryButton(text = "Save", onClick = {})
            Spacer(modifier = Modifier.height(Spacing.Half))
            SecondaryButton(text = "Delete", onClick = {})
        }
    }
}
