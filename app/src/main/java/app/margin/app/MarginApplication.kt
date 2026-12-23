package app.margin.app

import android.app.Application
import androidx.hilt.work.HiltWorkerFactory
import androidx.work.Configuration
import app.margin.app.coach.LocalAiEngine
import app.margin.app.notifications.MarginNotificationChannels
import app.margin.app.notifications.NotificationControls
import app.margin.app.widget.WidgetUpdater
import app.margin.core.data.repo.KeyRepository
import app.margin.core.data.sync.SyncScheduler
import dagger.Lazy
import dagger.hilt.android.HiltAndroidApp
import javax.inject.Inject
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

@HiltAndroidApp
class MarginApplication :
    Application(),
    Configuration.Provider {
    @Inject lateinit var workerFactory: HiltWorkerFactory

    @Inject lateinit var keyRepository: KeyRepository

    @Inject lateinit var syncScheduler: SyncScheduler

    @Inject lateinit var notificationControls: Lazy<NotificationControls>

    @Inject lateinit var widgetUpdater: Lazy<WidgetUpdater>

    @Inject lateinit var localAiEngine: Lazy<LocalAiEngine>

    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override val workManagerConfiguration: Configuration
        get() = Configuration.Builder().setWorkerFactory(workerFactory).build()

    override fun onCreate() {
        super.onCreate()
        MarginNotificationChannels.ensureCreated(this)
        // Periodic sync used to be enqueued only when a key was saved; a reinstall or cleared WorkManager
        // state silently stopped it. KEEP policy makes this idempotent.
        appScope.launch {
            runCatching { if (keyRepository.hasApiKey()) syncScheduler.schedulePeriodicSync() }
            runCatching { notificationControls.get().refreshBedtimeSchedule() }
            runCatching { widgetUpdater.get().refreshFromRepository() }
        }
    }

    @Suppress("DEPRECATION")
    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        if (level >= TRIM_MEMORY_BACKGROUND) {
            appScope.launch { runCatching { localAiEngine.get().unload() } }
        }
    }
}
