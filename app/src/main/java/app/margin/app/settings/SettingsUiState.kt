package app.margin.app.settings

import app.margin.core.data.db.DatabaseState
import app.margin.core.data.repo.ConnectionTestOutcome
import app.margin.core.data.repo.SyncReport
import java.time.LocalDate

enum class KeyDisplayState {
    NOT_SET,
    STORED,
}

enum class ExpiryBanner {
    NONE,
    WARN,
    SOON,
    EXPIRED,
}

enum class PeriodicSyncState {
    ON,
    OFF,
}

data class SettingsUiState(
    val keyDisplayState: KeyDisplayState = KeyDisplayState.NOT_SET,
    val keyInput: String = "",
    val keyFieldVisible: Boolean = false,
    val keyError: String? = null,
    val expiryDate: LocalDate? = null,
    val expiryDaysRemaining: Long? = null,
    val expiryBanner: ExpiryBanner = ExpiryBanner.NONE,
    val connectionOutcome: ConnectionTestOutcome? = null,
    val connectionMillis: Long? = null,
    val connectionTesting: Boolean = false,
    val lastSyncMillis: Long? = null,
    val lastSyncResult: String? = null,
    val daysStored: Int = 0,
    val storedRangeFirst: LocalDate? = null,
    val storedRangeLast: LocalDate? = null,
    val periodicSync: PeriodicSyncState = PeriodicSyncState.OFF,
    val syncNowRunning: Boolean = false,
    val syncReport: SyncReport = SyncReport.EMPTY,
    val databaseState: DatabaseState = DatabaseState.READY,
    val confirmAction: ConfirmAction = ConfirmAction.NONE,
    val morningRecoveryNotificationsEnabled: Boolean = true,
    val bedtimeReminderNotificationsEnabled: Boolean = true,
    val localAiEnabled: Boolean = false,
    val localAiModelName: String? = null,
    val localAiModelSizeBytes: Long = 0L,
    val localAiImporting: Boolean = false,
    val localAiError: String? = null,
)

enum class ConfirmAction {
    NONE,
    DELETE_KEY,
    REPLACE_KEY,
    RESET_DATA,
}
