package com.lwwzh.edgemind.ui.models

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.annotation.StringRes
import com.lwwzh.edgemind.R
import com.lwwzh.edgemind.core.data.AppSettings
import com.lwwzh.edgemind.core.inference.AudioEngineState
import com.lwwzh.edgemind.core.inference.EngineState
import com.lwwzh.edgemind.core.inference.SdEngineState
import com.lwwzh.edgemind.core.inference.SdModelSpec
import com.lwwzh.edgemind.core.models.AudioCatalogModel
import com.lwwzh.edgemind.core.models.AudioTask
import com.lwwzh.edgemind.core.models.CatalogModel
import com.lwwzh.edgemind.core.models.DownloadState
import com.lwwzh.edgemind.core.models.DownloadedSnapshot
import com.lwwzh.edgemind.core.models.LocalAudioModel
import com.lwwzh.edgemind.core.models.LocalModel
import com.lwwzh.edgemind.core.models.LocalSdModel
import com.lwwzh.edgemind.core.models.ModelRepository
import com.lwwzh.edgemind.core.models.SdCatalogModel
import com.lwwzh.edgemind.di.AppContainer
import com.lwwzh.edgemind.ui.ModelsSection
import com.lwwzh.edgemind.ui.formatParamCount
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** One reveal-entry request from the active-downloads bar; [nonce] re-triggers identical taps. */
data class RevealRequest(val entryKey: String, val nonce: Int)

private fun <T> Set<T>.toggle(value: T): Set<T> =
    if (value in this) this - value else this + value

class ModelsViewModel(private val container: AppContainer) : ViewModel() {

    private fun str(@StringRes id: Int, vararg args: Any): String =
        container.localizedString(id, *args)

    val localModels: StateFlow<List<LocalModel>> = container.modelRepository.localModels
    val localAudioModels: StateFlow<List<LocalAudioModel>> = container.modelRepository.localAudioModels
    val localSdModels: StateFlow<List<LocalSdModel>> = container.modelRepository.localSdModels
    val downloads: StateFlow<Map<String, DownloadState>> = container.modelRepository.downloads
    val engineState: StateFlow<EngineState> = container.llmEngine.state
    val audioEngineState: StateFlow<AudioEngineState> = container.audioEngine.state
    val sdEngineState: StateFlow<SdEngineState> = container.sdEngine.state

    val audioCatalog: List<AudioCatalogModel> = ModelRepository.AUDIO_CATALOG
    val sdCatalog: List<SdCatalogModel> = ModelRepository.SD_CATALOG

    val settings: StateFlow<AppSettings> = container.settingsRepository.settings
        .stateIn(viewModelScope, SharingStarted.Eagerly, AppSettings())

    private val _errorMessage = MutableStateFlow<String?>(null)
    val errorMessage: StateFlow<String?> = _errorMessage

    private val _importing = MutableStateFlow(false)
    val importing: StateFlow<Boolean> = _importing

    val catalog: List<CatalogModel> = ModelRepository.CATALOG

    // ---- Unified catalog-entry model + browse state (issue #8) ----
    // Kind/segment/filter state is session-only ViewModel state (survives
    // rotation and overlay close/reopen via the activity-scoped ViewModel);
    // opening, filtering or searching Models never loads/unloads an engine.

    private val _kind = MutableStateFlow(ModelsSection.TEXT)
    val kind: StateFlow<ModelsSection> = _kind

    private val _segment = MutableStateFlow(ModelsSegment.DISCOVER)
    val segment: StateFlow<ModelsSegment> = _segment

    /** Kind from an open request that arrived before [entries] first emitted; segment is derived once they do. */
    private val _pendingOpenKind = MutableStateFlow<ModelsSection?>(null)

    private val _filter = MutableStateFlow(ModelsFilterState())
    val filter: StateFlow<ModelsFilterState> = _filter

    /** Bumped when the effective locale changes so resolved search text/description strings rebuild. */
    private val _localeTick = MutableStateFlow(0)

    // Entries rebuild on every download-progress tick; cache resolved strings
    // per locale tick instead of hitting resources that often.
    private val descriptionCache = mutableMapOf<Int, String>()
    private var descriptionCacheTick = -1

    private data class EntriesInputs(
        val localModels: List<LocalModel>,
        val localAudioModels: List<LocalAudioModel>,
        val localSdModels: List<LocalSdModel>,
        val snapshot: DownloadedSnapshot,
        val downloads: Map<String, DownloadState>,
    )

    // Local lists + downloaded snapshot arrive as one atomic repository state,
    // so an entry never appears downloaded without its local model (or reverse).
    private val entriesInputs = combine(
        container.modelRepository.localModelsState, downloads,
    ) { localState, activeDownloads ->
        EntriesInputs(
            localState.localModels, localState.localAudioModels, localState.localSdModels,
            localState.downloaded, activeDownloads,
        )
    }

    /** Every catalog/local model as one entry list; no file I/O happens in composition. */
    val entries: StateFlow<List<CatalogEntryUi>> = combine(
        entriesInputs, engineState, audioEngineState, sdEngineState, _localeTick,
    ) { input, llmState, audioState, sdState, tick ->
        if (tick != descriptionCacheTick) {
            descriptionCacheTick = tick
            descriptionCache.clear()
        }
        val built = buildCatalogEntries(
            llmCatalog = catalog,
            audioCatalog = audioCatalog,
            sdCatalog = sdCatalog,
            localModels = input.localModels,
            localAudioModels = input.localAudioModels,
            localSdModels = input.localSdModels,
            snapshot = input.snapshot,
            downloads = input.downloads,
            loadedLlmPath = (llmState as? EngineState.Loaded)?.modelPath,
            loadedAudioPath = (audioState as? AudioEngineState.Loaded)?.modelPath,
            loadedSdPath = (sdState as? SdEngineState.Loaded)?.modelPath,
            loadedInfoText = (llmState as? EngineState.Loaded)?.info?.let { info ->
                container.localizedString(
                    R.string.models_loaded_info,
                    info.description,
                    formatParamCount(info.paramCount),
                    info.contextSize,
                )
            },
            projectorKey = { container.modelRepository.projectorKey(it) },
            resolveString = { res -> descriptionCache.getOrPut(res) { container.localizedString(res) } },
        )
        // Apply a segment derivation that was requested before entries existed.
        _pendingOpenKind.value?.let { pendingKind ->
            _segment.value = segmentForKind(built, pendingKind)
            _pendingOpenKind.value = null
        }
        built
    }.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    /** Entries after kind/segment/search/filter/sort, grouped for display. */
    val visibleEntries: StateFlow<ModelsVisibleResult> = combine(
        entries, _kind, _segment, _filter,
    ) { all, kind, segment, filter ->
        visibleModels(all, kind, segment, filter)
    }.stateIn(viewModelScope, SharingStarted.Eagerly, ModelsVisibleResult(emptyList(), 0, 0))

    /** Running/failed downloads for the pinned summary bar. */
    val activeDownloads: StateFlow<List<ActiveDownloadUi>> = combine(
        entries, downloads,
    ) { all, active -> activeDownloadsFrom(all, active) }
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    private val _revealRequest = MutableStateFlow<RevealRequest?>(null)
    val revealRequest: StateFlow<RevealRequest?> = _revealRequest

    fun refreshLocalizedEntries() {
        _localeTick.update { it + 1 }
    }

    /** Last CTA request id applied; guards against re-applying on screen recreation (rotation). */
    private var lastAppliedOpenRequestId: Int? = null

    /**
     * Studio CTA entry point: preselect the kind directly (no scroll-to-section
     * arithmetic). A repeat of the same [requestId] (activity recreation with
     * saveable state restored) is a no-op so manual kind/segment choices survive
     * rotation; a genuine new CTA arrives with a bumped id from EdgeMindNav.
     */
    fun onOpenRequest(section: ModelsSection, requestId: Int) {
        if (requestId == lastAppliedOpenRequestId) return
        lastAppliedOpenRequestId = requestId
        selectKind(section)
        if (entries.value.isEmpty()) {
            _pendingOpenKind.value = section
        } else {
            _segment.value = segmentForKind(entries.value, section)
        }
    }

    fun selectKind(section: ModelsSection) {
        _kind.value = section
        // Family/task chips belong to the previous kind; other filters carry over.
        _filter.update { it.copy(categories = emptySet()) }
    }

    fun selectSegment(segment: ModelsSegment) {
        _segment.value = segment
    }

    fun setQuery(query: String) {
        _filter.update { it.copy(query = query) }
    }

    fun toggleCategory(category: String) {
        _filter.update { state ->
            state.copy(categories = state.categories.toggle(category))
        }
    }

    fun toggleStatus(status: CatalogEntryStatus) {
        _filter.update { state ->
            state.copy(statuses = state.statuses.toggle(status))
        }
    }

    fun toggleCapability(capability: EntryCapability) {
        _filter.update { state ->
            state.copy(capabilities = state.capabilities.toggle(capability))
        }
    }

    fun setSizeBucket(bucket: ModelsSizeBucket) {
        _filter.update { it.copy(sizeBucket = bucket) }
    }

    fun setSort(sort: ModelsSort) {
        _filter.update { it.copy(sort = sort) }
    }

    /** Resets query/chips/size (sort is kept); used by the empty-results state. */
    fun clearFilters() {
        _filter.update { ModelsFilterState(sort = it.sort) }
    }

    /** Lands the list on [entryKey]: its kind/home segment, filters cleared (sort reset to Recommended). */
    fun revealEntry(entryKey: String) {
        val entry = entries.value.firstOrNull { it.key == entryKey } ?: return
        _kind.value = entry.kind
        _segment.value = entry.homeSegment
        _filter.value = ModelsFilterState()
        _revealRequest.update { current ->
            RevealRequest(entryKey, (current?.nonce ?: 0) + 1)
        }
    }

    fun entryDownload(entry: CatalogEntryUi) {
        entry.catalogLlm?.let { download(it) }
        entry.catalogAudio?.let { downloadAudio(it) }
        entry.catalogSd?.let { downloadSd(it) }
    }

    fun entryCancel(entry: CatalogEntryUi, projector: Boolean) {
        if (projector) {
            entry.catalogLlm?.let { cancelProjector(it) }
        } else {
            entry.catalogId?.let { cancelDownload(it) }
        }
    }

    fun entryDownloadProjector(entry: CatalogEntryUi) {
        entry.catalogLlm?.let { downloadProjector(it) }
    }

    fun entryToggleLoad(entry: CatalogEntryUi) {
        when (entry.kind) {
            ModelsSection.TEXT -> entry.localLlm?.let { local ->
                if (entry.isLoaded) unloadModel() else loadModel(local)
            }
            ModelsSection.SPEECH -> entry.localAudio?.let { local ->
                if (entry.isLoaded) unloadAudioModel(local) else loadAudioModel(local)
            }
            ModelsSection.IMAGE -> entry.localSd?.let { local ->
                if (entry.isLoaded) unloadSdModel(local) else loadSdModel(local)
            }
        }
    }

    fun entryDelete(entry: CatalogEntryUi) {
        entry.localLlm?.let { deleteModel(it) }
            ?: entry.localAudio?.let { deleteAudioModel(it) }
            ?: entry.localSd?.let { deleteSdModel(it) }
    }

    init {
        container.modelRepository.refreshLocalModels()
        container.modelRepository.refreshAudioModels()
        container.modelRepository.refreshSdModels()
    }

    fun download(model: CatalogModel) = container.modelRepository.download(model)

    fun cancelDownload(modelId: String) = container.modelRepository.cancelDownload(modelId)

    fun downloadProjector(model: CatalogModel) = container.modelRepository.downloadProjector(model)

    fun cancelProjector(model: CatalogModel) =
        container.modelRepository.cancelDownload(container.modelRepository.projectorKey(model.id))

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
                _errorMessage.value = e.message ?: str(R.string.error_could_not_load_model)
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
                    _errorMessage.value = str(R.string.error_gguf_expected)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                _errorMessage.value = e.message ?: str(R.string.error_import_failed)
            } finally {
                _importing.value = false
            }
        }
    }

    fun downloadAudio(catalog: AudioCatalogModel) =
        container.modelRepository.downloadAudioPackage(catalog)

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
                _errorMessage.value = e.message ?: str(R.string.error_could_not_load_speech_model)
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

    fun downloadSd(catalog: SdCatalogModel) =
        container.modelRepository.downloadSdPackage(catalog)

    fun loadSdModel(model: LocalSdModel) {
        viewModelScope.launch {
            try {
                val current = settings.value
                // Coordinator unloads any resident LLM/audio model first (memory policy).
                container.loadSdModel(model.toSpec(), current.threadCount)
                container.settingsRepository.update { settings ->
                    var next = settings.copy(activeSdModelPath = model.primaryPath)
                    // Apply the checkpoint's recommended defaults for Visual Studio → Image.
                    model.catalog?.let { catalog ->
                        next = next.copy(
                            sdSteps = catalog.defaultSteps,
                            sdCfg = catalog.defaultCfg,
                            sdSampler = catalog.defaultSamplerWire,
                        )
                    }
                    next
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                _errorMessage.value = e.message ?: str(R.string.error_could_not_load_image_model)
            }
        }
    }

    fun unloadSdModel(model: LocalSdModel) {
        viewModelScope.launch {
            container.sdEngine.unloadModel()
            container.settingsRepository.update { settings ->
                if (settings.activeSdModelPath == model.primaryPath)
                    settings.copy(activeSdModelPath = null) else settings
            }
        }
    }

    fun deleteSdModel(model: LocalSdModel) {
        val loaded = sdEngineState.value as? SdEngineState.Loaded
        viewModelScope.launch {
            if (loaded?.modelPath == model.primaryPath) {
                container.sdEngine.unloadModel()
                container.settingsRepository.update { settings ->
                    if (settings.activeSdModelPath == model.primaryPath)
                        settings.copy(activeSdModelPath = null) else settings
                }
            }
            container.modelRepository.deleteSdModel(model)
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

/** Loader-ready spec for a downloaded image package. */
fun LocalSdModel.toSpec(): SdModelSpec = SdModelSpec(
    modelPath = modelPath,
    diffusionModelPath = diffusionModelPath,
    clipLPath = clipLPath,
    clipGPath = clipGPath,
    vaePath = vaePath,
    taesdPath = taesdPath,
)
