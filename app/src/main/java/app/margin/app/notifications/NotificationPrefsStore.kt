package app.margin.app.notifications

import android.content.Context
import androidx.core.content.edit
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Inject
import javax.inject.Singleton

interface NotificationPrefsStore {
    fun isMorningRecoveryEnabled(): Boolean

    fun setMorningRecoveryEnabled(enabled: Boolean)

    fun isBedtimeReminderEnabled(): Boolean

    fun setBedtimeReminderEnabled(enabled: Boolean)

    fun bedtimeLeadMinutes(): Int

    fun lastNotifiedRecoveryEpochDay(): Long

    fun setLastNotifiedRecoveryEpochDay(epochDay: Long)

    companion object {
        const val DEFAULT_BEDTIME_LEAD_MINUTES = 30
    }
}

class InMemoryNotificationPrefsStore(
    private var morningEnabled: Boolean = true,
    private var bedtimeEnabled: Boolean = true,
    private val leadMinutes: Int = NotificationPrefsStore.DEFAULT_BEDTIME_LEAD_MINUTES,
    private var lastEpochDay: Long = 0L,
) : NotificationPrefsStore {
    override fun isMorningRecoveryEnabled(): Boolean = morningEnabled

    override fun setMorningRecoveryEnabled(enabled: Boolean) {
        morningEnabled = enabled
    }

    override fun isBedtimeReminderEnabled(): Boolean = bedtimeEnabled

    override fun setBedtimeReminderEnabled(enabled: Boolean) {
        bedtimeEnabled = enabled
    }

    override fun bedtimeLeadMinutes(): Int = leadMinutes

    override fun lastNotifiedRecoveryEpochDay(): Long = lastEpochDay

    override fun setLastNotifiedRecoveryEpochDay(epochDay: Long) {
        lastEpochDay = epochDay
    }
}

@Singleton
class SharedPrefsNotificationPrefsStore
    @Inject
    constructor(
        @param:ApplicationContext context: Context,
    ) : NotificationPrefsStore {
        private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

        override fun isMorningRecoveryEnabled(): Boolean = prefs.getBoolean(KEY_MORNING_ENABLED, true)

        override fun setMorningRecoveryEnabled(enabled: Boolean) {
            prefs.edit { putBoolean(KEY_MORNING_ENABLED, enabled) }
        }

        override fun isBedtimeReminderEnabled(): Boolean = prefs.getBoolean(KEY_BEDTIME_ENABLED, true)

        override fun setBedtimeReminderEnabled(enabled: Boolean) {
            prefs.edit { putBoolean(KEY_BEDTIME_ENABLED, enabled) }
        }

        override fun bedtimeLeadMinutes(): Int = prefs.getInt(KEY_BEDTIME_LEAD_MINUTES, NotificationPrefsStore.DEFAULT_BEDTIME_LEAD_MINUTES)

        override fun lastNotifiedRecoveryEpochDay(): Long = prefs.getLong(KEY_LAST_NOTIFIED_DAY, 0L)

        override fun setLastNotifiedRecoveryEpochDay(epochDay: Long) {
            prefs.edit { putLong(KEY_LAST_NOTIFIED_DAY, epochDay) }
        }

        companion object {
            private const val PREFS_NAME = "margin_notifications"
            private const val KEY_MORNING_ENABLED = "morning_recovery_enabled"
            private const val KEY_BEDTIME_ENABLED = "bedtime_reminder_enabled"
            private const val KEY_BEDTIME_LEAD_MINUTES = "bedtime_lead_minutes"
            private const val KEY_LAST_NOTIFIED_DAY = "last_notified_recovery_epoch_day"
        }
    }

@Module
@InstallIn(SingletonComponent::class)
internal abstract class NotificationPrefsModule {
    @Binds
    @Singleton
    abstract fun bindNotificationPrefsStore(impl: SharedPrefsNotificationPrefsStore): NotificationPrefsStore
}
