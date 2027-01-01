package com.lwwzh.edgemind.ui.models

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.lwwzh.edgemind.core.data.AppSettings
import com.lwwzh.edgemind.core.inference.AudioEngineState
import com.lwwzh.edgemind.core.inference.EngineState
import com.lwwzh.edgemind.core.models.AudioCatalogModel
import com.lwwzh.edgemind.core.models.AudioTask
import com.lwwzh.edgemind.core.models.CatalogModel
import com.lwwzh.edgemind.core.models.DownloadState
import com.lwwzh.edgemind.core.models.LocalAudioModel
import com.lwwzh.edgemind.core.models.LocalModel
import com.lwwzh.edgemind.core.models.ModelRepository
import com.lwwzh.edgemind.di.AppContainer
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class ModelsViewModel(private val container: AppContainer) : ViewModel() {

    val localModels: StateFlow<List<LocalModel>> = container.modelRepository.localModels
    val localAudioModels: StateFlow<List<LocalAudioModel>> = container.modelRepository.localAudioModels
    val downloads: StateFlow<Map<String, DownloadState>> = container.modelRepository.downloads
    val engineState: StateFlow<EngineState> = container.llmEngine.state
    val audioEngineState: StateFlow<AudioEngineState> = container.audioEngine.state

    val audioCatalog: List<AudioCatalogModel> = ModelRepository.AUDIO_CATALOG

    val settings: StateFlow<AppSettings> = container.settingsRepository.settings
        .stateIn(viewModelScope, SharingStarted.Eagerly, AppSettings())

    private val _errorMessage = MutableStateFlow<String?>(null)
    val errorMessage: StateFlow<String?> = _errorMessage

    private val _importing = MutableStateFlow(false)
    val importing: StateFlow<Boolean> = _importing

    val catalog: List<CatalogModel> = ModelRepository.CATALOG

    init {
        container.modelRepository.refreshLocalModels()
        container.modelRepository.refreshAudioModels()
    }

    fun download(model: CatalogModel) = container.modelRepository.download(model)

    fun cancelDownload(modelId: String) = container.modelRepository.cancelDownload(modelId)

    fun isDownloaded(model: CatalogModel): Boolean = container.modelRepository.isDownloaded(model)

    fun downloadProjector(model: CatalogModel) = container.modelRepository.downloadProjector(model)

    fun cancelProjector(model: CatalogModel) =
        container.modelRepository.cancelDownload(container.modelRepository.projectorKey(model.id))

    fun isProjectorDownloaded(model: CatalogModel): Boolean =
        container.modelRepository.isProjectorDownloaded(model)

    fun projectorKey(catalogId: String): String =
        container.modelRepository.projectorKey(catalogId)

    fun loadModel(model: LocalModel) {
        viewModelScope.launch {
            try {
                val current = settings.value
                // Coordinator unloads any resident audio model first (memory policy).
                container.loadLlmModel(model.path, current.contextSize, current.threadCount)
                container.settingsRepository.update { it.copy(activeModelPath = model.path) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                _errorMessage.value = e.message ?: "Could not load the model"
            }
        }
    }

    fun unloadModel() {
        viewModelScope.launch {
            container.llmEngine.unloadModel()
            container.settingsRepository.update { it.copy(activeModelPath = null) }
        }
    }

    fun deleteModel(model: LocalModel) {
        val loaded = engineState.value as? EngineState.Loaded
        viewModelScope.launch {
            if (loaded?.modelPath == model.path) {
                container.llmEngine.unloadModel()
                container.settingsRepository.update { it.copy(activeModelPath = null) }
            }
            container.modelRepository.deleteProjectorFor(model)
            container.modelRepository.deleteLocalModel(model)
        }
    }

    fun importFromUri(uri: Uri) {
        if (_importing.value) return
        viewModelScope.launch {
            _importing.value = true
            try {
                val file = container.modelRepository.importFromUri(uri)
                if (!file.name.endsWith(".gguf", ignoreCase = true)) {
                    _errorMessage.value = "That file does not look like a GGUF model (.gguf expected)."
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                _errorMessage.value = e.message ?: "Import failed"
            } finally {
                _importing.value = false
            }
        }
    }

    fun downloadAudio(catalog: AudioCatalogModel) =
        container.modelRepository.downloadAudioPackage(catalog)

    fun cancelAudioDownload(catalogId: String) = container.modelRepository.cancelDownload(catalogId)

    fun isAudioDownloaded(catalog: AudioCatalogModel): Boolean =
        container.modelRepository.isAudioDownloaded(catalog)

    fun loadAudioModel(model: LocalAudioModel) {
        viewModelScope.launch {
            try {
                val current = settings.value
                // Coordinator unloads any resident LLM first (memory policy).
                container.loadAudioModel(model.path, model.family, current.threadCount)
                container.settingsRepository.update { settings ->
                    when (model.task) {
                        AudioTask.ASR -> settings.copy(activeAsrModelPath = model.path)
                        AudioTask.TTS -> settings.copy(activeTtsModelPath = model.path)
                        null -> settings
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                _errorMessage.value = e.message ?: "Could not load the speech model"
            }
        }
    }

    fun unloadAudioModel(model: LocalAudioModel) {
        viewModelScope.launch {
            container.audioEngine.unloadModel()
            container.settingsRepository.update { settings ->
                when (model.task) {
                    AudioTask.ASR ->
                        if (settings.activeAsrModelPath == model.path)
                            settings.copy(activeAsrModelPath = null) else settings
                    AudioTask.TTS ->
                        if (settings.activeTtsModelPath == model.path)
                            settings.copy(activeTtsModelPath = null) else settings
                    null -> settings
                }
            }
        }
    }

    fun deleteAudioModel(model: LocalAudioModel) {
        val loaded = audioEngineState.value as? AudioEngineState.Loaded
        viewModelScope.launch {
            if (loaded?.modelPath == model.path) {
                container.audioEngine.unloadModel()
                container.settingsRepository.update { settings ->
                    var next = settings
                    if (settings.activeAsrModelPath == model.path) next = next.copy(activeAsrModelPath = null)
                    if (settings.activeTtsModelPath == model.path) next = next.copy(activeTtsModelPath = null)
                    next
                }
            }
            container.modelRepository.deleteAudioModel(model)
        }
    }

    fun consumeError() {
        _errorMessage.value = null
    }
}
