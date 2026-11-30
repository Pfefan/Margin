package app.margin.app.settings

import app.margin.core.data.db.DatabaseState
import app.margin.core.data.repo.ConnectionStateRepository
import app.margin.core.data.repo.DatabaseStateRepository
import app.margin.core.data.repo.KeyRepository
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

internal class ConfirmActionHandler(
    private val state: MutableStateFlow<SettingsUiState>,
    private val keyRepository: KeyRepository,
    private val connectionState: ConnectionStateRepository,
    private val databaseStateRepository: DatabaseStateRepository,
    private val ioDispatcher: CoroutineDispatcher,
    private val onReplaceKey: () -> Unit,
    private val scope: CoroutineScope,
) {
    fun request(action: ConfirmAction) {
        state.update { it.copy(confirmAction = action) }
    }

    fun confirm() {
        when (state.value.confirmAction) {
            ConfirmAction.NONE -> {
                Unit
            }

            ConfirmAction.DELETE_KEY -> {
                applyDeleteKey()
            }

            ConfirmAction.REPLACE_KEY -> {
                state.update { it.copy(confirmAction = ConfirmAction.NONE) }
                onReplaceKey()
            }

            ConfirmAction.RESET_DATA -> {
                applyResetData()
            }
        }
    }

    fun cancel() {
        state.update { it.copy(confirmAction = ConfirmAction.NONE) }
    }

    private fun applyDeleteKey() {
        state.update { it.copy(confirmAction = ConfirmAction.NONE) }
        scope.launch(ioDispatcher) {
            keyRepository.deleteApiKey()
            connectionState.clearConnectionOutcome()
            state.update {
                it.copy(
                    keyDisplayState = KeyDisplayState.NOT_SET,
                    expiryDate = null,
                    expiryDaysRemaining = null,
                    expiryBanner = ExpiryBanner.NONE,
                    connectionOutcome = null,
                    connectionMillis = null,
                )
            }
        }
    }

    private fun applyResetData() {
        state.update { it.copy(confirmAction = ConfirmAction.NONE) }
        scope.launch(ioDispatcher) {
            databaseStateRepository.reset()
            state.update {
                it.copy(
                    databaseState = DatabaseState.READY,
                    daysStored = 0,
                    storedRangeFirst = null,
                    storedRangeLast = null,
                    lastSyncMillis = null,
                    lastSyncResult = null,
                )
            }
        }
    }
}
