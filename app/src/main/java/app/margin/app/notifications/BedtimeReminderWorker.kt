package app.margin.app.notifications

import android.content.Context
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject

@HiltWorker
internal class BedtimeReminderWorker
    @AssistedInject
    constructor(
        @Assisted appContext: Context,
        @Assisted params: WorkerParameters,
        private val coordinator: NotificationCoordinator,
    ) : CoroutineWorker(appContext, params) {
        override suspend fun doWork(): Result {
            runCatching { coordinator.postBedtimeReminderNow() }
            runCatching { coordinator.scheduleNextBedtimeReminder(minimumDelayMillis = RESCHEDULE_GUARD_MILLIS) }
            return Result.success()
        }

        companion object {
            private const val RESCHEDULE_GUARD_MILLIS = 60L * 60L * 1000L
        }
    }
