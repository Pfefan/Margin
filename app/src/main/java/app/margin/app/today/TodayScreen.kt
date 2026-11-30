package app.margin.app.today

import android.text.format.DateFormat
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLocale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import app.margin.app.R
import app.margin.core.design.components.EdgeToEdgeScaffold
import app.margin.core.design.components.ProgressDial
import app.margin.core.design.components.SecondaryButton
import app.margin.core.design.components.SectionCard
import app.margin.core.design.theme.Palette
import app.margin.core.design.theme.Shapes
import app.margin.core.design.theme.Spacing
import app.margin.core.design.theme.TypeRamp
import app.margin.core.domain.summary.TrendAlert
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

@Composable
fun TodayScreen(
    viewModel: TodayViewModel = hiltViewModel(),
    onOpenSettings: () -> Unit = {},
    onOpenJournal: () -> Unit = {},
) {
    val state by viewModel.state.collectAsState()
    LifecycleResumeEffect(viewModel) {
        viewModel.refresh()
        onPauseOrDispose {}
    }
    TodayScreenContent(state, onOpenSettings, onOpenJournal, viewModel::showPreviousDay, viewModel::showNextDay)
}

@Composable
internal fun TodayScreenContent(
    state: TodayUiState,
    onOpenSettings: () -> Unit = {},
    onOpenJournal: () -> Unit = {},
    onPreviousDay: () -> Unit = {},
    onNextDay: () -> Unit = {},
) {
    EdgeToEdgeScaffold {
        Column(
            modifier =
                Modifier
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = Spacing.Double, vertical = Spacing.Double),
            verticalArrangement = Arrangement.spacedBy(Spacing.Double),
        ) {
            TodayHeader(
                title = dayTitle(state),
                state = state,
                onPreviousDay = onPreviousDay,
                onNextDay = onNextDay,
                onOpenSettings = onOpenSettings,
            )
            if (state.emptyDay) {
                val isToday = state.selectedEpochDay == state.todayEpochDay
                Text(
                    text = stringResource(if (isToday) R.string.today_empty else R.string.today_empty_day),
                    style = TypeRamp.Body,
                    color = Palette.OnCanvasMid,
                )
                return@Column
            }
            TodayBody(state, onOpenJournal)
        }
    }
}

@Composable
private fun TodayHeader(
    title: String,
    state: TodayUiState,
    onPreviousDay: () -> Unit,
    onNextDay: () -> Unit,
    onOpenSettings: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Spacing.Base),
    ) {
        if (state.canGoPrevious || state.canGoNext) {
            SecondaryButton(
                text = "\u2039",
                onClick = onPreviousDay,
                enabled = state.canGoPrevious,
                contentDescriptionText = stringResource(R.string.today_day_previous),
                fillWidth = false,
            )
        }
        Text(
            text = title.uppercase(),
            style = TypeRamp.SectionTitle,
            color = Palette.OnCanvasHigh,
            modifier = Modifier.weight(1f),
        )
        if (state.canGoPrevious || state.canGoNext) {
            SecondaryButton(
                text = "\u203A",
                onClick = onNextDay,
                enabled = state.canGoNext,
                contentDescriptionText = stringResource(R.string.today_day_next),
                fillWidth = false,
            )
        }
        SecondaryButton(
            text = stringResource(R.string.settings_title),
            onClick = onOpenSettings,
            fillWidth = false,
        )
    }
}

@Composable
private fun dayTitle(state: TodayUiState): String {
    val daysAgo = state.todayEpochDay - state.selectedEpochDay
    return when {
        daysAgo <= 0L -> {
            stringResource(R.string.today_title)
        }

        daysAgo == 1L -> {
            stringResource(R.string.today_yesterday)
        }

        else -> {
            val locale = LocalLocale.current.platformLocale
            val pattern = DateFormat.getBestDateTimePattern(locale, "EEEdM")
            DateTimeFormatter
                .ofPattern(pattern, locale)
                .format(LocalDate.ofEpochDay(state.selectedEpochDay))
        }
    }
}

@Composable
private fun TodayBody(
    state: TodayUiState,
    onOpenJournal: () -> Unit,
) {
    StatusNotes(state)
    DialCluster(state)
    SummaryCard(state.summaryLines)
    DriversCard(state.drivers)
    AlertsCard(state.alerts)
    SecondaryButton(
        text = stringResource(R.string.journal_habits_section),
        onClick = onOpenJournal,
    )
    Spacer(modifier = Modifier.height(Spacing.Base))
}

@Composable
private fun StatusNotes(state: TodayUiState) {
    val notes = mutableListOf<String>()
    state.stateDateEpochDay?.takeIf { state.fallback }?.let { epochDay ->
        val date = LocalDate.ofEpochDay(epochDay)
        val formatted = date.format(DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM))
        notes.add(stringResource(R.string.today_as_of, formatted))
    }
    if (state.calibrating) {
        notes.add(stringResource(R.string.today_calibrating_progress, state.nightsAvailable, CALIBRATION_NIGHTS))
    } else if (state.missing.isNotEmpty()) {
        val names = state.missing.map { stringResource(missingLabel(it)) }.joinToString(", ")
        notes.add(stringResource(R.string.today_missing_inputs, names))
    }
    if (notes.isEmpty()) return
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = Shapes.Row,
        color = Palette.Surface,
        border = BorderStroke(1.dp, Palette.Divider),
    ) {
        Column(
            modifier = Modifier.padding(horizontal = Spacing.Double, vertical = Spacing.OneHalf),
            verticalArrangement = Arrangement.spacedBy(Spacing.Half),
        ) {
            notes.forEach { note ->
                Text(text = note, style = TypeRamp.BodySmall, color = Palette.OnCanvasMid)
            }
        }
    }
}

@Composable
private fun DialCluster(state: TodayUiState) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(Spacing.Base),
        modifier = Modifier.fillMaxWidth().padding(vertical = Spacing.Base),
    ) {
        ProgressDial(
            progress = (state.recovery ?: 0) / RECOVERY_SCALE,
            color = recoveryColor(state),
            valueText = state.recovery?.toString() ?: stringResource(stateLabel(state.recoveryState)),
            diameter = HERO_DIAMETER,
            stroke = HERO_STROKE,
            valueStyle = if (state.recovery != null) TypeRamp.HeroValue else TypeRamp.MetricValue,
        )
        Text(
            text = stringResource(R.string.today_recovery).uppercase(),
            style = TypeRamp.Label,
            color = Palette.OnCanvasMid,
        )
        Spacer(modifier = Modifier.height(Spacing.Base))
        SecondaryDialsRow(state)
    }
}

@Composable
private fun SecondaryDialsRow(state: TodayUiState) {
    val sleepText =
        state.sleepHours?.let { stringResource(R.string.today_sleep_dial, it) }
            ?: stringResource(R.string.today_value_missing)
    Row(
        horizontalArrangement = Arrangement.spacedBy(Spacing.Quintuple),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        SmallDial(
            label = stringResource(R.string.today_strain),
            progress = (state.strain ?: 0) / STRAIN_SCALE,
            valueText = state.strain?.toString() ?: stringResource(R.string.today_value_missing),
            color = Palette.Strain,
        )
        SmallDial(
            label = stringResource(R.string.today_sleep),
            progress = ((state.sleepHours ?: 0.0) / SLEEP_NEED_HOURS).toFloat(),
            valueText = sleepText,
            color = Palette.Sleep,
        )
    }
}

@Composable
private fun SummaryCard(lines: List<String>) {
    if (lines.isEmpty()) return
    SectionCard(title = stringResource(R.string.today_summary)) {
        lines.forEach { line ->
            Text(text = line, style = TypeRamp.Body, color = Palette.OnCanvasHigh)
        }
    }
}

@Composable
private fun DriversCard(drivers: List<RecoveryDriver>) {
    if (drivers.isEmpty()) return
    SectionCard(title = stringResource(R.string.today_drivers_title)) {
        drivers.forEach { driver ->
            val color = driverColor(driver.score)
            Column(verticalArrangement = Arrangement.spacedBy(Spacing.Half)) {
                Row(modifier = Modifier.fillMaxWidth()) {
                    Text(
                        text = stringResource(driverLabel(driver.input)),
                        style = TypeRamp.Body,
                        color = Palette.OnCanvasHigh,
                        modifier = Modifier.weight(1f),
                    )
                    Text(text = driver.score.toString(), style = TypeRamp.MetricValueSmall, color = color)
                }
                Box(
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .height(DRIVER_BAR_HEIGHT)
                            .clip(Shapes.Pill)
                            .background(Palette.TrackEmpty),
                ) {
                    Box(
                        modifier =
                            Modifier
                                .fillMaxWidth((driver.score / RECOVERY_SCALE).coerceIn(MIN_BAR_FRACTION, 1f))
                                .height(DRIVER_BAR_HEIGHT)
                                .clip(Shapes.Pill)
                                .background(color),
                    )
                }
            }
        }
    }
}

private fun driverColor(score: Int): Color =
    when {
        score >= RECOVERY_HIGH_THRESHOLD -> Palette.RecoveryHigh
        score >= RECOVERY_MEDIUM_THRESHOLD -> Palette.RecoveryMedium
        else -> Palette.RecoveryLow
    }

private fun driverLabel(input: DriverInput): Int =
    when (input) {
        DriverInput.HRV -> R.string.today_driver_hrv
        DriverInput.RESTING_HR -> R.string.today_driver_resting_hr
        DriverInput.SLEEP_DURATION -> R.string.today_driver_sleep_duration
        DriverInput.SLEEP_COMPOSITION -> R.string.today_driver_sleep_composition
        DriverInput.SLEEP_RESPIRATION -> R.string.today_driver_sleep_respiration
        DriverInput.BODY_BATTERY -> R.string.today_driver_body_battery
    }

@Composable
private fun AlertsCard(alerts: List<TrendAlert>) {
    if (alerts.isEmpty()) return
    SectionCard(title = stringResource(R.string.today_alerts)) {
        alerts.forEach { alert ->
            Text(text = alert.message, style = TypeRamp.Body, color = Palette.StatusAlert)
        }
    }
}

@Composable
private fun SmallDial(
    label: String,
    progress: Float,
    valueText: String,
    color: Color,
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(Spacing.Half),
    ) {
        ProgressDial(
            progress = progress,
            color = color,
            valueText = valueText,
            diameter = SMALL_DIAMETER,
            stroke = SMALL_STROKE,
            valueStyle = TypeRamp.MetricValue,
        )
        Text(text = label.uppercase(), style = TypeRamp.MicroLabel, color = Palette.OnCanvasMid)
    }
}

@Composable
private fun recoveryColor(state: TodayUiState): Color =
    when {
        state.recovery == null -> Palette.NoData
        state.recovery >= RECOVERY_HIGH_THRESHOLD -> Palette.RecoveryHigh
        state.recovery >= RECOVERY_MEDIUM_THRESHOLD -> Palette.RecoveryMedium
        else -> Palette.RecoveryLow
    }

private fun missingLabel(input: MissingInput): Int =
    when (input) {
        MissingInput.SLEEP -> R.string.today_missing_sleep
        MissingInput.HRV -> R.string.today_missing_hrv
        MissingInput.RESTING_HR -> R.string.today_missing_resting_hr
    }

private fun stateLabel(state: String): Int =
    when (state) {
        "calibrating" -> R.string.today_state_calibrating
        "partial_day" -> R.string.today_state_partial
        "no_data" -> R.string.today_state_no_data
        else -> R.string.today_state_no_data
    }

private const val CALIBRATION_NIGHTS = 14
private const val RECOVERY_SCALE = 100f
private const val STRAIN_SCALE = 100f
private const val SLEEP_NEED_HOURS = 9.0
private const val RECOVERY_HIGH_THRESHOLD = 67
private const val RECOVERY_MEDIUM_THRESHOLD = 34
private const val MIN_BAR_FRACTION = 0.02f
private val DRIVER_BAR_HEIGHT = 6.dp
private val HERO_DIAMETER = 176.dp
private val HERO_STROKE = 10.dp
private val SMALL_DIAMETER = 96.dp
private val SMALL_STROKE = 6.dp
