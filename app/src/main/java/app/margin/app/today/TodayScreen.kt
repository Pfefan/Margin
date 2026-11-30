package app.margin.app.today

import android.text.format.DateFormat
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLocale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import app.margin.app.R
import app.margin.core.design.components.EdgeToEdgeScaffold
import app.margin.core.design.components.PrimaryButton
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
    onSelectedDayChanged: (Long) -> Unit = {},
    includeBottomInset: Boolean = true,
) {
    val state by viewModel.state.collectAsState()
    LifecycleResumeEffect(viewModel) {
        viewModel.refresh()
        onPauseOrDispose {}
    }
    LaunchedEffect(state.selectedEpochDay) {
        if (state.selectedEpochDay > 0L) onSelectedDayChanged(state.selectedEpochDay)
    }
    TodayScreenContent(
        state = state,
        actions =
            TodayActions(
                onOpenSettings = onOpenSettings,
                onPreviousDay = viewModel::showPreviousDay,
                onNextDay = viewModel::showNextDay,
                onJumpToToday = viewModel::jumpToToday,
                onSyncNow = viewModel::syncNow,
            ),
        includeBottomInset = includeBottomInset,
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun TodayScreenContent(
    state: TodayUiState,
    actions: TodayActions = TodayActions(),
    includeBottomInset: Boolean = true,
) {
    val haptics = LocalHapticFeedback.current
    val goPrevious = {
        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        actions.onPreviousDay()
    }
    val goNext = {
        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        actions.onNextDay()
    }
    EdgeToEdgeScaffold(includeBottomInset = includeBottomInset) {
        PullToRefreshBox(
            isRefreshing = state.isSyncing,
            onRefresh = {
                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                actions.onSyncNow()
            },
            modifier =
                Modifier
                    .fillMaxSize()
                    .horizontalDaySwipe(
                        canGoPrevious = state.canGoPrevious,
                        canGoNext = state.canGoNext,
                        onPrevious = goPrevious,
                        onNext = goNext,
                    ),
        ) {
            TodayScrollContent(state, actions, goPrevious, goNext)
        }
    }
}

@Composable
private fun TodayScrollContent(
    state: TodayUiState,
    actions: TodayActions,
    onPreviousDay: () -> Unit,
    onNextDay: () -> Unit,
) {
    val haptics = LocalHapticFeedback.current
    Column(
        modifier =
            Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = Spacing.Double, vertical = Spacing.Double),
        verticalArrangement = Arrangement.spacedBy(Spacing.Double),
    ) {
        TodayHeader(
            title = dayTitle(state),
            state = state,
            onPreviousDay = onPreviousDay,
            onNextDay = onNextDay,
            onJumpToToday = {
                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                actions.onJumpToToday()
            },
        )
        when {
            state.isLoading -> TodayLoadingBody()
            state.emptyDay -> TodayEmptyBody(state, actions.onOpenSettings)
            else -> TodayBody(state)
        }
    }
}

private fun Modifier.horizontalDaySwipe(
    canGoPrevious: Boolean,
    canGoNext: Boolean,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
): Modifier =
    pointerInput(canGoPrevious, canGoNext) {
        var accumulated = 0f
        detectHorizontalDragGestures(
            onDragStart = { accumulated = 0f },
            onDragEnd = {
                if (accumulated > SWIPE_THRESHOLD_PX && canGoPrevious) {
                    onPrevious()
                } else if (accumulated < -SWIPE_THRESHOLD_PX && canGoNext) {
                    onNext()
                }
                accumulated = 0f
            },
            onHorizontalDrag = { _, dragAmount -> accumulated += dragAmount },
        )
    }

@Composable
private fun TodayHeader(
    title: String,
    state: TodayUiState,
    onPreviousDay: () -> Unit,
    onNextDay: () -> Unit,
    onJumpToToday: () -> Unit,
) {
    val showNavigation = state.canGoPrevious || state.canGoNext
    val isPastDay = state.canGoNext
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Spacing.Base),
    ) {
        if (showNavigation) {
            SecondaryButton(
                text = "\u2039",
                onClick = onPreviousDay,
                enabled = state.canGoPrevious,
                contentDescriptionText = stringResource(R.string.today_day_previous),
                fillWidth = false,
            )
        }
        Column(
            modifier =
                Modifier
                    .weight(1f)
                    .then(if (isPastDay) Modifier.clickable(onClick = onJumpToToday) else Modifier),
            horizontalAlignment = if (showNavigation) Alignment.CenterHorizontally else Alignment.Start,
        ) {
            Text(
                text = title.uppercase(),
                style = TypeRamp.SectionTitle,
                color = Palette.OnCanvasHigh,
                textAlign = if (showNavigation) TextAlign.Center else TextAlign.Start,
            )
            if (isPastDay) {
                Text(
                    text = stringResource(R.string.today_jump_to_today).uppercase(),
                    style = TypeRamp.MicroLabel,
                    color = Palette.PrimaryAction,
                )
            }
        }
        if (showNavigation) {
            SecondaryButton(
                text = "\u203A",
                onClick = onNextDay,
                enabled = state.canGoNext,
                contentDescriptionText = stringResource(R.string.today_day_next),
                fillWidth = false,
            )
        }
    }
}

@Composable
private fun TodayLoadingBody() {
    Box(
        modifier = Modifier.fillMaxWidth().padding(vertical = Spacing.Wide),
        contentAlignment = Alignment.Center,
    ) {
        CircularProgressIndicator(
            modifier = Modifier.size(Spacing.Quintuple),
            color = Palette.PrimaryAction,
            trackColor = Palette.TrackEmpty,
            strokeWidth = 2.dp,
        )
    }
}

@Composable
private fun TodayEmptyBody(
    state: TodayUiState,
    onOpenSettings: () -> Unit,
) {
    val isToday = state.selectedEpochDay == state.todayEpochDay
    if (!state.hasApiKey && isToday) {
        SectionCard(title = stringResource(R.string.settings_api_key_section)) {
            Text(text = stringResource(R.string.today_no_key), style = TypeRamp.Body, color = Palette.OnCanvasMid)
            PrimaryButton(text = stringResource(R.string.today_setup_key), onClick = onOpenSettings)
        }
        return
    }
    Text(
        text = stringResource(if (isToday) R.string.today_empty else R.string.today_empty_day),
        style = TypeRamp.Body,
        color = Palette.OnCanvasMid,
    )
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
private fun TodayBody(state: TodayUiState) {
    StatusNotes(state)
    DialCluster(state)
    SummaryCard(state.summaryLines)
    DriversCard(state.drivers)
    AlertsCard(state.alerts)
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
private const val SWIPE_THRESHOLD_PX = 140f
private val DRIVER_BAR_HEIGHT = 6.dp
private val HERO_DIAMETER = 176.dp
private val HERO_STROKE = 10.dp
private val SMALL_DIAMETER = 96.dp
private val SMALL_STROKE = 6.dp
