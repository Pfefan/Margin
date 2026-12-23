package app.margin.app.notifications

import android.annotation.SuppressLint
import android.content.Context
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import app.margin.app.R
import app.margin.app.today.SleepPlannerStore
import app.margin.app.today.TodayBuildOptions
import app.margin.app.today.TodayStateBuilder
import app.margin.app.today.formatClockTime
import app.margin.core.data.repo.DayRepository
import app.margin.core.data.sync.SyncPostProcessor
import app.margin.core.domain.insights.SleepPlanSummary
import app.margin.core.domain.insights.SleepPlanner
import app.margin.core.domain.model.LocalDate
import app.margin.core.domain.scoring.StrainScorer
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import dagger.multibindings.IntoSet
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.time.LocalTime
import java.time.ZonedDateTime
import java.util.Locale
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

interface NotificationControls {
    fun isMorningRecoveryEnabled(): Boolean

    fun isBedtimeReminderEnabled(): Boolean

    suspend fun setMorningRecoveryEnabled(enabled: Boolean)

    suspend fun setBedtimeReminderEnabled(enabled: Boolean)

    suspend fun refreshBedtimeSchedule()
}

object NoOpNotificationControls : NotificationControls {
    override fun isMorningRecoveryEnabled(): Boolean = true

    override fun isBedtimeReminderEnabled(): Boolean = true

    override suspend fun setMorningRecoveryEnabled(enabled: Boolean) = Unit

    override suspend fun setBedtimeReminderEnabled(enabled: Boolean) = Unit

    override suspend fun refreshBedtimeSchedule() = Unit
}

@Singleton
class NotificationCoordinator
    @Inject
    constructor(
        @param:ApplicationContext private val context: Context,
        private val dayRepository: DayRepository,
        private val sleepPlannerStore: SleepPlannerStore,
        private val prefs: NotificationPrefsStore,
        private val clock: Clock,
    ) : SyncPostProcessor,
        NotificationControls {
        override fun isMorningRecoveryEnabled(): Boolean = prefs.isMorningRecoveryEnabled()

        override fun isBedtimeReminderEnabled(): Boolean = prefs.isBedtimeReminderEnabled()

        override suspend fun setMorningRecoveryEnabled(enabled: Boolean) {
            prefs.setMorningRecoveryEnabled(enabled)
        }

        override suspend fun setBedtimeReminderEnabled(enabled: Boolean) {
            prefs.setBedtimeReminderEnabled(enabled)
            scheduleNextBedtimeReminder(minimumDelayMillis = 0L)
        }

        override suspend fun refreshBedtimeSchedule() {
            scheduleNextBedtimeReminder(minimumDelayMillis = 0L)
        }

        override suspend fun onSyncCompleted(isHistoryBackfill: Boolean) {
            if (!isHistoryBackfill) {
                maybeNotifyMorningRecovery()
            }
            scheduleNextBedtimeReminder(minimumDelayMillis = 0L)
        }

        @SuppressLint("MissingPermission")
        suspend fun maybeNotifyMorningRecovery() {
            if (!prefs.isMorningRecoveryEnabled() || !MarginNotificationChannels.canPost(context)) return
            val today = currentLocalDate()
            if (prefs.lastNotifiedRecoveryEpochDay() >= today.epochDay) return
            val from = today.epochDay - NOTIFICATION_HISTORY_DAYS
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
            val recovery = uiState.recovery ?: return
            if (uiState.stateDateEpochDay != today.epochDay) return

            MarginNotificationChannels.ensureCreated(context)
            val zoneLabel = context.getString(recoveryZoneLabelRes(recovery))
            val title = context.getString(R.string.notification_morning_title, recovery, zoneLabel)
            val body =
                buildMorningBody(uiState.sleepHours, uiState.sleepPerformancePercent, uiState.optimalStrainLow, uiState.optimalStrainHigh)
            val notification =
                NotificationCompat
                    .Builder(context, MarginNotificationChannels.CHANNEL_MORNING_RECOVERY)
                    .setSmallIcon(R.drawable.ic_nav_today)
                    .setContentTitle(title)
                    .setContentText(body)
                    .setStyle(NotificationCompat.BigTextStyle().bigText(body))
                    .setAutoCancel(true)
                    .setContentIntent(MarginNotificationChannels.mainActivityPendingIntent(context, REQUEST_MORNING))
                    .build()
            NotificationManagerCompat.from(context).notify(MarginNotificationChannels.NOTIFICATION_ID_MORNING, notification)
            prefs.setLastNotifiedRecoveryEpochDay(today.epochDay)
        }

        @SuppressLint("MissingPermission")
        suspend fun postBedtimeReminderNow() {
            if (!prefs.isBedtimeReminderEnabled() || !MarginNotificationChannels.canPost(context)) return
            val plan = computeTonightSleepPlan()
            val bedtimeText = formatClockTime(plan.recommendedBedtimeMinutesOfDay)
            val lead = prefs.bedtimeLeadMinutes()
            MarginNotificationChannels.ensureCreated(context)
            val title = context.getString(R.string.notification_bedtime_title)
            val body = context.getString(R.string.notification_bedtime_body, bedtimeText, lead)
            val notification =
                NotificationCompat
                    .Builder(context, MarginNotificationChannels.CHANNEL_BEDTIME_REMINDER)
                    .setSmallIcon(R.drawable.ic_nav_today)
                    .setContentTitle(title)
                    .setContentText(body)
                    .setAutoCancel(true)
                    .setContentIntent(MarginNotificationChannels.mainActivityPendingIntent(context, REQUEST_BEDTIME))
                    .build()
            NotificationManagerCompat.from(context).notify(MarginNotificationChannels.NOTIFICATION_ID_BEDTIME, notification)
        }

        suspend fun scheduleNextBedtimeReminder(minimumDelayMillis: Long = 0L) {
            val workManager = runCatching { WorkManager.getInstance(context) }.getOrNull() ?: return
            if (!prefs.isBedtimeReminderEnabled()) {
                workManager.cancelUniqueWork(BEDTIME_WORK_NAME)
                return
            }
            val plan = computeTonightSleepPlan()
            val now = ZonedDateTime.now(clock)
            val delayMillis =
                computeNextReminderDelayMillis(
                    now = now,
                    bedtimeMinutesOfDay = plan.recommendedBedtimeMinutesOfDay,
                    leadMinutes = prefs.bedtimeLeadMinutes(),
                    minimumDelayMillis = minimumDelayMillis,
                )
            val request =
                OneTimeWorkRequestBuilder<BedtimeReminderWorker>()
                    .setInitialDelay(delayMillis, TimeUnit.MILLISECONDS)
                    .build()
            workManager.enqueueUniqueWork(BEDTIME_WORK_NAME, ExistingWorkPolicy.REPLACE, request)
        }

        private suspend fun computeTonightSleepPlan(): SleepPlanSummary {
            val today = currentLocalDate()
            val from = today.epochDay - BEDTIME_HISTORY_DAYS
            val days = dayRepository.daysSummaryBetween(from, today.epochDay)
            val zones = days.lastOrNull { it.heartRateZones != null }?.heartRateZones
            val todayRow = days.firstOrNull { it.calendarDate == today }
            val strainScore = todayRow?.let { StrainScorer.score(it, zones, allowPartial = true).value }
            val zoneOffsetSeconds =
                clock.zone.rules
                    .getOffset(Instant.now(clock))
                    .totalSeconds
            return SleepPlanner.plan(
                historyUpToDay = days,
                todayStrainScore = strainScore,
                goal = sleepPlannerStore.loadGoal(),
                targetWakeMinutesOfDay = sleepPlannerStore.loadWakeMinutes(),
                zoneOffsetSeconds = zoneOffsetSeconds,
            )
        }

        private fun buildMorningBody(
            sleepHours: Double?,
            sleepPerf: Int?,
            optLow: Double?,
            optHigh: Double?,
        ): String {
            val locale = Locale.getDefault()
            val parts =
                buildList {
                    if (sleepHours != null && sleepPerf != null) {
                        add(
                            context.getString(
                                R.string.notification_morning_sleep_part,
                                String.format(locale, "%.1f", sleepHours),
                                sleepPerf,
                            ),
                        )
                    }
                    if (optLow != null && optHigh != null) {
                        add(context.getString(R.string.strain_optimal_range, optLow, optHigh))
                    }
                }
            return if (parts.isNotEmpty()) {
                parts.joinToString(" · ")
            } else {
                context.getString(R.string.notification_morning_fallback_body)
            }
        }

        private fun recoveryZoneLabelRes(recovery: Int): Int =
            when {
                recovery >= RECOVERY_HIGH_THRESHOLD -> R.string.notification_zone_green
                recovery >= RECOVERY_MEDIUM_THRESHOLD -> R.string.notification_zone_yellow
                else -> R.string.notification_zone_red
            }

        private fun currentLocalDate(): LocalDate =
            LocalDate(
                java.time.LocalDate
                    .now(clock)
                    .toEpochDay(),
            )

        companion object {
            const val BEDTIME_WORK_NAME = "margin_bedtime_reminder"
            private const val NOTIFICATION_HISTORY_DAYS = 45L
            private const val BEDTIME_HISTORY_DAYS = 14L
            private const val REQUEST_MORNING = 2001
            private const val REQUEST_BEDTIME = 2002
            private const val RECOVERY_HIGH_THRESHOLD = 67
            private const val RECOVERY_MEDIUM_THRESHOLD = 34
            private const val MINUTES_PER_DAY = 1440
            private const val MINUTES_PER_HOUR = 60

            internal fun computeNextReminderDelayMillis(
                now: ZonedDateTime,
                bedtimeMinutesOfDay: Int,
                leadMinutes: Int,
                minimumDelayMillis: Long = 0L,
            ): Long {
                val reminderMinutes = Math.floorMod(bedtimeMinutesOfDay - leadMinutes, MINUTES_PER_DAY)
                val targetTime = LocalTime.of(reminderMinutes / MINUTES_PER_HOUR, reminderMinutes % MINUTES_PER_HOUR)
                var candidate = now.toLocalDate().atTime(targetTime).atZone(now.zone)
                while (Duration.between(now, candidate).toMillis() <= minimumDelayMillis) {
                    candidate = candidate.plusDays(1)
                }
                return Duration.between(now, candidate).toMillis()
            }
        }
    }

@Module
@InstallIn(SingletonComponent::class)
internal abstract class NotificationModule {
    @Binds
    @Singleton
    abstract fun bindNotificationControls(impl: NotificationCoordinator): NotificationControls

    @Binds
    @IntoSet
    abstract fun bindNotificationSyncPostProcessor(impl: NotificationCoordinator): SyncPostProcessor
}
