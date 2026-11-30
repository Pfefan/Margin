package app.margin.app.settings

import app.margin.core.data.repo.ConnectionStateRepository
import app.margin.core.data.repo.ConnectionTestOutcome
import app.margin.core.data.repo.ConnectionTester
import app.margin.core.data.repo.KeyRepository
import java.time.Clock
import java.time.LocalDate
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

internal class KeySubmitter(
    private val state: MutableStateFlow<SettingsUiState>,
    private val keyRepository: KeyRepository,
    private val connectionTester: ConnectionTester,
    private val connectionState: ConnectionStateRepository,
    private val clock: Clock,
    private val ioDispatcher: CoroutineDispatcher,
    private val scope: CoroutineScope,
) {
    fun submit() {
        val key = state.value.keyInput
        if (key.isBlank()) {
            state.update { it.copy(keyError = SettingsViewModel.ERROR_EMPTY) }
            return
        }
        scope.launch(ioDispatcher) {
            state.update { it.copy(connectionTesting = true) }
            val result = connectionTester.test(key)
            if (result.outcome == ConnectionTestOutcome.CONNECTED) {
                store(key, result.outcome)
            } else {
                reject(result.outcome)
            }
        }
    }

    private suspend fun store(
        key: String,
        outcome: ConnectionTestOutcome,
    ) {
        val expiryEpochDay = state.value.expiryDate?.toEpochDay()
        val expiry = keyRepository.storeApiKey(key, expiryEpochDay)
        val millis = clock.millis()
        connectionState.setConnectionOutcome(outcome, millis)
        state.update {
            it.copy(
                keyDisplayState = KeyDisplayState.STORED,
                keyFieldVisible = false,
                keyInput = "",
                keyError = null,
                connectionTesting = false,
                connectionOutcome = outcome,
                connectionMillis = millis,
                expiryDate = expiry.expiryDate?.let { date -> LocalDate.ofEpochDay(date.epochDay) },
                expiryDaysRemaining = expiry.daysRemaining,
                expiryBanner = SettingsExpiryCalculator.bannerFromState(expiry),
            )
        }
    }

    private suspend fun reject(outcome: ConnectionTestOutcome) {
        val millis = clock.millis()
        connectionState.setConnectionOutcome(outcome, millis)
        state.update {
            it.copy(
                keyInput = "",
                connectionTesting = false,
                connectionOutcome = outcome,
                connectionMillis = millis,
            )
        }
    }
}
