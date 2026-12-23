package app.margin.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import app.margin.app.journal.JournalScreen
import app.margin.app.settings.SettingsScreen
import app.margin.app.today.TodayScreen
import app.margin.app.trends.TrendsScreen
import app.margin.core.design.theme.MarginTheme
import app.margin.core.design.theme.Motion
import app.margin.core.design.theme.Palette
import app.margin.core.design.theme.Shapes
import app.margin.core.design.theme.Spacing
import app.margin.core.design.theme.TypeRamp
import dagger.hilt.android.AndroidEntryPoint
import java.time.LocalDate

private enum class AppScreen(
    val labelRes: Int,
    val iconRes: Int,
) {
    TODAY(R.string.nav_today, R.drawable.ic_nav_today),
    TRENDS(R.string.nav_trends, R.drawable.ic_nav_trends),
    JOURNAL(R.string.nav_journal, R.drawable.ic_nav_journal),
    SETTINGS(R.string.nav_settings, R.drawable.ic_nav_settings),
}

@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
        )
        setContent {
            MarginTheme {
                MarginAppScaffold()
            }
        }
    }
}

@Composable
private fun MarginAppScaffold() {
    var screen by rememberSaveable { mutableStateOf(AppScreen.TODAY) }
    var selectedEpochDay by rememberSaveable { mutableLongStateOf(LocalDate.now().toEpochDay()) }
    BackHandler(enabled = screen != AppScreen.TODAY) { screen = AppScreen.TODAY }

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        containerColor = Palette.Canvas,
        bottomBar = { FloatingBottomNavBar(current = screen, onSelect = { screen = it }) },
    ) { innerPadding ->
        Box(modifier = Modifier.fillMaxSize().padding(bottom = innerPadding.calculateBottomPadding())) {
            AnimatedContent(
                targetState = screen,
                transitionSpec = {
                    fadeIn(tween(Motion.SCREEN_TRANSITION_MILLIS)) togetherWith
                        fadeOut(tween(Motion.SCREEN_TRANSITION_MILLIS))
                },
                label = "screen-transition",
            ) { current ->
                when (current) {
                    AppScreen.TODAY -> {
                        TodayScreen(
                            onOpenSettings = { screen = AppScreen.SETTINGS },
                            onOpenJournal = { screen = AppScreen.JOURNAL },
                            onSelectedDayChanged = { selectedEpochDay = it },
                            includeBottomInset = false,
                        )
                    }

                    AppScreen.TRENDS -> {
                        TrendsScreen(includeBottomInset = false)
                    }

                    AppScreen.JOURNAL -> {
                        JournalScreen(
                            targetEpochDay = selectedEpochDay,
                            includeBottomInset = false,
                        )
                    }

                    AppScreen.SETTINGS -> {
                        SettingsScreen(includeBottomInset = false)
                    }
                }
            }
        }
    }
}

@Composable
private fun FloatingBottomNavBar(
    current: AppScreen,
    onSelect: (AppScreen) -> Unit,
) {
    Box(
        modifier =
            Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = Spacing.Double, vertical = Spacing.Base),
    ) {
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(28.dp),
            color = Palette.Surface,
            border = BorderStroke(1.dp, Palette.BorderSubtle),
            shadowElevation = 8.dp,
        ) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = Spacing.Base, vertical = Spacing.Base),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                AppScreen.entries.forEach { destination ->
                    val selected = destination == current
                    val tint = if (selected) Palette.OnCanvasHigh else Palette.OnCanvasMid
                    Column(
                        modifier =
                            Modifier
                                .weight(1f)
                                .clip(Shapes.Pill)
                                .clickable { onSelect(destination) }
                                .padding(vertical = Spacing.Half),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(Spacing.Hair),
                    ) {
                        Icon(
                            painter = painterResource(destination.iconRes),
                            contentDescription = stringResource(destination.labelRes),
                            tint = tint,
                            modifier = Modifier.size(22.dp),
                        )
                        Text(
                            text = stringResource(destination.labelRes).uppercase(),
                            style = TypeRamp.MicroLabel,
                            color = tint,
                            maxLines = 1,
                            softWrap = false,
                            overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }
    }
}
