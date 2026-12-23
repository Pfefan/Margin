package app.margin.app.coach

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import androidx.core.content.edit
import app.margin.app.di.IoDispatcher
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext

data class LocalAiSettings(
    val enabled: Boolean = false,
    val modelName: String? = null,
    val modelPath: String? = null,
    val modelSizeBytes: Long = 0L,
) {
    val hasModel: Boolean get() = !modelPath.isNullOrBlank() && modelSizeBytes > 0L
    val isReadyForUse: Boolean get() = enabled && hasModel
}

interface LocalAiModelStore {
    val settings: StateFlow<LocalAiSettings>

    fun setEnabled(enabled: Boolean)

    suspend fun importModel(uri: Uri): Result<LocalAiSettings>

    suspend fun deleteModel()
}

class InMemoryLocalAiModelStore(
    initial: LocalAiSettings = LocalAiSettings(),
) : LocalAiModelStore {
    private val _settings = MutableStateFlow(initial)
    override val settings: StateFlow<LocalAiSettings> = _settings.asStateFlow()

    override fun setEnabled(enabled: Boolean) {
        _settings.value = _settings.value.copy(enabled = enabled)
    }

    override suspend fun importModel(uri: Uri): Result<LocalAiSettings> = Result.success(_settings.value)

    override suspend fun deleteModel() {
        _settings.value = _settings.value.copy(modelName = null, modelPath = null, modelSizeBytes = 0L)
    }
}

@Singleton
internal class SharedPrefsLocalAiModelStore
    @Inject
    constructor(
        @param:ApplicationContext private val context: Context,
        @param:IoDispatcher private val ioDispatcher: CoroutineDispatcher,
        private val engine: LocalAiEngine,
    ) : LocalAiModelStore {
        private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        private val _settings = MutableStateFlow(loadInitial())
        override val settings: StateFlow<LocalAiSettings> = _settings.asStateFlow()

        override fun setEnabled(enabled: Boolean) {
            prefs.edit { putBoolean(KEY_ENABLED, enabled) }
            _settings.value = _settings.value.copy(enabled = enabled)
        }

        override suspend fun importModel(uri: Uri): Result<LocalAiSettings> =
            withContext(ioDispatcher) {
                runCatching {
                    engine.unload()
                    val displayName = resolveDisplayName(uri) ?: DEFAULT_MODEL_NAME
                    val safeName = sanitizeFileName(displayName)
                    val modelsDir = File(context.filesDir, MODELS_DIR).apply { mkdirs() }
                    val tempFile = File(modelsDir, "$safeName.tmp")
                    val targetFile = File(modelsDir, safeName)

                    copyStream(uri, tempFile)
                    val size = tempFile.length()
                    require(size > 0L) { "Selected model file is empty." }

                    modelsDir.listFiles()?.filter { it != tempFile }?.forEach { it.delete() }
                    if (!tempFile.renameTo(targetFile)) {
                        tempFile.copyTo(targetFile, overwrite = true)
                        tempFile.delete()
                    }
                    val updated =
                        LocalAiSettings(
                            enabled = true,
                            modelName = displayName,
                            modelPath = targetFile.absolutePath,
                            modelSizeBytes = targetFile.length(),
                        )
                    persist(updated)
                    _settings.value = updated
                    updated
                }
            }

        override suspend fun deleteModel() {
            withContext(ioDispatcher) {
                engine.unload()
                File(context.filesDir, MODELS_DIR).deleteRecursively()
                val updated = _settings.value.copy(modelName = null, modelPath = null, modelSizeBytes = 0L)
                persist(updated)
                _settings.value = updated
            }
        }

        private fun loadInitial(): LocalAiSettings {
            val enabled = prefs.getBoolean(KEY_ENABLED, false)
            val path = prefs.getString(KEY_MODEL_PATH, null)
            val file = path?.let { File(it) }?.takeIf { it.exists() && it.length() > 0L }
            return if (file != null) {
                LocalAiSettings(
                    enabled = enabled,
                    modelName = prefs.getString(KEY_MODEL_NAME, file.name),
                    modelPath = file.absolutePath,
                    modelSizeBytes = file.length(),
                )
            } else {
                LocalAiSettings(enabled = enabled)
            }
        }

        private fun persist(state: LocalAiSettings) {
            prefs.edit {
                putBoolean(KEY_ENABLED, state.enabled)
                if (state.modelName != null) putString(KEY_MODEL_NAME, state.modelName) else remove(KEY_MODEL_NAME)
                if (state.modelPath != null) putString(KEY_MODEL_PATH, state.modelPath) else remove(KEY_MODEL_PATH)
                putLong(KEY_MODEL_SIZE, state.modelSizeBytes)
            }
        }

        private fun copyStream(
            uri: Uri,
            destination: File,
        ) {
            val input =
                checkNotNull(context.contentResolver.openInputStream(uri)) {
                    "Unable to read selected file."
                }
            input.use { src ->
                destination.outputStream().use { dst ->
                    src.copyTo(dst, bufferSize = COPY_BUFFER_BYTES)
                    dst.flush()
                }
            }
        }

        private fun resolveDisplayName(uri: Uri): String? =
            runCatching {
                context.contentResolver
                    .query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
                    ?.use { cursor ->
                        if (cursor.moveToFirst()) cursor.getString(0) else null
                    }
            }.getOrNull()

        private fun sanitizeFileName(raw: String): String = raw.replace(Regex("[^a-zA-Z0-9._-]"), "_").ifBlank { DEFAULT_MODEL_NAME }

        companion object {
            private const val PREFS_NAME = "margin_local_ai"
            private const val MODELS_DIR = "local_ai_models"
            private const val DEFAULT_MODEL_NAME = "model.litertlm"
            private const val KEY_ENABLED = "enabled"
            private const val KEY_MODEL_NAME = "model_name"
            private const val KEY_MODEL_PATH = "model_path"
            private const val KEY_MODEL_SIZE = "model_size"
            private const val COPY_BUFFER_BYTES = 64 * 1024
        }
    }

@Module
@InstallIn(SingletonComponent::class)
internal abstract class LocalAiModule {
    @Binds
    @Singleton
    abstract fun bindLocalAiEngine(impl: LiteRtLocalAiEngine): LocalAiEngine

    @Binds
    @Singleton
    abstract fun bindLocalAiModelStore(impl: SharedPrefsLocalAiModelStore): LocalAiModelStore
}
