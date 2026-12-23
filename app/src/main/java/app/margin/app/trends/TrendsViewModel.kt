package app.margin.app.trends

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.margin.app.di.IoDispatcher
import app.margin.core.data.repo.DayRepository
import app.margin.core.domain.insights.PrecomputedDailyScores
import app.margin.core.domain.insights.WeeklyReviewAnalyzer
import app.margin.core.domain.insights.WeeklyReviewSummary
import app.margin.core.domain.model.DayMetrics
import app.margin.core.domain.model.JournalDay
import app.margin.core.domain.scoring.BaselineBuilder
import app.margin.core.domain.scoring.RecoveryScorer
import app.margin.core.domain.scoring.StrainScorer
import dagger.hilt.android.lifecycle.HiltViewModel
import java.time.Clock
import java.time.Instant
import javax.inject.Inject
import kotlin.math.roundToInt
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch

enum class TrendMetric {
    RECOVERY,
    STRAIN,
    HRV,
    RHR,
    SLEEP,
}

enum class TrendRange(
    val days: Int,
) {
    WEEK(WEEK_DAYS),
    MONTH(MONTH_DAYS),
    QUARTER(QUARTER_DAYS),
    HALF_YEAR(HALF_YEAR_DAYS),
}

data class TrendPoint(
    val epochDay: Long,
    val value: Double,
)

data class TrendsUiState(
    val metric: TrendMetric = TrendMetric.RECOVERY,
    val range: TrendRange = TrendRange.MONTH,
    val points: List<TrendPoint> = emptyList(),
    val bandLow: Double? = null,
    val bandHigh: Double? = null,
    val average: Double? = null,
    val min: Double? = null,
    val max: Double? = null,
    val weeklyReview: WeeklyReviewSummary? = null,
    val isLoading: Boolean = true,
)

@HiltViewModel
class TrendsViewModel
    @Inject
    constructor(
        private val dayRepository: DayRepository,
        private val clock: Clock,
        @param:IoDispatcher private val ioDispatcher: CoroutineDispatcher,
    ) : ViewModel() {
        private val selectedMetric = MutableStateFlow(TrendMetric.RECOVERY)
        private val selectedRange = MutableStateFlow(TrendRange.MONTH)
        private val cachedHistory = MutableStateFlow<HistoryData?>(null)
        private val _state = MutableStateFlow(TrendsUiState())
        val state: StateFlow<TrendsUiState> = _state.asStateFlow()

        private data class HistoryData(
            val todayEpochDay: Long,
            val seriesByMetric: Map<TrendMetric, List<TrendPoint>>,
            val weeklyReview: WeeklyReviewSummary?,
        )

        init {
            viewModelScope.launch(ioDispatcher) {
                val today = currentEpochDay()
                launch {
                    dayRepository.observeDay(today).collect { loadHistory() }
                }
                combine(cachedHistory, selectedMetric, selectedRange) { history, metric, range ->
                    if (history == null) {
                        TrendsUiState(metric = metric, range = range, isLoading = true)
                    } else {
                        buildUiState(history, metric, range)
                    }
                }.collect { _state.value = it }
            }
        }

        fun selectMetric(metric: TrendMetric) {
            selectedMetric.value = metric
        }

        fun selectRange(range: TrendRange) {
            selectedRange.value = range
        }

        fun refresh() {
            viewModelScope.launch(ioDispatcher) { loadHistory() }
        }

        fun refreshIfDateChanged() {
            val cached = cachedHistory.value
            if (cached == null || cached.todayEpochDay != currentEpochDay()) {
                refresh()
            }
        }

        private fun currentEpochDay(): Long =
            java.time.LocalDate
                .now(clock)
                .toEpochDay()

        private suspend fun loadHistory() {
            val today = currentEpochDay()
            val from = today - HISTORY_WINDOW_DAYS
            val days = dayRepository.daysSummaryBetween(from, today).filter { it.hasAnySignal }
            val journals = dayRepository.journalsBetween(from, today).associateBy { it.calendarDate.epochDay }
            val zoneOffsetSeconds =
                clock.zone.rules
                    .getOffset(Instant.now(clock))
                    .totalSeconds
            val series = precomputeAllSeries(today, days, journals)
            val precomputed =
                PrecomputedDailyScores(
                    recoveryByEpochDay =
                        series[TrendMetric.RECOVERY]
                            .orEmpty()
                            .associate { it.epochDay to it.value.roundToInt() },
                    strain21ByEpochDay =
                        series[TrendMetric.STRAIN]
                            .orEmpty()
                            .associate { it.epochDay to it.value },
                )
            val weeklyReview = WeeklyReviewAnalyzer.analyze(days, journals, today, zoneOffsetSeconds, precomputed)
            cachedHistory.value = HistoryData(today, series, weeklyReview)
        }

        private fun buildUiState(
            history: HistoryData,
            metric: TrendMetric,
            range: TrendRange,
        ): TrendsUiState {
            val cutoff = history.todayEpochDay - (range.days - 1)
            val allPoints = history.seriesByMetric[metric].orEmpty()
            val windowed = allPoints.filter { it.epochDay >= cutoff }
            val values = windowed.map { it.value }
            val baselineValues = allPoints.takeLast(BASELINE_DAYS).map { it.value }.sorted()
            val (p25, p75) = quartiles(baselineValues)
            return TrendsUiState(
                metric = metric,
                range = range,
                points = windowed,
                bandLow = p25,
                bandHigh = p75,
                average = values.takeIf { it.isNotEmpty() }?.average(),
                min = values.minOrNull(),
                max = values.maxOrNull(),
                weeklyReview = history.weeklyReview,
                isLoading = false,
            )
        }

        private fun precomputeAllSeries(
            todayEpochDay: Long,
            days: List<DayMetrics>,
            journals: Map<Long, JournalDay>,
        ): Map<TrendMetric, List<TrendPoint>> {
            val pairs = days.map { it to journals[it.calendarDate.epochDay] }
            val baselinesByDay = BaselineBuilder.buildByDay(pairs)
            val zones = days.lastOrNull { it.heartRateZones != null }?.heartRateZones
            val buckets = TrendMetric.entries.associateWith { mutableListOf<TrendPoint>() }
            days.forEach { day ->
                val epoch = day.calendarDate.epochDay
                val baseline = baselinesByDay[epoch] ?: BaselineBuilder.build(pairs, day.calendarDate)
                RecoveryScorer.score(day, baseline).value?.let {
                    buckets.getValue(TrendMetric.RECOVERY).add(TrendPoint(epoch, it.toDouble()))
                }
                val isToday = epoch == todayEpochDay
                StrainScorer.score(day, zones, allowPartial = isToday).value?.let {
                    buckets.getValue(TrendMetric.STRAIN).add(TrendPoint(epoch, it * MAX_STRAIN_21 / SCALE_100))
                }
                day.hrv?.lastNightAvgMs?.let {
                    buckets.getValue(TrendMetric.HRV).add(TrendPoint(epoch, it.toDouble()))
                }
                day.heartRate?.restingHeartRate?.let {
                    buckets.getValue(TrendMetric.RHR).add(TrendPoint(epoch, it.toDouble()))
                }
                day.sleep?.totalSleepSeconds?.let {
                    buckets.getValue(TrendMetric.SLEEP).add(TrendPoint(epoch, it / SECONDS_PER_HOUR))
                }
            }
            return buckets
        }

        private fun quartiles(sorted: List<Double>): Pair<Double?, Double?> {
            if (sorted.size < MIN_QUARTILE_SAMPLES) return null to null
            val lowIdx = (sorted.size - 1) / QUARTILE_DIVISOR
            val highIdx = (sorted.size - 1) * UPPER_QUARTILE_NUMERATOR / QUARTILE_DIVISOR
            return sorted[lowIdx] to sorted[highIdx]
        }

        companion object {
            private const val HISTORY_WINDOW_DAYS = 210L
            private const val BASELINE_DAYS = 30
            private const val MIN_QUARTILE_SAMPLES = 4
            private const val QUARTILE_DIVISOR = 4
            private const val UPPER_QUARTILE_NUMERATOR = 3
            private const val MAX_STRAIN_21 = 21.0
            private const val SCALE_100 = 100.0
            private const val SECONDS_PER_HOUR = 3600.0
        }
    }

private const val WEEK_DAYS = 7
private const val MONTH_DAYS = 30
private const val QUARTER_DAYS = 90
private const val HALF_YEAR_DAYS = 180
