package com.lwwzh.edgemind.di

import android.content.Context
import com.lwwzh.edgemind.core.data.AttachmentRepository
import com.lwwzh.edgemind.core.data.ChatRepository
import com.lwwzh.edgemind.core.data.SettingsRepository
import com.lwwzh.edgemind.core.inference.AudioEngine
import com.lwwzh.edgemind.core.inference.AudioEngineState
import com.lwwzh.edgemind.core.inference.EngineState
import com.lwwzh.edgemind.core.inference.JniAudioEngine
import com.lwwzh.edgemind.core.inference.JniLlamaEngine
import com.lwwzh.edgemind.core.inference.LlmEngine
import com.lwwzh.edgemind.core.models.ModelRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import java.io.File

/**
 * Manual dependency container, created once at application scope.
 * The engines live here so loaded models survive navigation and rotation.
 *
 * Memory policy: at most one heavy native engine (LLM or audio) stays resident
 * at a time. Loading through [loadLlmModel]/[loadAudioModel] unloads the other
 * engine first (without clearing its persisted active path, so it can be
 * reloaded on demand) instead of risking an OOM kill mid-range phones.
 */
class AppContainer(context: Context) {

    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    val settingsRepository: SettingsRepository = SettingsRepository(context)
    val chatRepository: ChatRepository = ChatRepository(context)
    val attachmentRepository: AttachmentRepository = AttachmentRepository(context)
    val modelRepository: ModelRepository = ModelRepository(context)
    val llmEngine: LlmEngine = JniLlamaEngine(context)
    val audioEngine: AudioEngine = JniAudioEngine(context)

    init {
        appScope.launch {
            chatRepository.load()
            modelRepository.refreshLocalModels()
            modelRepository.refreshAudioModels()
        }
    }

    /** Loads an LLM, unloading any resident audio model first. */
    suspend fun loadLlmModel(modelPath: String, contextSize: Int, threadCount: Int) {
        if (audioEngine.state.value is AudioEngineState.Loaded ||
            audioEngine.state.value is AudioEngineState.Loading
        ) {
            audioEngine.unloadModel() // persisted active audio path is kept on purpose
        }
        llmEngine.loadModel(
            modelPath,
            contextSize,
            threadCount,
            projectorPath = modelRepository.projectorForPath(modelPath)?.absolutePath,
        )
    }

    /** Loads an audio model, unloading any resident LLM first. */
    suspend fun loadAudioModel(modelPath: String, familyHint: String?, threadCount: Int) {
        if (llmEngine.state.value is EngineState.Loaded ||
            llmEngine.state.value is EngineState.Loading
        ) {
            llmEngine.unloadModel() // persisted activeModelPath is kept on purpose
        }
        audioEngine.loadModel(modelPath, familyHint, threadCount)
    }

    /**
     * Ensures the audio model at [modelPath] is the resident one, loading it
     * (and unloading the LLM) when needed. No-op when it is already loaded.
     */
    suspend fun ensureAudioModelLoaded(modelPath: String, familyHint: String?, threadCount: Int) {
        val loaded = audioEngine.state.value as? AudioEngineState.Loaded
        if (loaded != null && loaded.modelPath == modelPath) return
        require(File(modelPath).isFile) { "Speech model file is missing: $modelPath" }
        loadAudioModel(modelPath, familyHint, threadCount)
    }
}
