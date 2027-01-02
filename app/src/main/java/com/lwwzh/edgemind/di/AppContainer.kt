package com.lwwzh.edgemind.di

import android.content.Context
import androidx.annotation.StringRes
import com.lwwzh.edgemind.R
import com.lwwzh.edgemind.core.localizedForAppLocales
import com.lwwzh.edgemind.core.data.AttachmentRepository
import com.lwwzh.edgemind.core.data.ChatRepository
import com.lwwzh.edgemind.core.data.SettingsRepository
import com.lwwzh.edgemind.core.inference.AudioEngine
import com.lwwzh.edgemind.core.inference.AudioEngineState
import com.lwwzh.edgemind.core.inference.EngineState
import com.lwwzh.edgemind.core.inference.JniAudioEngine
import com.lwwzh.edgemind.core.inference.JniLlamaEngine
import com.lwwzh.edgemind.core.inference.JniSdEngine
import com.lwwzh.edgemind.core.inference.LlmEngine
import com.lwwzh.edgemind.core.inference.SdEngine
import com.lwwzh.edgemind.core.inference.SdEngineState
import com.lwwzh.edgemind.core.inference.SdModelSpec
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
 * Memory policy: at most one heavy native engine (LLM, audio or image) stays
 * resident at a time. Loading through [loadLlmModel]/[loadAudioModel]/
 * [loadSdModel] unloads the others first (without clearing their persisted
 * active paths, so they can be reloaded on demand) instead of risking an
 * OOM kill mid-range phones.
 */
class AppContainer(context: Context) {

    val appContext: Context = context.applicationContext

    /**
     * [appContext] wrapped with the platform per-app locales (issue #7): the
     * main-thread-refreshed snapshot from core/LocalizedContext. ViewModel /
     * container string lookups must go through here so background threads
     * never read the AppCompat delegate directly.
     */
    val localizedContext: Context
        get() = appContext.localizedForAppLocales

    fun localizedString(@StringRes id: Int, vararg args: Any?): String =
        localizedContext.getString(id, *args)

    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    val settingsRepository: SettingsRepository = SettingsRepository(context)
    val chatRepository: ChatRepository = ChatRepository(context)
    val attachmentRepository: AttachmentRepository = AttachmentRepository(context)
    val modelRepository: ModelRepository = ModelRepository(context)
    val llmEngine: LlmEngine = JniLlamaEngine(context)
    val audioEngine: AudioEngine = JniAudioEngine(context)
    val sdEngine: SdEngine = JniSdEngine(context)

    init {
        appScope.launch {
            chatRepository.load()
            modelRepository.refreshLocalModels()
            modelRepository.refreshAudioModels()
            modelRepository.refreshSdModels()
        }
    }

    /** Loads an LLM, unloading any resident audio/image model first. */
    suspend fun loadLlmModel(modelPath: String, contextSize: Int, threadCount: Int) {
        if (audioEngine.state.value is AudioEngineState.Loaded ||
            audioEngine.state.value is AudioEngineState.Loading
        ) {
            audioEngine.unloadModel() // persisted active audio path is kept on purpose
        }
        unloadSdIfResident()
        llmEngine.loadModel(
            modelPath,
            contextSize,
            threadCount,
            projectorPath = modelRepository.projectorForPath(modelPath)?.absolutePath,
        )
    }

    /** Loads an audio model, unloading any resident LLM/image model first. */
    suspend fun loadAudioModel(modelPath: String, familyHint: String?, threadCount: Int) {
        if (llmEngine.state.value is EngineState.Loaded ||
            llmEngine.state.value is EngineState.Loading
        ) {
            llmEngine.unloadModel() // persisted activeModelPath is kept on purpose
        }
        unloadSdIfResident()
        audioEngine.loadModel(modelPath, familyHint, threadCount)
    }

    /** Loads an image model package, unloading any resident LLM/audio model first. */
    suspend fun loadSdModel(spec: SdModelSpec, threadCount: Int) {
        if (llmEngine.state.value is EngineState.Loaded ||
            llmEngine.state.value is EngineState.Loading
        ) {
            llmEngine.unloadModel() // persisted activeModelPath is kept on purpose
        }
        if (audioEngine.state.value is AudioEngineState.Loaded ||
            audioEngine.state.value is AudioEngineState.Loading
        ) {
            audioEngine.unloadModel() // persisted active audio paths are kept on purpose
        }
        sdEngine.loadModel(spec, threadCount)
    }

    /**
     * Ensures the image package at [spec] primary path is resident, loading
     * it (and unloading the other engines) when needed. No-op when loaded.
     */
    suspend fun ensureSdModelLoaded(spec: SdModelSpec, threadCount: Int) {
        val loaded = sdEngine.state.value as? SdEngineState.Loaded
        if (loaded != null && loaded.modelPath == spec.primaryPath) return
        val primary = spec.primaryPath
        require(primary != null && File(primary).isFile) { localizedString(R.string.error_image_model_file_missing) }
        loadSdModel(spec, threadCount)
    }

    private suspend fun unloadSdIfResident() {
        val state = sdEngine.state.value
        if (state is SdEngineState.Loaded || state is SdEngineState.Loading) {
            sdEngine.unloadModel() // persisted activeSdModelPath is kept on purpose
        }
    }

    /**
     * Ensures the audio model at [modelPath] is the resident one, loading it
     * (and unloading the LLM) when needed. No-op when it is already loaded.
     */
    suspend fun ensureAudioModelLoaded(modelPath: String, familyHint: String?, threadCount: Int) {
        val loaded = audioEngine.state.value as? AudioEngineState.Loaded
        if (loaded != null && loaded.modelPath == modelPath) return
        require(File(modelPath).isFile) { localizedString(R.string.error_speech_model_file_missing, modelPath) }
        loadAudioModel(modelPath, familyHint, threadCount)
    }
}
