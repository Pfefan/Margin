package app.margin.app.design

import android.app.Application
import android.content.ComponentName
import android.content.pm.ActivityInfo
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import app.margin.core.design.components.StatusRow
import app.margin.core.design.theme.MarginTheme
import org.junit.Rule
import org.junit.Test
import org.junit.rules.ExternalResource
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
internal class StatusRowMeasureTest {
    @get:Rule(order = 0)
    val registerComposeHostActivity: ExternalResource = RegisterComposeHostRule()

    @get:Rule(order = 1)
    val compose = createComposeRule()

    @Test
    fun inlineRowMeasuresWithoutCrashing() {
        compose.setContent { MarginTheme { StatusRow(label = "Status", value = "Verbunden") } }
        compose.waitForIdle()
        compose.onNodeWithTag("status_row").assertExists()
    }

    @Test
    fun narrowWidthStacksInsteadOfCrashing() {
        compose.setContent {
            MarginTheme {
                Box(Modifier.width(160.dp)) {
                    StatusRow(label = "Letzte Synchronisierung", value = "22.11.2026, 08:14:32")
                }
            }
        }
        compose.waitForIdle()
        compose.onNodeWithTag("status_row").assertExists()
    }

    @Test
    fun largeFontScaleMeasuresWithoutCrashing() {
        compose.setContent {
            MarginTheme {
                Box(Modifier.width(200.dp)) {
                    val density = LocalDensity.current
                    CompositionLocalProvider(
                        LocalDensity provides Density(density.density, fontScale = 1.8f),
                    ) {
                        StatusRow(label = "Letzte Synchronisierung", value = "22.11.2026, 08:14:32")
                    }
                }
            }
        }
        compose.waitForIdle()
        compose.onNodeWithTag("status_row").assertExists()
    }

    @Test
    fun rowKeepsMinimumTouchHeight() {
        compose.setContent { MarginTheme { StatusRow(label = "Status", value = "Verbunden") } }
        compose.waitForIdle()
        compose.onNodeWithTag("status_row").assertHeightIsAtLeast(48.dp)
    }
}

private class RegisterComposeHostRule : ExternalResource() {
    override fun before() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val activityInfo =
            ActivityInfo().apply {
                name = ComponentActivity::class.java.name
                packageName = app.packageName
            }
        shadowOf(app.packageManager).addOrUpdateActivity(activityInfo)
    }
}
