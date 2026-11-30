package app.margin.core.design.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.Preview
import app.margin.core.design.theme.MarginTheme
import app.margin.core.design.theme.Palette
import app.margin.core.design.theme.Shapes
import app.margin.core.design.theme.Spacing
import app.margin.core.design.theme.TypeRamp

@Composable
fun Banner(
    message: String,
    modifier: Modifier = Modifier,
    severity: BannerSeverity = BannerSeverity.WARNING,
    title: String? = null,
    onDismiss: (() -> Unit)? = null,
    dismissLabel: String = "Dismiss",
    contentDescriptionText: String = message,
) {
    val accent = accentColor(severity)
    Row(
        modifier =
            modifier
                .fillMaxWidth()
                .background(color = accent.copy(alpha = ACCENT_FILL_ALPHA), shape = Shapes.Row)
                .padding(Spacing.Double)
                .semantics { contentDescription = contentDescriptionText },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            if (title != null) {
                Text(text = title, style = TypeRamp.CardTitle, color = accent)
            }
            Text(text = message, style = TypeRamp.Body, color = Palette.OnCanvasHigh)
        }
        if (onDismiss != null) {
            Spacer(modifier = Modifier.width(Spacing.Double))
            TextButton(onClick = onDismiss) {
                Text(text = dismissLabel.uppercase(), style = TypeRamp.Label, color = accent)
            }
        }
    }
}

internal fun accentColor(severity: BannerSeverity): Color =
    when (severity) {
        BannerSeverity.WARNING -> Palette.StatusWarn
        BannerSeverity.ERROR -> Palette.StatusAlert
    }

@Preview(showBackground = true)
@Composable
private fun BannerPreview() {
    MarginTheme {
        Column {
            Banner(
                title = "Key expires soon",
                message = "Your API key expires in 7 days. Renew it to keep syncing.",
                severity = BannerSeverity.WARNING,
            )
            Spacer(modifier = Modifier.padding(top = Spacing.Half))
            Banner(
                message = "Garmin rejected the API key. Check and re-enter it.",
                severity = BannerSeverity.ERROR,
            )
        }
    }
}

private const val ACCENT_FILL_ALPHA = 0.12f
