package app.margin.app.coach

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.emptyFlow

sealed interface LocalAiRuntimeState {
    data object Idle : LocalAiRuntimeState

    data object Loading : LocalAiRuntimeState

    data class Ready(
        val backendName: String,
    ) : LocalAiRuntimeState

    data class Error(
        val message: String,
    ) : LocalAiRuntimeState
}

/**
 * Runtime-agnostic contract for on-device LLM inference.
 * Isolates ML SDK types to a single implementation class so the engine can be swapped without touching UI or domain.
 */
interface LocalAiEngine {
    val runtimeState: StateFlow<LocalAiRuntimeState>

    fun streamReply(
        modelPath: String,
        systemInstruction: String,
        userMessage: String,
    ): Flow<String>

    suspend fun unload()
}

object NoOpLocalAiEngine : LocalAiEngine {
    override val runtimeState: StateFlow<LocalAiRuntimeState> = MutableStateFlow(LocalAiRuntimeState.Idle)

    override fun streamReply(
        modelPath: String,
        systemInstruction: String,
        userMessage: String,
    ): Flow<String> = emptyFlow()

    override suspend fun unload() = Unit
}
