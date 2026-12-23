package app.margin.app.coach

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.margin.app.di.IoDispatcher
import app.margin.app.today.TodayUiState
import app.margin.core.data.repo.DayRepository
import app.margin.core.domain.coach.CoachContextBuilder
import app.margin.core.domain.journal.JournalCorrelations
import dagger.hilt.android.lifecycle.HiltViewModel
import java.util.concurrent.atomic.AtomicLong
import javax.inject.Inject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class CoachChatMessage(
    val id: Long,
    val isUser: Boolean,
    val text: String,
    val isStreaming: Boolean = false,
)

data class CoachUiState(
    val messages: List<CoachChatMessage> = emptyList(),
    val inputText: String = "",
    val isGenerating: Boolean = false,
    val runtimeState: LocalAiRuntimeState = LocalAiRuntimeState.Idle,
    val modelName: String? = null,
    val errorMessage: String? = null,
)

@HiltViewModel
class CoachViewModel
    @Inject
    constructor(
        private val dayRepository: DayRepository,
        private val modelStore: LocalAiModelStore,
        private val engine: LocalAiEngine,
        @param:IoDispatcher private val ioDispatcher: CoroutineDispatcher,
    ) : ViewModel() {
        private val _state = MutableStateFlow(CoachUiState())
        val state: StateFlow<CoachUiState> = _state.asStateFlow()
        private val idCounter = AtomicLong(1L)
        private var generationJob: Job? = null

        init {
            viewModelScope.launch {
                modelStore.settings.collect { settings ->
                    _state.update { it.copy(modelName = settings.modelName) }
                }
            }
            viewModelScope.launch {
                engine.runtimeState.collect { runtime ->
                    _state.update { it.copy(runtimeState = runtime) }
                }
            }
        }

        fun onInputChanged(value: String) {
            _state.update { it.copy(inputText = value.take(MAX_INPUT_LENGTH)) }
        }

        fun sendPrompt(
            prompt: String,
            todayState: TodayUiState,
        ) {
            val trimmed = prompt.trim()
            if (trimmed.isEmpty() || _state.value.isGenerating) return
            val modelPath = modelStore.settings.value.modelPath
            if (modelPath.isNullOrBlank()) {
                _state.update { it.copy(errorMessage = "No local model imported.") }
                return
            }

            val userMsg = CoachChatMessage(id = idCounter.getAndIncrement(), isUser = true, text = trimmed)
            val assistantId = idCounter.getAndIncrement()
            val assistantPlaceholder = CoachChatMessage(id = assistantId, isUser = false, text = "", isStreaming = true)

            _state.update {
                it.copy(
                    messages = it.messages + userMsg + assistantPlaceholder,
                    inputText = "",
                    isGenerating = true,
                    errorMessage = null,
                )
            }

            generationJob =
                viewModelScope.launch(ioDispatcher) {
                    try {
                        val systemInstruction = buildSystemPrompt(todayState)
                        val accumulator = StringBuilder()
                        engine.streamReply(modelPath, systemInstruction, trimmed).collect { chunk ->
                            accumulator.append(chunk)
                            updateAssistantMessage(assistantId, accumulator.toString(), streaming = true)
                        }
                        updateAssistantMessage(assistantId, accumulator.toString().trim(), streaming = false)
                    } catch (cancelled: CancellationException) {
                        markStreamStopped(assistantId)
                        throw cancelled
                    } catch (failure: Throwable) {
                        removeEmptyAssistantOrMarkError(assistantId, failure.message ?: "Local inference failed.")
                    } finally {
                        _state.update { it.copy(isGenerating = false) }
                    }
                }
        }

        fun stopGeneration() {
            generationJob?.cancel()
            generationJob = null
        }

        fun clearChat() {
            stopGeneration()
            _state.update { it.copy(messages = emptyList(), isGenerating = false, errorMessage = null) }
        }

        private suspend fun buildSystemPrompt(todayState: TodayUiState): String {
            val epochDay = todayState.stateDateEpochDay ?: todayState.selectedEpochDay
            val journal = if (epochDay > 0L) dayRepository.journal(epochDay) else null
            val correlations =
                if (epochDay > 0L) {
                    val from = epochDay - CORRELATION_LOOKBACK_DAYS
                    val days = dayRepository.daysSummaryBetween(from, epochDay)
                    val journals = dayRepository.journalsBetween(from, epochDay).associateBy { it.calendarDate.epochDay }
                    JournalCorrelations.compute(days.map { it to journals[it.calendarDate.epochDay] }).correlations
                } else {
                    emptyList()
                }
            val input = CoachContextMapper.fromTodayState(todayState, journal, correlations)
            return CoachContextBuilder.buildSystemInstruction(input)
        }

        private fun updateAssistantMessage(
            assistantId: Long,
            text: String,
            streaming: Boolean,
        ) {
            _state.update { current ->
                current.copy(
                    messages =
                        current.messages.map { msg ->
                            if (msg.id == assistantId) msg.copy(text = text, isStreaming = streaming) else msg
                        },
                )
            }
        }

        private fun markStreamStopped(assistantId: Long) {
            _state.update { current ->
                current.copy(
                    messages =
                        current.messages.mapNotNull { msg ->
                            when {
                                msg.id != assistantId -> msg
                                msg.text.isBlank() -> null
                                else -> msg.copy(isStreaming = false)
                            }
                        },
                )
            }
        }

        private fun removeEmptyAssistantOrMarkError(
            assistantId: Long,
            message: String,
        ) {
            markStreamStopped(assistantId)
            _state.update { it.copy(errorMessage = message) }
        }

        companion object {
            private const val MAX_INPUT_LENGTH = 500
            private const val CORRELATION_LOOKBACK_DAYS = 90L
        }
    }
