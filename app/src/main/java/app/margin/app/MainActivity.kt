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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import app.margin.app.journal.JournalScreen
import app.margin.app.settings.SettingsScreen
import app.margin.app.today.TodayScreen
import app.margin.core.design.theme.MarginTheme
import app.margin.core.design.theme.Motion
import app.margin.core.design.theme.Palette
import dagger.hilt.android.AndroidEntryPoint

private enum class AppScreen {
    TODAY,
    SETTINGS,
    JOURNAL,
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
                Surface(modifier = Modifier.fillMaxSize(), color = Palette.Canvas) {
                    var screen by rememberSaveable { mutableStateOf(AppScreen.TODAY) }
                    BackHandler(enabled = screen != AppScreen.TODAY) { screen = AppScreen.TODAY }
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
                                )
                            }

                            AppScreen.SETTINGS -> {
                                SettingsScreen(onBack = { screen = AppScreen.TODAY })
                            }

                            AppScreen.JOURNAL -> {
                                JournalScreen(onBack = { screen = AppScreen.TODAY })
                            }
                        }
                    }
                }
            }
        }
    }
}
