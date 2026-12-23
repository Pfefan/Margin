package app.margin.app.today

import android.text.format.DateFormat
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLocale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import app.margin.app.R
import app.margin.app.coach.CoachSheet
import app.margin.core.design.components.EdgeToEdgeScaffold
import app.margin.core.design.components.PrimaryButton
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
import kotlinx.coroutines.launch

@Composable
fun TodayScreen(
    viewModel: TodayViewModel = hiltViewModel(),
    onOpenSettings: () -> Unit = {},
    onOpenJournal: () -> Unit = {},
    onSelectedDayChanged: (Long) -> Unit = {},
    includeBottomInset: Boolean = true,
) {
    val state by viewModel.state.collectAsState()
    LifecycleResumeEffect(viewModel) {
        viewModel.refreshIfDateChanged()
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
                onOpenJournal = onOpenJournal,
                onAutoFillYesterdayJournal = viewModel::autoFillYesterdayJournal,
                onPreviousDay = viewModel::showPreviousDay,
                onNextDay = viewModel::showNextDay,
                onJumpToToday = viewModel::jumpToToday,
                onSelectDate = viewModel::selectDate,
                onSyncNow = viewModel::syncNow,
                onSelectSleepGoal = viewModel::selectSleepGoal,
                onAdjustWakeMinutes = viewModel::adjustWakeMinutes,
            ),
        includeBottomInset = includeBottomInset,
    )
}

internal enum class HomePillar(
    val labelRes: Int,
) {
    OVERVIEW(R.string.pillar_overview),
    SLEEP(R.string.pillar_sleep),
    RECOVERY(R.string.pillar_recovery),
    STRAIN(R.string.pillar_strain),
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun TodayScreenContent(
    state: TodayUiState,
    actions: TodayActions = TodayActions(),
    includeBottomInset: Boolean = true,
) {
    val haptics = LocalHapticFeedback.current
    val tick: (() -> Unit) -> () -> Unit = { action ->
        {
            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            action()
        }
    }
    var showCalendar by remember { mutableStateOf(false) }
    var showCoach by remember { mutableStateOf(false) }
    var selectedWorkout by remember { mutableStateOf<WorkoutSummaryUi?>(null) }
    val pagerState = rememberPagerState(pageCount = { HomePillar.entries.size })
    val scope = rememberCoroutineScope()
    val navigateToPillar: (HomePillar) -> Unit = { target ->
        scope.launch { pagerState.animateScrollToPage(target.ordinal) }
    }

    EdgeToEdgeScaffold(includeBottomInset = includeBottomInset) {
        PullToRefreshBox(
            isRefreshing = state.isSyncing,
            onRefresh = tick(actions.onSyncNow),
            modifier = Modifier.fillMaxSize(),
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                DateSelectorHeader(
                    title = dayTitle(state),
                    state = state,
                    onPreviousDay = tick(actions.onPreviousDay),
                    onNextDay = tick(actions.onNextDay),
                    onOpenCalendar = { showCalendar = true },
                )
                PillarTabBar(
                    selected = HomePillar.entries[pagerState.currentPage],
                    onSelect = { pillar ->
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        navigateToPillar(pillar)
                    },
                )
                HorizontalDivider(color = Palette.Divider, thickness = 1.dp)
                TodayBody(state, pagerState, actions, navigateToPillar, { selectedWorkout = it }, { showCoach = true })
            }
        }
    }

    TodayOverlays(
        state = state,
        showCalendar = showCalendar,
        showCoach = showCoach,
        selectedWorkout = selectedWorkout,
        onSelectDate = actions.onSelectDate,
        onDismissCalendar = { showCalendar = false },
        onDismissCoach = { showCoach = false },
        onDismissWorkout = { selectedWorkout = null },
    )
}

@Suppress("LongParameterList")
@Composable
private fun TodayOverlays(
    state: TodayUiState,
    showCalendar: Boolean,
    showCoach: Boolean,
    selectedWorkout: WorkoutSummaryUi?,
    onSelectDate: (Long) -> Unit,
    onDismissCalendar: () -> Unit,
    onDismissCoach: () -> Unit,
    onDismissWorkout: () -> Unit,
) {
    if (showCalendar && state.todayEpochDay > 0L) {
        TodayCalendarOverlay(state, onSelectDate, onDismissCalendar)
    }
    if (showCoach) {
        CoachSheet(todayState = state, onDismiss = onDismissCoach)
    }
    selectedWorkout?.let { workout ->
        WorkoutDetailSheet(workout = workout, onDismiss = onDismissWorkout)
    }
}

@Composable
private fun TodayCalendarOverlay(
    state: TodayUiState,
    onSelectDate: (Long) -> Unit,
    onDismiss: () -> Unit,
) {
    val haptics = LocalHapticFeedback.current
    CalendarSheet(
        selectedEpochDay = state.selectedEpochDay,
        todayEpochDay = state.todayEpochDay,
        recoveryByDay = state.calendarRecoveryByDay,
        onSelectDate = { epoch ->
            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            onSelectDate(epoch)
        },
        onDismiss = onDismiss,
    )
}

@Suppress("LongParameterList")
@Composable
private fun TodayBody(
    state: TodayUiState,
    pagerState: androidx.compose.foundation.pager.PagerState,
    actions: TodayActions,
    onSelectPillar: (HomePillar) -> Unit,
    onSelectWorkout: (WorkoutSummaryUi) -> Unit,
    onOpenCoach: () -> Unit,
) {
    when {
        state.isLoading -> {
            TodayLoadingBody()
        }

        state.emptyDay -> {
            TodayEmptyBody(state, actions.onOpenSettings)
        }

        else -> {
            HorizontalPager(state = pagerState, modifier = Modifier.fillMaxSize()) { page ->
                when (HomePillar.entries[page]) {
                    HomePillar.OVERVIEW -> {
                        OverviewPillar(
                            state = state,
                            onSelectPillar = onSelectPillar,
                            onSelectWorkout = onSelectWorkout,
                            onOpenJournal = actions.onOpenJournal,
                            onAutoFillYesterdayJournal = actions.onAutoFillYesterdayJournal,
                            onOpenCoach = onOpenCoach,
                        )
                    }

                    HomePillar.SLEEP -> {
                        SleepPillar(state, actions.onSelectSleepGoal, actions.onAdjustWakeMinutes)
                    }

                    HomePillar.RECOVERY -> {
                        RecoveryPillar(state)
                    }

                    HomePillar.STRAIN -> {
                        StrainPillar(state, onSelectWorkout)
                    }
                }
            }
        }
    }
}

@Composable
private fun DateSelectorHeader(
    title: String,
    state: TodayUiState,
    onPreviousDay: () -> Unit,
    onNextDay: () -> Unit,
    onOpenCalendar: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = Spacing.Double, vertical = Spacing.OneHalf),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        SecondaryButton(
            text = "\u2039",
            onClick = onPreviousDay,
            enabled = state.canGoPrevious,
            contentDescriptionText = stringResource(R.string.today_day_previous),
            fillWidth = false,
        )
        Surface(
            modifier = Modifier.clip(Shapes.Pill).clickable(enabled = state.todayEpochDay > 0L, onClick = onOpenCalendar),
            shape = Shapes.Pill,
            color = Palette.Surface,
            border = BorderStroke(1.dp, Palette.BorderDefault),
        ) {
            Text(
                text = title.uppercase(),
                style = TypeRamp.Label,
                color = Palette.OnCanvasHigh,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(horizontal = Spacing.Double, vertical = Spacing.Base),
            )
        }
        SecondaryButton(
            text = "\u203A",
            onClick = onNextDay,
            enabled = state.canGoNext,
            contentDescriptionText = stringResource(R.string.today_day_next),
            fillWidth = false,
        )
    }
}

@Composable
private fun PillarTabBar(
    selected: HomePillar,
    onSelect: (HomePillar) -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = Spacing.Base),
        horizontalArrangement = Arrangement.SpaceEvenly,
    ) {
        HomePillar.entries.forEach { pillar ->
            val isSelected = pillar == selected
            Column(
                modifier =
                    Modifier
                        .weight(1f)
                        .clickable { onSelect(pillar) }
                        .padding(top = Spacing.Base),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(Spacing.Base),
            ) {
                Text(
                    text = stringResource(pillar.labelRes).uppercase(),
                    style = TypeRamp.MicroLabel,
                    color = if (isSelected) Palette.OnCanvasHigh else Palette.OnCanvasMid,
                )
                Box(
                    modifier =
                        Modifier
                            .fillMaxWidth(TAB_INDICATOR_FRACTION)
                            .height(2.dp)
                            .background(if (isSelected) Palette.OnCanvasHigh else Color.Transparent),
                )
            }
        }
    }
}

@Composable
private fun TodayLoadingBody() {
    Box(
        modifier = Modifier.fillMaxSize(),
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
    Column(modifier = Modifier.fillMaxWidth().padding(Spacing.Double)) {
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
internal fun StatusNotes(state: TodayUiState) {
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
        border = BorderStroke(1.dp, Palette.BorderSubtle),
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
internal fun SummaryCard(lines: List<String>) {
    if (lines.isEmpty()) return
    SectionCard(title = stringResource(R.string.today_summary)) {
        lines.forEach { line ->
            Text(text = line, style = TypeRamp.Body, color = Palette.OnCanvasHigh)
        }
    }
}

@Composable
internal fun DriversCard(drivers: List<RecoveryDriver>) {
    if (drivers.isEmpty()) return
    val haptics = LocalHapticFeedback.current
    var expanded by remember(drivers) { mutableStateOf<DriverInput?>(null) }
    SectionCard(title = stringResource(R.string.today_drivers_title)) {
        drivers.forEach { driver ->
            val isExpanded = expanded == driver.input
            DriverRow(driver = driver, expanded = isExpanded) {
                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                expanded = if (isExpanded) null else driver.input
            }
        }
    }
}

@Composable
private fun DriverRow(
    driver: RecoveryDriver,
    expanded: Boolean,
    onClick: () -> Unit,
) {
    val color = driverColor(driver.score)
    Column(
        modifier =
            Modifier
                .fillMaxWidth()
                .clip(Shapes.Row)
                .clickable(onClick = onClick)
                .padding(vertical = Spacing.Half),
        verticalArrangement = Arrangement.spacedBy(Spacing.Half),
    ) {
        Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = stringResource(driverLabel(driver.input)),
                style = TypeRamp.Body,
                color = Palette.OnCanvasHigh,
                modifier = Modifier.weight(1f),
            )
            Text(text = driver.score.toString(), style = TypeRamp.MetricValueSmall, color = color)
            Text(
                text = if (expanded) " \u25B4" else " \u25BE",
                style = TypeRamp.BodySmall,
                color = Palette.OnCanvasMid,
            )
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
            Box(
                modifier =
                    Modifier
                        .align(Alignment.Center)
                        .width(BASELINE_TICK_WIDTH)
                        .height(DRIVER_BAR_HEIGHT)
                        .background(Palette.BorderDefault),
            )
        }
        AnimatedVisibility(visible = expanded) {
            DriverDetailPanel(driver)
        }
    }
}

@Composable
private fun DriverDetailPanel(driver: RecoveryDriver) {
    Column(
        modifier = Modifier.padding(top = Spacing.Half),
        verticalArrangement = Arrangement.spacedBy(Spacing.Half),
    ) {
        val meta =
            when {
                driver.actualText != null && driver.baselineText != null -> {
                    stringResource(R.string.driver_detail_vs_baseline, driver.actualText, driver.baselineText, driver.weightPercent)
                }

                driver.actualText != null -> {
                    stringResource(R.string.driver_detail_value_only, driver.actualText, driver.weightPercent)
                }

                else -> {
                    null
                }
            }
        meta?.let { Text(text = it, style = TypeRamp.MicroLabel, color = Palette.OnCanvasHigh) }
        Text(text = stringResource(driverDescription(driver.input)), style = TypeRamp.BodySmall, color = Palette.OnCanvasMid)
    }
}

private fun driverDescription(input: DriverInput): Int =
    when (input) {
        DriverInput.HRV -> R.string.driver_desc_hrv
        DriverInput.RESTING_HR -> R.string.driver_desc_rhr
        DriverInput.SLEEP_DURATION -> R.string.driver_desc_sleep_duration
        DriverInput.SLEEP_COMPOSITION -> R.string.driver_desc_sleep_composition
        DriverInput.SLEEP_RESPIRATION -> R.string.driver_desc_sleep_respiration
        DriverInput.BODY_BATTERY -> R.string.driver_desc_body_battery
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
internal fun AlertsCard(alerts: List<TrendAlert>) {
    if (alerts.isEmpty()) return
    SectionCard(title = stringResource(R.string.today_alerts)) {
        alerts.forEach { alert ->
            Text(text = alert.message, style = TypeRamp.Body, color = Palette.StatusAlert)
        }
    }
}

@Composable
internal fun recoveryColor(state: TodayUiState): Color =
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

internal fun stateLabel(state: String): Int =
    when (state) {
        "calibrating" -> R.string.today_state_calibrating
        "partial_day" -> R.string.today_state_partial
        "no_data" -> R.string.today_state_no_data
        else -> R.string.today_state_no_data
    }

private const val CALIBRATION_NIGHTS = 14
private const val RECOVERY_SCALE = 100f
private const val RECOVERY_HIGH_THRESHOLD = 67
private const val RECOVERY_MEDIUM_THRESHOLD = 34
private const val MIN_BAR_FRACTION = 0.02f
private const val TAB_INDICATOR_FRACTION = 0.7f
private val DRIVER_BAR_HEIGHT = 6.dp
private val BASELINE_TICK_WIDTH = 1.5.dp
