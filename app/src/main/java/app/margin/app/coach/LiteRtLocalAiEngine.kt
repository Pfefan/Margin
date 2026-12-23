package app.margin.app.coach

import android.content.Context
import app.margin.app.di.IoDispatcher
import com.google.ai.edge.litertlm.Backend
import com.google.ai.edge.litertlm.Content
import com.google.ai.edge.litertlm.Contents
import com.google.ai.edge.litertlm.ConversationConfig
import com.google.ai.edge.litertlm.Engine
import com.google.ai.edge.litertlm.EngineConfig
import com.google.ai.edge.litertlm.SamplerConfig
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

@Singleton
internal class LiteRtLocalAiEngine
    @Inject
    constructor(
        @param:ApplicationContext private val context: Context,
        @param:IoDispatcher private val ioDispatcher: CoroutineDispatcher,
    ) : LocalAiEngine {
        private val mutex = Mutex()
        private val _runtimeState = MutableStateFlow<LocalAiRuntimeState>(LocalAiRuntimeState.Idle)
        override val runtimeState: StateFlow<LocalAiRuntimeState> = _runtimeState.asStateFlow()

        private var loadedEngine: Engine? = null
        private var loadedPath: String? = null
        private var loadedBackendName: String? = null

        override fun streamReply(
            modelPath: String,
            systemInstruction: String,
            userMessage: String,
        ): Flow<String> =
            flow {
                mutex.withLock {
                    val engine = ensureEngineLocked(modelPath)
                    val config =
                        ConversationConfig(
                            systemInstruction = Contents.of(systemInstruction),
                            samplerConfig =
                                SamplerConfig(
                                    topK = SAMPLER_TOP_K,
                                    topP = SAMPLER_TOP_P,
                                    temperature = SAMPLER_TEMPERATURE,
                                ),
                        )
                    engine.createConversation(config).use { conversation ->
                        conversation
                            .sendMessageAsync(text = userMessage, maxOutputToken = MAX_OUTPUT_TOKENS)
                            .collect { message ->
                                val chunk =
                                    message.contents.contents
                                        .filterIsInstance<Content.Text>()
                                        .joinToString("") { it.text }
                                if (chunk.isNotEmpty()) emit(chunk)
                            }
                    }
                }
            }.flowOn(ioDispatcher)

        override suspend fun unload() {
            withContext(ioDispatcher) {
                mutex.withLock {
                    closeLoadedLocked()
                    _runtimeState.value = LocalAiRuntimeState.Idle
                }
            }
        }

        private fun ensureEngineLocked(modelPath: String): Engine {
            val existing = loadedEngine
            if (existing != null && loadedPath == modelPath && existing.isInitialized()) {
                return existing
            }
            closeLoadedLocked()
            val modelFile = File(modelPath)
            require(modelFile.exists() && modelFile.length() > 0L) {
                "Model file not found or empty."
            }
            _runtimeState.value = LocalAiRuntimeState.Loading
            val cacheDir = File(context.cacheDir, CACHE_DIR_NAME).apply { mkdirs() }
            val (engine, backendName) = initializeWithFallback(modelFile.absolutePath, cacheDir.absolutePath)
            loadedEngine = engine
            loadedPath = modelPath
            loadedBackendName = backendName
            _runtimeState.value = LocalAiRuntimeState.Ready(backendName)
            return engine
        }

        private fun initializeWithFallback(
            modelPath: String,
            cacheDir: String,
        ): Pair<Engine, String> {
            val gpuAttempt =
                runCatching {
                    val engine =
                        Engine(
                            EngineConfig(
                                modelPath = modelPath,
                                backend = Backend.GPU(),
                                maxNumTokens = MAX_CONTEXT_TOKENS,
                                cacheDir = cacheDir,
                            ),
                        )
                    engine.initialize()
                    engine to BACKEND_GPU
                }
            if (gpuAttempt.isSuccess) return gpuAttempt.getOrThrow()

            val cpuAttempt =
                runCatching {
                    val engine =
                        Engine(
                            EngineConfig(
                                modelPath = modelPath,
                                backend = Backend.CPU(),
                                maxNumTokens = MAX_CONTEXT_TOKENS,
                                cacheDir = cacheDir,
                            ),
                        )
                    engine.initialize()
                    engine to BACKEND_CPU
                }
            return cpuAttempt.getOrElse { error ->
                val message = error.message ?: "Failed to initialize local model"
                _runtimeState.value = LocalAiRuntimeState.Error(message)
                throw error
            }
        }

        private fun closeLoadedLocked() {
            runCatching { loadedEngine?.close() }
            loadedEngine = null
            loadedPath = null
            loadedBackendName = null
        }

        companion object {
            private const val CACHE_DIR_NAME = "litertlm_cache"
            private const val BACKEND_GPU = "GPU"
            private const val BACKEND_CPU = "CPU"
            private const val MAX_CONTEXT_TOKENS = 2048
            private const val MAX_OUTPUT_TOKENS = 384
            private const val SAMPLER_TOP_K = 40
            private const val SAMPLER_TOP_P = 0.92
            private const val SAMPLER_TEMPERATURE = 0.4
        }
    }
