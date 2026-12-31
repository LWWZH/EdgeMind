package com.lwwzh.edgemind.ui.models

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.lwwzh.edgemind.core.data.AppSettings
import com.lwwzh.edgemind.core.inference.EngineState
import com.lwwzh.edgemind.core.models.CatalogModel
import com.lwwzh.edgemind.core.models.DownloadState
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
    val downloads: StateFlow<Map<String, DownloadState>> = container.modelRepository.downloads
    val engineState: StateFlow<EngineState> = container.llmEngine.state

    val settings: StateFlow<AppSettings> = container.settingsRepository.settings
        .stateIn(viewModelScope, SharingStarted.Eagerly, AppSettings())

    private val _errorMessage = MutableStateFlow<String?>(null)
    val errorMessage: StateFlow<String?> = _errorMessage

    private val _importing = MutableStateFlow(false)
    val importing: StateFlow<Boolean> = _importing

    val catalog: List<CatalogModel> = ModelRepository.CATALOG

    init {
        container.modelRepository.refreshLocalModels()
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
                container.llmEngine.loadModel(
                    model.path,
                    current.contextSize,
                    current.threadCount,
                    projectorPath = container.modelRepository.projectorForPath(model.path)?.absolutePath,
                )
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

    fun consumeError() {
        _errorMessage.value = null
    }
}
