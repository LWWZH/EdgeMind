package com.lwwzh.edgemind.ui.models

import com.lwwzh.edgemind.R
import com.lwwzh.edgemind.core.models.AudioCatalogModel
import com.lwwzh.edgemind.core.models.AudioTask
import com.lwwzh.edgemind.core.models.CatalogModel
import com.lwwzh.edgemind.core.models.DownloadState
import com.lwwzh.edgemind.core.models.DownloadedSnapshot
import com.lwwzh.edgemind.core.models.LocalAudioModel
import com.lwwzh.edgemind.core.models.LocalModel
import com.lwwzh.edgemind.core.models.LocalSdModel
import com.lwwzh.edgemind.core.models.SdCatalogModel
import com.lwwzh.edgemind.ui.ModelsSection
import java.util.Locale

/** Capabilities a catalog entry can advertise as filter chips. Derived in the mapper, never stored in the catalog. */
enum class EntryCapability { VISION_PROJECTOR, ASR, TTS }

/** The two homes an entry can have; every entry is rendered in exactly one. */
enum class ModelsSegment { ON_DEVICE, DISCOVER }

/** Sort orders offered by the Discover/On-device lists. */
enum class ModelsSort { RECOMMENDED, SMALLEST, LARGEST, NAME_AZ }

/** Size filter buckets over an entry's main size (projector excluded). */
enum class ModelsSizeBucket { ALL, UNDER_1_GIB, ONE_TO_3_GIB, OVER_3_GIB }

/** Coarse status used by the status filter chips. */
enum class CatalogEntryStatus { NOT_DOWNLOADED, ON_DEVICE, DOWNLOADING, FAILED }

data class EntryFileUi(val name: String, val sizeBytes: Long)

data class ProjectorUi(
    val fileName: String,
    val sizeBytes: Long,
    val state: DownloadState,
    val downloaded: Boolean,
    /** Download-map key (`<catalogId>:mmproj`, see ModelRepository.projectorKey). */
    val downloadKey: String,
)

data class SdDefaultsUi(val steps: Int, val cfg: Float, val sampler: String)

/**
 * Single UI-facing model for every card on the Models screen (issue #8),
 * derived by [buildCatalogEntries] from the three repository catalog types
 * plus local state. Cards render only this type; adding an engine or a
 * metadata field touches the mapper once.
 *
 * Exactly one of [catalogLlm]/[catalogAudio]/[catalogSd] is non-null for
 * catalog-backed entries (all null for imported/sideloaded locals); likewise
 * for [localLlm]/[localAudio]/[localSd]. A catalog-backed entry merges its
 * catalog and local halves into one entry.
 */
data class CatalogEntryUi(
    /** Stable LazyColumn key, kind-prefixed (e.g. `TEXT:catalog:qwen3.5-2b`). */
    val key: String,
    val kind: ModelsSection,
    val catalogId: String?,
    /** Explicit variant-grouping key (never parsed out of a file/title string). */
    val groupKey: String,
    val title: String,
    /** LLM/SD family, or audio task name (`ASR`/`TTS`) — the family/task filter axis. */
    val category: String,
    val paramsLabel: String?,
    val quantLabel: String?,
    /** 0 for imported/unknown locals (no catalog description). */
    val descriptionRes: Int,
    /** Lower-cased `title + category + params/quant + description + source + capability tokens`, for pure search. */
    val searchText: String,
    /** Main package size (catalogued size; actual on-disk size for imported locals). */
    val sizeBytes: Long,
    val files: List<EntryFileUi>,
    val capabilities: Set<EntryCapability>,
    val license: String?,
    val publisher: String?,
    val sdDefaults: SdDefaultsUi?,
    val projector: ProjectorUi?,
    val downloadState: DownloadState,
    /** Complete on device (catalog-backed) or present as a local file/package. */
    val isDownloaded: Boolean,
    val isLoaded: Boolean,
    val lastModified: Long,
    /** Position in the curated catalog of its kind; [Int.MAX_VALUE] for imported/unknown locals. */
    val catalogOrder: Int,
    val catalogLlm: CatalogModel?,
    val catalogAudio: AudioCatalogModel?,
    val catalogSd: SdCatalogModel?,
    val localLlm: LocalModel?,
    val localAudio: LocalAudioModel?,
    val localSd: LocalSdModel?,
    /** Pre-formatted loaded-model info line (LLM only), or null. */
    val loadedInfoText: String? = null,
) {
    /** Model + projector total, shown before either download starts. */
    val combinedSizeBytes: Long get() = sizeBytes + (projector?.sizeBytes ?: 0L)

    val isLocalOnly: Boolean get() = catalogId == null && hasLocal
    val hasLocal: Boolean get() = localLlm != null || localAudio != null || localSd != null

    /** Display size for variant rows and the expanded file breakdown. */
    val variantLabel: String get() = quantLabel ?: paramsLabel ?: title
}

val CatalogEntryUi.homeSegment: ModelsSegment
    get() = if (isDownloaded) ModelsSegment.ON_DEVICE else ModelsSegment.DISCOVER

/**
 * Status for filter chips. A running projector counts as DOWNLOADING and a
 * failed projector as FAILED even when the main file is already on device.
 */
fun CatalogEntryUi.status(): CatalogEntryStatus = when {
    downloadState is DownloadState.Running || projector?.state is DownloadState.Running ->
        CatalogEntryStatus.DOWNLOADING
    downloadState is DownloadState.Failed || projector?.state is DownloadState.Failed ->
        CatalogEntryStatus.FAILED
    isDownloaded -> CatalogEntryStatus.ON_DEVICE
    else -> CatalogEntryStatus.NOT_DOWNLOADED
}

/** One row of the pinned active-downloads summary. */
data class ActiveDownloadUi(
    val entryKey: String,
    val title: String,
    val isProjector: Boolean,
    val state: DownloadState,
    /** Key to pass to the repository cancel call (catalog id, or `<id>:mmproj`). */
    val cancelKey: String,
)

/**
 * Running/failed downloads across [entries] (main and projector), running
 * first. Pure: joins the entry list with the repository downloads map.
 */
fun activeDownloadsFrom(
    entries: List<CatalogEntryUi>,
    downloads: Map<String, DownloadState>,
): List<ActiveDownloadUi> {
    val active = mutableListOf<ActiveDownloadUi>()
    for (entry in entries) {
        val catalogId = entry.catalogId ?: continue
        val main = downloads[catalogId] ?: entry.downloadState
        if (main is DownloadState.Running || main is DownloadState.Failed) {
            active += ActiveDownloadUi(entry.key, entry.title, false, main, catalogId)
        }
        val projector = entry.projector
        if (projector != null) {
            val state = downloads[projector.downloadKey] ?: projector.state
            if (state is DownloadState.Running || state is DownloadState.Failed) {
                active += ActiveDownloadUi(entry.key, entry.title, true, state, projector.downloadKey)
            }
        }
    }
    return active.sortedBy { it.state is DownloadState.Failed }
}

private fun searchText(
    parts: List<String?>,
    capabilities: Set<EntryCapability>,
    resolveString: (Int) -> String,
): String {
    val capabilityTokens = capabilities.flatMap { capability ->
        when (capability) {
            EntryCapability.VISION_PROJECTOR -> listOf(
                "vision projector mmproj",
                runCatching { resolveString(R.string.models_capability_vision) }.getOrDefault(""),
            )
            EntryCapability.ASR -> listOf(
                "asr transcription",
                runCatching { resolveString(R.string.models_capability_asr) }.getOrDefault(""),
            )
            EntryCapability.TTS -> listOf(
                "tts speech synthesis",
                runCatching { resolveString(R.string.models_capability_tts) }.getOrDefault(""),
            )
        }
    }
    return (parts.filterNotNull() + capabilityTokens)
        .joinToString(" ")
        .lowercase(Locale.ROOT)
}

/**
 * Derives the full entry list from repository catalogs + local state.
 * Pure (no I/O, no Android types beyond resource-id ints): downloaded-state
 * comes from [snapshot], descriptions are resolved through [resolveString]
 * (the ViewModel passes its localized lookup; tests pass a fake).
 */
fun buildCatalogEntries(
    llmCatalog: List<CatalogModel>,
    audioCatalog: List<AudioCatalogModel>,
    sdCatalog: List<SdCatalogModel>,
    localModels: List<LocalModel>,
    localAudioModels: List<LocalAudioModel>,
    localSdModels: List<LocalSdModel>,
    snapshot: DownloadedSnapshot,
    downloads: Map<String, DownloadState>,
    loadedLlmPath: String?,
    loadedAudioPath: String?,
    loadedSdPath: String?,
    loadedInfoText: String? = null,
    projectorKey: (String) -> String,
    resolveString: (Int) -> String,
): List<CatalogEntryUi> {
    fun resolvedDescription(res: Int): String =
        if (res != 0) runCatching { resolveString(res) }.getOrDefault("") else ""

    val entries = mutableListOf<CatalogEntryUi>()

    // ---- LLM catalog + imported LLMs ----
    val localLlmByName = localModels.associateBy { it.name }
    val catalogFileNames = llmCatalog.map { it.fileName }.toSet()
    llmCatalog.forEachIndexed { index, catalog ->
        val local = localLlmByName[catalog.fileName]
        val downloaded = catalog.fileName in snapshot.llmFileNames
        val projector = catalog.mmprojFileName?.let { fileName ->
            val key = projectorKey(catalog.id)
            ProjectorUi(
                fileName = fileName,
                sizeBytes = catalog.mmprojSizeBytes,
                state = downloads[key] ?: DownloadState.Idle,
                downloaded = fileName in snapshot.projectorFileNames,
                downloadKey = key,
            )
        }
        val capabilities = if (projector != null) setOf(EntryCapability.VISION_PROJECTOR) else emptySet()
        val quant = catalog.quantLabel.ifBlank { null }
        entries += CatalogEntryUi(
            key = "TEXT:catalog:${catalog.id}",
            kind = ModelsSection.TEXT,
            catalogId = catalog.id,
            groupKey = catalog.groupKey.ifBlank { catalog.id },
            title = catalog.title,
            category = catalog.family,
            paramsLabel = catalog.paramsLabel,
            quantLabel = quant,
            descriptionRes = catalog.descriptionRes,
            searchText = searchText(
                listOf(
                    catalog.title, catalog.family, catalog.paramsLabel, quant,
                    resolvedDescription(catalog.descriptionRes),
                    catalog.publisher.ifBlank { null },
                ),
                capabilities, resolveString,
            ),
            sizeBytes = catalog.sizeBytes,
            files = listOf(EntryFileUi(catalog.fileName, catalog.sizeBytes)),
            capabilities = capabilities,
            license = null,
            publisher = catalog.publisher.ifBlank { null },
            sdDefaults = null,
            projector = projector,
            downloadState = downloads[catalog.id] ?: DownloadState.Idle,
            isDownloaded = downloaded,
            isLoaded = local != null && loadedLlmPath == local.path,
            lastModified = local?.lastModified ?: 0L,
            catalogOrder = index,
            catalogLlm = catalog, catalogAudio = null, catalogSd = null,
            localLlm = local, localAudio = null, localSd = null,
            loadedInfoText = if (local != null && loadedLlmPath == local.path) loadedInfoText else null,
        )
    }
    localModels.filter { it.name !in catalogFileNames }.forEach { local ->
        entries += CatalogEntryUi(
            key = "TEXT:local:${local.path}",
            kind = ModelsSection.TEXT,
            catalogId = null,
            groupKey = "TEXT:local:${local.path}",
            title = local.name,
            category = "",
            paramsLabel = null,
            quantLabel = null,
            descriptionRes = 0,
            searchText = searchText(listOf(local.name), emptySet(), resolveString),
            sizeBytes = local.sizeBytes,
            files = listOf(EntryFileUi(local.name, local.sizeBytes)),
            capabilities = emptySet(),
            license = null,
            publisher = null,
            sdDefaults = null,
            projector = null,
            downloadState = DownloadState.Idle,
            isDownloaded = true,
            isLoaded = loadedLlmPath == local.path,
            lastModified = local.lastModified,
            catalogOrder = Int.MAX_VALUE,
            catalogLlm = null, catalogAudio = null, catalogSd = null,
            localLlm = local, localAudio = null, localSd = null,
        )
    }

    // ---- Audio catalog + unknown audio packages ----
    val localAudioById = localAudioModels.associateBy { it.id }
    val audioCatalogIds = audioCatalog.map { it.id }.toSet()
    audioCatalog.forEachIndexed { index, catalog ->
        val local = localAudioById[catalog.id]
        val downloaded = catalog.id in snapshot.completeAudioIds
        val capabilities = setOf(
            if (catalog.task == AudioTask.ASR) EntryCapability.ASR else EntryCapability.TTS,
        )
        entries += CatalogEntryUi(
            key = "SPEECH:catalog:${catalog.id}",
            kind = ModelsSection.SPEECH,
            catalogId = catalog.id,
            groupKey = catalog.id,
            title = catalog.title,
            category = catalog.task.name,
            paramsLabel = null,
            quantLabel = null,
            descriptionRes = catalog.descriptionRes,
            searchText = searchText(
                listOf(
                    catalog.title, catalog.family, catalog.task.name,
                    resolvedDescription(catalog.descriptionRes),
                    catalog.license, catalog.publisher.ifBlank { null },
                ),
                capabilities, resolveString,
            ),
            sizeBytes = catalog.totalSizeBytes,
            files = catalog.files.map { EntryFileUi(it.fileName, it.sizeBytes) },
            capabilities = capabilities,
            license = catalog.license,
            publisher = catalog.publisher.ifBlank { null },
            sdDefaults = null,
            projector = null,
            downloadState = downloads[catalog.id] ?: DownloadState.Idle,
            isDownloaded = downloaded,
            isLoaded = local != null && loadedAudioPath == local.path,
            lastModified = local?.lastModified ?: 0L,
            catalogOrder = index,
            catalogLlm = null, catalogAudio = catalog, catalogSd = null,
            localLlm = null, localAudio = local, localSd = null,
        )
    }
    localAudioModels.filter { it.id !in audioCatalogIds }.forEach { local ->
        entries += CatalogEntryUi(
            key = "SPEECH:local:${local.path}",
            kind = ModelsSection.SPEECH,
            catalogId = null,
            groupKey = "SPEECH:local:${local.path}",
            title = local.name,
            category = local.task?.name ?: "",
            paramsLabel = null,
            quantLabel = null,
            descriptionRes = 0,
            searchText = searchText(listOf(local.name, local.family), emptySet(), resolveString),
            sizeBytes = local.sizeBytes,
            files = emptyList(),
            capabilities = emptySet(),
            license = null,
            publisher = null,
            sdDefaults = null,
            projector = null,
            downloadState = DownloadState.Idle,
            isDownloaded = true,
            isLoaded = loadedAudioPath == local.path,
            lastModified = local.lastModified,
            catalogOrder = Int.MAX_VALUE,
            catalogLlm = null, catalogAudio = null, catalogSd = null,
            localLlm = null, localAudio = local, localSd = null,
        )
    }

    // ---- SD catalog + unknown SD packages ----
    val localSdById = localSdModels.associateBy { it.id }
    val sdCatalogIds = sdCatalog.map { it.id }.toSet()
    sdCatalog.forEachIndexed { index, catalog ->
        val local = localSdById[catalog.id]
        val downloaded = catalog.id in snapshot.completeSdIds
        entries += CatalogEntryUi(
            key = "IMAGE:catalog:${catalog.id}",
            kind = ModelsSection.IMAGE,
            catalogId = catalog.id,
            groupKey = catalog.id,
            title = catalog.title,
            category = catalog.family,
            paramsLabel = null,
            quantLabel = null,
            descriptionRes = catalog.descriptionRes,
            searchText = searchText(
                listOf(
                    catalog.title, catalog.family,
                    resolvedDescription(catalog.descriptionRes),
                    catalog.license, catalog.publisher.ifBlank { null },
                ),
                emptySet(), resolveString,
            ),
            sizeBytes = catalog.totalSizeBytes,
            files = catalog.files.map { EntryFileUi(it.fileName, it.sizeBytes) },
            capabilities = emptySet(),
            license = catalog.license,
            publisher = catalog.publisher.ifBlank { null },
            sdDefaults = SdDefaultsUi(catalog.defaultSteps, catalog.defaultCfg, catalog.defaultSamplerWire),
            projector = null,
            downloadState = downloads[catalog.id] ?: DownloadState.Idle,
            isDownloaded = downloaded,
            isLoaded = local != null && loadedSdPath == local.primaryPath,
            lastModified = local?.lastModified ?: 0L,
            catalogOrder = index,
            catalogLlm = null, catalogAudio = null, catalogSd = catalog,
            localLlm = null, localAudio = null, localSd = local,
        )
    }
    localSdModels.filter { it.id !in sdCatalogIds }.forEach { local ->
        entries += CatalogEntryUi(
            key = "IMAGE:local:${local.primaryPath}",
            kind = ModelsSection.IMAGE,
            catalogId = null,
            groupKey = "IMAGE:local:${local.primaryPath}",
            title = local.name,
            category = "",
            paramsLabel = null,
            quantLabel = null,
            descriptionRes = 0,
            searchText = searchText(listOf(local.name), emptySet(), resolveString),
            sizeBytes = local.sizeBytes,
            files = emptyList(),
            capabilities = emptySet(),
            license = null,
            publisher = null,
            sdDefaults = null,
            projector = null,
            downloadState = DownloadState.Idle,
            isDownloaded = true,
            isLoaded = loadedSdPath == local.primaryPath,
            lastModified = local.lastModified,
            catalogOrder = Int.MAX_VALUE,
            catalogLlm = null, catalogAudio = null, catalogSd = null,
            localLlm = null, localAudio = null, localSd = local,
        )
    }

    return entries
}
