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
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import app.margin.app.journal.JournalScreen
import app.margin.app.settings.SettingsScreen
import app.margin.app.today.TodayScreen
import app.margin.core.design.theme.MarginTheme
import app.margin.core.design.theme.Motion
import app.margin.core.design.theme.Palette
import app.margin.core.design.theme.TypeRamp
import dagger.hilt.android.AndroidEntryPoint
import java.time.LocalDate

private enum class AppScreen(
    val labelRes: Int,
    val iconRes: Int,
) {
    TODAY(R.string.nav_today, R.drawable.ic_nav_today),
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
        bottomBar = { MarginBottomBar(current = screen, onSelect = { screen = it }) },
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
                            onSelectedDayChanged = { selectedEpochDay = it },
                            includeBottomInset = false,
                        )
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
private fun MarginBottomBar(
    current: AppScreen,
    onSelect: (AppScreen) -> Unit,
) {
    Column {
        HorizontalDivider(color = Palette.Divider, thickness = 1.dp)
        NavigationBar(
            containerColor = Palette.Canvas,
            tonalElevation = 0.dp,
        ) {
            AppScreen.entries.forEach { destination ->
                val selected = destination == current
                NavigationBarItem(
                    selected = selected,
                    onClick = { onSelect(destination) },
                    icon = {
                        Icon(
                            painter = painterResource(destination.iconRes),
                            contentDescription = stringResource(destination.labelRes),
                            modifier = Modifier.size(24.dp),
                        )
                    },
                    label = {
                        Text(
                            text = stringResource(destination.labelRes).uppercase(),
                            style = TypeRamp.MicroLabel,
                        )
                    },
                    colors =
                        NavigationBarItemDefaults.colors(
                            selectedIconColor = Palette.PrimaryAction,
                            selectedTextColor = Palette.PrimaryAction,
                            unselectedIconColor = Palette.OnCanvasMid,
                            unselectedTextColor = Palette.OnCanvasMid,
                            indicatorColor = Color.Transparent,
                        ),
                )
            }
        }
    }
}
