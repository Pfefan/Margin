package app.margin.app.coach

import app.margin.app.today.TodayUiState
import app.margin.core.data.repo.DayRepository
import app.margin.core.domain.model.DayMetrics
import app.margin.core.domain.model.JournalDay
import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test

@OptIn(ExperimentalCoroutinesApi::class)
class CoachViewModelTest {
    private val testDispatcher = StandardTestDispatcher()

    @BeforeEach
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
    }

    @AfterEach
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun `streams tokens from LocalAiEngine into assistant bubble`() =
        runTest(testDispatcher) {
            val store =
                InMemoryLocalAiModelStore(
                    LocalAiSettings(
                        enabled = true,
                        modelName = "gemma-3n-E2B.litertlm",
                        modelPath = "/tmp/gemma.litertlm",
                        modelSizeBytes = 1_500_000_000L,
                    ),
                )
            val engine = FakeLocalAiEngine(chunks = listOf("Your ", "recovery ", "is 78%."))
            val vm = CoachViewModel(EmptyDayRepository, store, engine, testDispatcher)
            advanceUntilIdle()

            vm.sendPrompt("Why is my recovery 78%?", TodayUiState(recovery = 78))
            advanceUntilIdle()

            val state = vm.state.value
            assertThat(state.isGenerating).isFalse()
            assertThat(state.errorMessage).isNull()
            assertThat(state.messages).hasSize(2)
            assertThat(state.messages[0].isUser).isTrue()
            assertThat(state.messages[1].isUser).isFalse()
            assertThat(state.messages[1].text).isEqualTo("Your recovery is 78%.")
            assertThat(state.messages[1].isStreaming).isFalse()
            assertThat(engine.lastSystemInstruction).contains("Recovery: 78% (Green)")
        }

    @Test
    fun `reports error cleanly when no model is imported`() =
        runTest(testDispatcher) {
            val vm = CoachViewModel(EmptyDayRepository, InMemoryLocalAiModelStore(), NoOpLocalAiEngine, testDispatcher)
            advanceUntilIdle()

            vm.sendPrompt("Hello", TodayUiState())
            advanceUntilIdle()

            assertThat(vm.state.value.messages).isEmpty()
            assertThat(vm.state.value.errorMessage).isNotNull()
        }

    private class FakeLocalAiEngine(
        private val chunks: List<String>,
    ) : LocalAiEngine {
        var lastSystemInstruction: String = ""
        override val runtimeState: StateFlow<LocalAiRuntimeState> =
            MutableStateFlow(LocalAiRuntimeState.Ready("GPU"))

        override fun streamReply(
            modelPath: String,
            systemInstruction: String,
            userMessage: String,
        ): Flow<String> {
            lastSystemInstruction = systemInstruction
            return flow { chunks.forEach { emit(it) } }
        }

        override suspend fun unload() = Unit
    }

    private object EmptyDayRepository : DayRepository {
        override fun observeDay(dateEpochDay: Long): Flow<DayMetrics?> = flowOf(null)

        override suspend fun day(dateEpochDay: Long): DayMetrics? = null

        override suspend fun daysBetween(
            fromEpochDay: Long,
            toEpochDay: Long,
        ): List<DayMetrics> = emptyList()

        override fun observeJournal(dateEpochDay: Long): Flow<JournalDay?> = flowOf(null)

        override fun observeJournalsBetween(
            fromEpochDay: Long,
            toEpochDay: Long,
        ): Flow<List<JournalDay>> = flowOf(emptyList())

        override suspend fun journal(dateEpochDay: Long): JournalDay? = null

        override suspend fun journalsBetween(
            fromEpochDay: Long,
            toEpochDay: Long,
        ): List<JournalDay> = emptyList()

        override suspend fun upsertJournal(entry: JournalDay) = Unit
    }
}
