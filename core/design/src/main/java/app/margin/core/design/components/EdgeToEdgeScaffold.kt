package app.margin.core.design.components

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.dp

@Composable
fun EdgeToEdgeScaffold(
    modifier: Modifier = Modifier,
    includeBottomInset: Boolean = true,
    content: @Composable () -> Unit,
) {
    val insets = WindowInsets.safeDrawing.asPaddingValues()
    val layoutDirection = LocalLayoutDirection.current
    Column(
        modifier =
            modifier
                .fillMaxSize()
                .padding(top = insets.calculateTopPadding())
                .padding(bottom = if (includeBottomInset) insets.calculateBottomPadding() else 0.dp)
                .padding(start = insets.calculateStartPadding(layoutDirection))
                .padding(end = insets.calculateEndPadding(layoutDirection)),
    ) {
        content()
    }
}
