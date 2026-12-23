package app.margin.app.settings

import java.time.LocalDate

interface SettingsEvents {
    fun onKeyInputChanged(value: String)

    fun onKeyFieldVisibility(visible: Boolean)

    fun onSaveKey()

    fun onRequestConfirmAction(action: ConfirmAction)

    fun onConfirmAction()

    fun onCancelConfirm()

    fun onExpiryPicked(date: LocalDate)

    fun onSyncNow()

    fun onLoadHistory()

    fun onSchedulePeriodicSync()

    fun onToggleMorningRecoveryNotifications(enabled: Boolean) = Unit

    fun onToggleBedtimeReminderNotifications(enabled: Boolean) = Unit

    fun onToggleLocalAi(enabled: Boolean) = Unit

    fun onImportLocalAiModel(uri: android.net.Uri) = Unit

    fun onDeleteLocalAiModel() = Unit
}
