package app.margin.core.design.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val InkCanvas = Color(0xFF0B0E14)
private val InkRaised = Color(0xFF121722)
private val InkOutline = Color(0xFF232B3A)
private val TextPrimary = Color(0xFFE7ECF4)
private val TextSecondary = Color(0xFF9AA6B8)

private val MarginDarkColors =
    darkColorScheme(
        primary = Color(0xFF7FE7D2),
        onPrimary = Color(0xFF06231C),
        secondary = Color(0xFFB7A9F0),
        onSecondary = Color(0xFF1D1635),
        tertiary = Color(0xFF8FB8E8),
        onTertiary = Color(0xFF0D1B2C),
        background = InkCanvas,
        onBackground = TextPrimary,
        surface = InkCanvas,
        onSurface = TextPrimary,
        surfaceVariant = InkRaised,
        onSurfaceVariant = TextSecondary,
        outline = InkOutline,
    )

@Composable
fun MarginTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = MarginDarkColors,
        content = content,
    )
}
