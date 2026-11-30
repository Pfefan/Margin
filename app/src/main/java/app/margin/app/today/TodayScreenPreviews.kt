package app.margin.app.today

import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.Preview
import app.margin.core.design.theme.MarginTheme
import app.margin.core.domain.summary.TrendAlert

@Preview(showBackground = true)
@Composable
private fun TodayScreenPreview() {
    MarginTheme {
        TodayScreenContent(
            state =
                TodayUiState(
                    recovery = 72,
                    recoveryState = "scored",
                    strain = 45,
                    strainState = "scored",
                    sleepHours = 7.5,
                    summaryLines = listOf("Overnight HRV is close to your baseline.", "Slept 7.5 hours, close to your sleep need."),
                    alerts = listOf(TrendAlert(TrendAlert.Kind.SLEEP_DEBT, "Sleep debt over the last week: 3 hours behind your need.")),
                    calibrating = false,
                    emptyDay = false,
                    isLoading = false,
                ),
        )
    }
}

@Preview(showBackground = true)
@Composable
private fun TodayScreenEmptyPreview() {
    MarginTheme {
        TodayScreenContent(state = TodayUiState(emptyDay = true, isLoading = false))
    }
}

@Preview(showBackground = true)
@Composable
private fun TodayScreenCalibratingPreview() {
    MarginTheme {
        TodayScreenContent(
            state = TodayUiState(recoveryState = "calibrating", calibrating = true, emptyDay = false, isLoading = false),
        )
    }
}

@Preview(showBackground = true, locale = "de", widthDp = 360)
@Composable
private fun TodayScreenGermanPreview() {
    MarginTheme {
        TodayScreenContent(
            state =
                TodayUiState(
                    recovery = 43,
                    recoveryState = "scored",
                    strain = 12,
                    strainState = "scored",
                    sleepHours = 6.5,
                    summaryLines = listOf("Overnight HRV is 18% below your baseline.", "Slept 6.5 hours, 1.5 hours short of your need."),
                    alerts = listOf(TrendAlert(TrendAlert.Kind.FALLING_HRV, "Overnight HRV has fallen 12% over the last few nights.")),
                    calibrating = false,
                    emptyDay = false,
                ),
        )
    }
}

@Preview(showBackground = true, fontScale = 1.8f, widthDp = 360)
@Composable
private fun TodayScreenLargeFontPreview() {
    MarginTheme {
        TodayScreenContent(
            state =
                TodayUiState(
                    recovery = 88,
                    recoveryState = "scored",
                    strain = 55,
                    strainState = "scored",
                    sleepHours = 8.2,
                    summaryLines = listOf("Overnight HRV is close to your baseline."),
                    calibrating = false,
                    emptyDay = false,
                ),
        )
    }
}

@Preview(showBackground = true)
@Composable
private fun TodayScreenFallbackPreview() {
    MarginTheme {
        TodayScreenContent(
            state =
                TodayUiState(
                    recovery = 64,
                    recoveryState = "scored",
                    sleepHours = 7.1,
                    emptyDay = false,
                    stateDateEpochDay = PREVIEW_EPOCH_DAY,
                    fallback = true,
                    missing = listOf(MissingInput.SLEEP, MissingInput.HRV),
                ),
        )
    }
}

@Preview(showBackground = true, locale = "de", fontScale = 1.8f, widthDp = 360)
@Composable
private fun TodayScreenCalibratingProgressPreview() {
    MarginTheme {
        TodayScreenContent(
            state =
                TodayUiState(
                    recoveryState = "calibrating",
                    calibrating = true,
                    nightsAvailable = 9,
                    emptyDay = false,
                ),
        )
    }
}

private const val PREVIEW_EPOCH_DAY = 20_780L
