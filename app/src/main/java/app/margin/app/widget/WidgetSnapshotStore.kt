package app.margin.app.widget

import android.content.Context
import androidx.core.content.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.glance.appwidget.state.updateAppWidgetState
import app.margin.app.today.SleepPlannerStore
import app.margin.app.today.TodayBuildOptions
import app.margin.app.today.TodayStateBuilder
import app.margin.core.data.repo.DayRepository
import app.margin.core.data.sync.SyncPostProcessor
import app.margin.core.domain.model.LocalDate
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import dagger.multibindings.IntoSet
import java.time.Clock
import java.time.Instant
import javax.inject.Inject
import javax.inject.Singleton

data class WidgetSnapshot(
    val epochDay: Long = 0L,
    val sleepPerformancePercent: Int? = null,
    val recoveryPercent: Int? = null,
    val strain21: Double? = null,
    val optimalStrainLow: Double? = null,
    val optimalStrainHigh: Double? = null,
    val updatedMillis: Long = 0L,
)

interface WidgetSnapshotStore {
    fun read(): WidgetSnapshot

    fun write(snapshot: WidgetSnapshot)
}

@Singleton
class SharedPrefsWidgetSnapshotStore
    @Inject
    constructor(
        @param:ApplicationContext private val context: Context,
    ) : WidgetSnapshotStore {
        private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

        override fun read(): WidgetSnapshot =
            WidgetSnapshot(
                epochDay = prefs.getLong(KEY_EPOCH_DAY, 0L),
                sleepPerformancePercent = prefs.getIntOrNull(KEY_SLEEP_PCT),
                recoveryPercent = prefs.getIntOrNull(KEY_RECOVERY_PCT),
                strain21 = prefs.getDoubleOrNull(KEY_STRAIN_21),
                optimalStrainLow = prefs.getDoubleOrNull(KEY_OPT_LOW),
                optimalStrainHigh = prefs.getDoubleOrNull(KEY_OPT_HIGH),
                updatedMillis = prefs.getLong(KEY_UPDATED_MILLIS, 0L),
            )

        override fun write(snapshot: WidgetSnapshot) {
            prefs.edit {
                putLong(KEY_EPOCH_DAY, snapshot.epochDay)
                putNullableInt(KEY_SLEEP_PCT, snapshot.sleepPerformancePercent)
                putNullableInt(KEY_RECOVERY_PCT, snapshot.recoveryPercent)
                putNullableDouble(KEY_STRAIN_21, snapshot.strain21)
                putNullableDouble(KEY_OPT_LOW, snapshot.optimalStrainLow)
                putNullableDouble(KEY_OPT_HIGH, snapshot.optimalStrainHigh)
                putLong(KEY_UPDATED_MILLIS, snapshot.updatedMillis)
            }
        }

        private fun android.content.SharedPreferences.getIntOrNull(key: String): Int? = if (contains(key)) getInt(key, 0) else null

        private fun android.content.SharedPreferences.getDoubleOrNull(key: String): Double? =
            if (contains(key)) java.lang.Double.longBitsToDouble(getLong(key, 0L)) else null

        private fun android.content.SharedPreferences.Editor.putNullableInt(
            key: String,
            value: Int?,
        ) {
            if (value == null) remove(key) else putInt(key, value)
        }

        private fun android.content.SharedPreferences.Editor.putNullableDouble(
            key: String,
            value: Double?,
        ) {
            if (value == null) remove(key) else putLong(key, java.lang.Double.doubleToRawLongBits(value))
        }

        companion object {
            private const val PREFS_NAME = "margin_widget_snapshot"
            private const val KEY_EPOCH_DAY = "epoch_day"
            private const val KEY_SLEEP_PCT = "sleep_pct"
            private const val KEY_RECOVERY_PCT = "recovery_pct"
            private const val KEY_STRAIN_21 = "strain_21"
            private const val KEY_OPT_LOW = "opt_low"
            private const val KEY_OPT_HIGH = "opt_high"
            private const val KEY_UPDATED_MILLIS = "updated_millis"

            fun readDirect(context: Context): WidgetSnapshot = SharedPrefsWidgetSnapshotStore(context.applicationContext).read()
        }
    }

@Singleton
class WidgetUpdater
    @Inject
    constructor(
        @param:ApplicationContext private val context: Context,
        private val dayRepository: DayRepository,
        private val sleepPlannerStore: SleepPlannerStore,
        private val snapshotStore: WidgetSnapshotStore,
        private val clock: Clock,
    ) : SyncPostProcessor {
        override suspend fun onSyncCompleted(isHistoryBackfill: Boolean) {
            refreshFromRepository()
        }

        suspend fun refreshFromRepository() {
            val today =
                LocalDate(
                    java.time.LocalDate
                        .now(clock)
                        .toEpochDay(),
                )
            val from = today.epochDay - WIDGET_HISTORY_DAYS
            val days = dayRepository.daysSummaryBetween(from, today.epochDay)
            val journals = dayRepository.journalsBetween(from, today.epochDay).associateBy { it.calendarDate.epochDay }
            val zoneOffsetSeconds =
                clock.zone.rules
                    .getOffset(Instant.now(clock))
                    .totalSeconds
            val uiState =
                TodayStateBuilder.build(
                    today = today,
                    days = days,
                    journals = journals,
                    options =
                        TodayBuildOptions(
                            sleepGoal = sleepPlannerStore.loadGoal(),
                            targetWakeMinutes = sleepPlannerStore.loadWakeMinutes(),
                            zoneOffsetSeconds = zoneOffsetSeconds,
                        ),
                )
            val snapshot =
                WidgetSnapshot(
                    epochDay = uiState.stateDateEpochDay ?: today.epochDay,
                    sleepPerformancePercent = uiState.sleepPerformancePercent,
                    recoveryPercent = uiState.recovery,
                    strain21 = uiState.strain21,
                    optimalStrainLow = uiState.optimalStrainLow,
                    optimalStrainHigh = uiState.optimalStrainHigh,
                    updatedMillis = clock.millis(),
                )
            publishSnapshot(snapshot)
        }

        suspend fun publishSnapshot(snapshot: WidgetSnapshot) {
            snapshotStore.write(snapshot)
            pushRevisionToGlance()
        }

        private suspend fun pushRevisionToGlance() {
            val revision = clock.millis()
            runCatching {
                val glanceIds = GlanceAppWidgetManager(context).getGlanceIds(MarginGlanceWidget::class.java)
                val widget = MarginGlanceWidget()
                glanceIds.forEach { glanceId ->
                    updateAppWidgetState(context, glanceId) { prefs ->
                        prefs[WIDGET_REVISION_KEY] = revision
                    }
                    widget.update(context, glanceId)
                }
            }
        }

        companion object {
            val WIDGET_REVISION_KEY = longPreferencesKey("margin_widget_revision")
            private const val WIDGET_HISTORY_DAYS = 45L
        }
    }

@Module
@InstallIn(SingletonComponent::class)
internal abstract class WidgetModule {
    @Binds
    @Singleton
    abstract fun bindWidgetSnapshotStore(impl: SharedPrefsWidgetSnapshotStore): WidgetSnapshotStore

    @Binds
    @IntoSet
    abstract fun bindWidgetSyncPostProcessor(impl: WidgetUpdater): SyncPostProcessor
}
