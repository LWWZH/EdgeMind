package com.lwwzh.edgemind.core.models

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import androidx.annotation.StringRes
import com.lwwzh.edgemind.R
import com.lwwzh.edgemind.core.localizedString
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.util.concurrent.TimeUnit

data class LocalModel(
    val name: String,
    val file: File,
    val sizeBytes: Long,
    val lastModified: Long = 0L,
) {
    val path: String get() = file.absolutePath
}

data class CatalogModel(
    val id: String,
    val title: String,
    val family: String,
    val paramsLabel: String,
    @StringRes val descriptionRes: Int,
    val fileName: String,
    val url: String,
    /** Advertised size in bytes (from the repository listing); informational only. */
    val sizeBytes: Long,
    /** Vision/audio projector (mmproj) companion file, when the model supports media input. */
    val mmprojFileName: String? = null,
    val mmprojUrl: String? = null,
    val mmprojSizeBytes: Long = 0L,
    /**
     * Explicit grouping key for quant variants of one model (issue #8). Blank
     * means "this entry alone" (the mapper falls back to [id]); never derive
     * it by parsing [fileName] or [paramsLabel].
     */
    val groupKey: String = "",
    /** Quantisation label of this variant (e.g. "Q4_K_M"); blank when not applicable. */
    val quantLabel: String = "",
    /** Quant source/publisher (e.g. "Unsloth"); blank when unknown. */
    val publisher: String = "",
)

/** Which speech task an audio.cpp package serves. */
enum class AudioTask { ASR, TTS }

/** One file of a multi-file audio model package (weights, voice embeddings, …). */
data class AudioFileEntry(
    /** Path relative to the package directory (may contain subdirectories). */
    val fileName: String,
    val url: String,
    val sizeBytes: Long,
)

/**
 * One downloadable audio.cpp model package. Packages live under
 * `models/audio/<id>/` — a subdirectory of the LLM models dir whose top level
 * [ModelRepository.refreshLocalModels] scans for `*.gguf`, so audio files can
 * never be mistaken for LLMs.
 */
data class AudioCatalogModel(
    val id: String,
    val title: String,
    /** audio.cpp family name passed as the loader's family hint (e.g. "moonshine_asr"). */
    val family: String,
    val task: AudioTask,
    @StringRes val descriptionRes: Int,
    val files: List<AudioFileEntry>,
    /** Model license summary shown in the UI; only permissive entries are catalogued. */
    val license: String,
    /** Source/publisher where known; blank when unknown. */
    val publisher: String = "",
) {
    val totalSizeBytes: Long get() = files.sumOf { it.sizeBytes }

    /** The file handed to the audio loader (weights GGUF, first entry by convention). */
    val primaryFileName: String get() = files.first().fileName

    /** True when every package file is present; [presentFiles] holds package-relative paths. */
    fun isPackageComplete(presentFiles: Set<String>): Boolean =
        files.all { it.fileName in presentFiles }
}

/** A downloaded audio model package on device. */
data class LocalAudioModel(
    val id: String,
    val dir: File,
    val catalog: AudioCatalogModel?,
    val sizeBytes: Long,
    /** Absolute path of the primary weights file, ready to hand to the loader. */
    val path: String,
    val lastModified: Long = 0L,
) {
    val name: String get() = catalog?.title ?: dir.name
    val family: String? get() = catalog?.family
    val task: AudioTask? get() = catalog?.task
}

/** Role of one file in a stable-diffusion.cpp model package. */
enum class SdFileRole { MODEL, DIFFUSION_MODEL, CLIP_L, CLIP_G, VAE, TAESD }

/** One file of a multi-component image model package. */
data class SdFileEntry(
    /** Path relative to the package directory. */
    val fileName: String,
    val url: String,
    val sizeBytes: Long,
    val role: SdFileRole,
)

/**
 * One downloadable stable-diffusion.cpp model package. Packages live under
 * `models/sd/<id>/`, like audio packages under `models/audio/<id>/`, so
 * [ModelRepository.refreshLocalModels] (top-level `*.gguf` scan) can never
 * mistake an image checkpoint for an LLM.
 */
data class SdCatalogModel(
    val id: String,
    val title: String,
    val family: String,
    @StringRes val descriptionRes: Int,
    val files: List<SdFileEntry>,
    /** Model license summary shown in the UI; only permissive entries are catalogued. */
    val license: String,
    /** Recommended generation defaults for this checkpoint (applied on load). */
    val defaultSteps: Int = 20,
    val defaultCfg: Float = 7.0f,
    val defaultSamplerWire: String = "auto",
    /** Source/publisher where known; blank when unknown. */
    val publisher: String = "",
) {
    val totalSizeBytes: Long get() = files.sumOf { it.sizeBytes }

    /** Weights file: the all-in-one checkpoint, or the diffusion model of a split package. */
    val primaryFileName: String
        get() = files.firstOrNull { it.role == SdFileRole.DIFFUSION_MODEL }?.fileName
            ?: files.first { it.role == SdFileRole.MODEL }.fileName

    fun isPackageComplete(presentFiles: Set<String>): Boolean =
        files.all { it.fileName in presentFiles }

    fun fileFor(role: SdFileRole): SdFileEntry? = files.firstOrNull { it.role == role }
}

/** A downloaded image model package on device, with loader-ready absolute paths. */
data class LocalSdModel(
    val id: String,
    val dir: File,
    val catalog: SdCatalogModel?,
    val sizeBytes: Long,
    val modelPath: String? = null,
    val diffusionModelPath: String? = null,
    val clipLPath: String? = null,
    val clipGPath: String? = null,
    val vaePath: String? = null,
    val taesdPath: String? = null,
    val lastModified: Long = 0L,
) {
    val name: String get() = catalog?.title ?: dir.name

    /** Primary weights path, persisted as the active image model. */
    val primaryPath: String get() = diffusionModelPath ?: modelPath ?: dir.absolutePath
}

sealed interface DownloadState {
    data object Idle : DownloadState
    data class Running(val downloadedBytes: Long, val totalBytes: Long) : DownloadState {
        val fraction: Float get() = if (totalBytes > 0) downloadedBytes.toFloat() / totalBytes else 0f
    }
    data class Failed(val message: String) : DownloadState
}

/**
 * File-presence snapshot for downloaded catalog state (issue #8), computed by
 * the `refresh*` scans so the UI never performs file I/O while composing.
 * Audio/SD ids are present only when the whole package is present (the same
 * completeness rule as [AudioCatalogModel.isPackageComplete]).
 */
data class DownloadedSnapshot(
    val llmFileNames: Set<String> = emptySet(),
    val projectorFileNames: Set<String> = emptySet(),
    val completeAudioIds: Set<String> = emptySet(),
    val completeSdIds: Set<String> = emptySet(),
)

/**
 * Local-file state published atomically by the `refresh*` scans: the local
 * lists and the [DownloadedSnapshot] slice they were derived from move
 * together, so collectors never see a downloaded flag without its local
 * model (or vice versa) mid-refresh.
 */
data class LocalModelsState(
    val localModels: List<LocalModel> = emptyList(),
    val localAudioModels: List<LocalAudioModel> = emptyList(),
    val localSdModels: List<LocalSdModel> = emptyList(),
    val downloaded: DownloadedSnapshot = DownloadedSnapshot(),
)

/**
 * Owns GGUF files: discovery in app-external storage, resumable download of the
 * curated catalog, and sideload import through the Storage Access Framework.
 * Downloads land in a ".part" file and are atomically renamed on completion.
 */
class ModelRepository(context: Context) {

    private val appContext: Context = context.applicationContext

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val jobs = mutableMapOf<String, Job>()

    private val http = OkHttpClient.Builder()
        .connectTimeout(30, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .retryOnConnectionFailure(true)
        .build()

    val modelsDir: File by lazy {
        val external = appContext.getExternalFilesDir(null)
        File(external ?: appContext.filesDir, MODELS_DIR_NAME).apply { mkdirs() }
    }

    private val _localModels = MutableStateFlow<List<LocalModel>>(emptyList())
    val localModels: StateFlow<List<LocalModel>> = _localModels.asStateFlow()

    private val _downloads = MutableStateFlow<Map<String, DownloadState>>(emptyMap())
    val downloads: StateFlow<Map<String, DownloadState>> = _downloads.asStateFlow()

    private val _localModelsState = MutableStateFlow(LocalModelsState())
    val localModelsState: StateFlow<LocalModelsState> = _localModelsState.asStateFlow()

    fun refreshLocalModels() {
        val files = modelsDir.listFiles { f ->
            f.isFile && f.name.endsWith(".gguf", ignoreCase = true)
        } ?: emptyArray()
        val llmFiles = files
            .filter { !it.name.contains("mmproj", ignoreCase = true) }
            .sortedByDescending { it.lastModified() }
        val newLocals = llmFiles.map {
            LocalModel(name = it.name, file = it, sizeBytes = it.length(), lastModified = it.lastModified())
        }
        _localModelsState.update { state ->
            state.copy(
                localModels = newLocals,
                downloaded = state.downloaded.copy(
                    llmFileNames = llmFiles.map { it.name }.toSet(),
                    projectorFileNames = files
                        .filter { it.name.contains("mmproj", ignoreCase = true) }
                        .map { it.name }.toSet(),
                ),
            )
        }
        _localModels.value = newLocals
    }

    fun projectorFile(catalog: CatalogModel): File? =
        catalog.mmprojFileName
            ?.let { File(modelsDir, it) }
            ?.takeIf { it.isFile }

    /** Projector paired with a catalog model file name, if downloaded. */
    fun projectorForFileName(fileName: String): File? =
        CATALOG.firstOrNull { it.fileName == fileName }?.let { projectorFile(it) }

    fun projectorForPath(modelPath: String): File? =
        projectorForFileName(File(modelPath).name)

    fun deleteProjectorFor(model: LocalModel) {
        val catalog = CATALOG.firstOrNull { it.fileName == model.name } ?: return
        runCatching { projectorFile(catalog)?.delete() }
    }

    fun download(catalog: CatalogModel) = startDownload(catalog.id, catalog.fileName, catalog.url)

    fun downloadProjector(catalog: CatalogModel) {
        val fileName = catalog.mmprojFileName ?: return
        val url = catalog.mmprojUrl ?: return
        startDownload(projectorKey(catalog.id), fileName, url)
    }

    fun projectorKey(catalogId: String): String = "$catalogId:mmproj"

    private fun startDownload(key: String, fileName: String, url: String) {
        if (jobs[key]?.isActive == true) return
        _downloads.update { it + (key to DownloadState.Idle) }
        val job = scope.launch {
            try {
                downloadInternal(key, fileName, url)
                _downloads.update { it + (key to DownloadState.Idle) }
                refreshLocalModels()
            } catch (e: CancellationException) {
                _downloads.update { it + (key to DownloadState.Idle) }
                throw e
            } catch (e: Throwable) {
                _downloads.update { it + (key to DownloadState.Failed(e.message ?: appContext.localizedString(R.string.error_download_failed))) }
            } finally {
                jobs.remove(key)
            }
        }
        jobs[key] = job
    }

    fun cancelDownload(catalogId: String) {
        jobs[catalogId]?.cancel()
        jobs.remove(catalogId)
    }

    private fun downloadInternal(key: String, fileName: String, url: String) {
        downloadFileTo(File(modelsDir, fileName), url) { downloaded, total ->
            _downloads.update { it + (key to DownloadState.Running(downloaded, total)) }
        }
    }

    /**
     * Downloads [url] to [target] with Range-resume via a sibling ".part" file,
     * reporting `(downloaded, total)` for the file. Used for both LLM files and
     * the individual files of an audio model package.
     */
    private fun downloadFileTo(target: File, url: String, report: (Long, Long) -> Unit) {
        val part = File(target.parentFile, target.name + ".part")
        val resumeFrom = if (part.isFile) part.length() else 0L

        val requestBuilder = Request.Builder().url(url).header("User-Agent", "EdgeMind/0.1.0")
        if (resumeFrom > 0) {
            requestBuilder.header("Range", "bytes=$resumeFrom-")
        }
        val response = http.newCall(requestBuilder.build()).execute()
        if (!response.isSuccessful && response.code != 206) {
            // e.g. a 416 (range not satisfiable) means the .part is already complete/invalid:
            // drop it and let the caller retry from zero.
            response.close()
            if (resumeFrom > 0) {
                part.delete()
                downloadFileTo(target, url, report)
                return
            }
            throw IOException(appContext.localizedString(R.string.error_http_downloading, response.code, target.name))
        }
        val body = response.body ?: run {
            response.close()
            throw IOException(appContext.localizedString(R.string.error_empty_response_downloading, target.name))
        }
        val append = response.code == 206 && resumeFrom > 0
        val total = resumeFrom + body.contentLength().coerceAtLeast(0L)
        var downloaded = if (append) resumeFrom else 0L
        report(downloaded, total)

        body.byteStream().use { input ->
            part.parentFile?.mkdirs()
            FileOutputStream(part, append).use { output ->
                val buffer = ByteArray(64 * 1024)
                while (true) {
                    val read = input.read(buffer)
                    if (read < 0) break
                    output.write(buffer, 0, read)
                    downloaded += read
                    report(downloaded, total)
                }
                output.flush()
            }
        }
        response.close()

        if (part.renameTo(target)) {
            // ok
        } else {
            part.copyTo(target, overwrite = true)
            part.delete()
        }
    }

    /** Copies a user-picked GGUF into app storage. Returns the imported file. */
    suspend fun importFromUri(uri: Uri): File = withContext(Dispatchers.IO) {
        val displayName = queryDisplayName(uri) ?: "imported-model.gguf"
        val pickedName = displayName.substringAfterLast('/').ifBlank { "imported-model.gguf" }
        // Discovery only lists *.gguf, so guarantee the suffix even if the picked file lacks one.
        val safeName = if (pickedName.endsWith(".gguf", ignoreCase = true)) pickedName else "$pickedName.gguf"
        val target = File(modelsDir, safeName)
        val temp = File(modelsDir, "$safeName.importing")
        appContext.contentResolver.openInputStream(uri)?.use { input ->
            temp.outputStream().use { output -> input.copyTo(output) }
        } ?: throw IOException(appContext.localizedString(R.string.error_could_not_open_selected_file))
        if (target.exists()) target.delete()
        temp.renameTo(target)
        refreshLocalModels()
        target
    }

    fun deleteLocalModel(model: LocalModel) {
        runCatching { model.file.delete() }
        refreshLocalModels()
    }

    // ---- Audio model packages (audio.cpp) ----
    //
    // Packages live in models/audio/<id>/ subdirectories. refreshLocalModels()
    // only scans the top level of models/ for *.gguf, so audio weights can
    // never be listed as — or accidentally loaded as — LLMs.

    val audioModelsDir: File by lazy {
        File(modelsDir, AUDIO_DIR_NAME).apply { mkdirs() }
    }

    private val _localAudioModels = MutableStateFlow<List<LocalAudioModel>>(emptyList())
    val localAudioModels: StateFlow<List<LocalAudioModel>> = _localAudioModels.asStateFlow()

    fun audioPackageDir(catalogId: String): File = File(audioModelsDir, catalogId)

    fun refreshAudioModels() {
        val dirs = audioModelsDir.listFiles { f -> f.isDirectory }
            ?.sortedByDescending { it.lastModified() } ?: emptyList()
        val completeIds = mutableSetOf<String>()
        val newLocals = dirs.map { dir ->
            val catalog = AUDIO_CATALOG.firstOrNull { it.id == dir.name }
            val presentFiles = dir.walkTopDown().filter { it.isFile }.toList()
            if (catalog != null &&
                catalog.isPackageComplete(presentFiles.map { it.relativeTo(dir).path }.toSet())
            ) {
                completeIds += catalog.id
            }
            val size = presentFiles.sumOf { it.length() }
            val path = catalog?.let { File(dir, it.primaryFileName).absolutePath }
                ?: presentFiles.firstOrNull()?.absolutePath
                ?: dir.absolutePath
            LocalAudioModel(
                id = dir.name, dir = dir, catalog = catalog, sizeBytes = size, path = path,
                lastModified = dir.lastModified(),
            )
        }
        _localModelsState.update { state ->
            state.copy(
                localAudioModels = newLocals,
                downloaded = state.downloaded.copy(completeAudioIds = completeIds),
            )
        }
        _localAudioModels.value = newLocals
    }

    /** Catalog entry serving the primary file at [path], if it is a known package. */
    fun audioCatalogForPath(path: String): AudioCatalogModel? =
        AUDIO_CATALOG.firstOrNull { catalog ->
            File(File(audioPackageDir(catalog.id), catalog.primaryFileName).absolutePath) == File(path)
        }

    /** Deletes a downloaded audio package directory (caller unloads it first if resident). */
    fun deleteAudioModel(model: LocalAudioModel) {
        runCatching { model.dir.deleteRecursively() }
        refreshAudioModels()
    }

    fun downloadAudioPackage(catalog: AudioCatalogModel) {
        val key = catalog.id
        if (jobs[key]?.isActive == true) return
        _downloads.update { it + (key to DownloadState.Idle) }
        val job = scope.launch {
            try {
                val pkgDir = audioPackageDir(catalog.id).apply { mkdirs() }
                var completedBytes = 0L
                for (entry in catalog.files) {
                    val target = File(pkgDir, entry.fileName)
                    if (target.isFile && target.length() == entry.sizeBytes) {
                        completedBytes += entry.sizeBytes
                        continue
                    }
                    val base = completedBytes
                    downloadFileTo(target, entry.url) { downloaded, total ->
                        _downloads.update { state ->
                            state + (key to DownloadState.Running(
                                downloadedBytes = base + downloaded,
                                totalBytes = base + total.coerceAtLeast(entry.sizeBytes),
                            ))
                        }
                    }
                    completedBytes += target.length()
                }
                _downloads.update { it + (key to DownloadState.Idle) }
                refreshAudioModels()
            } catch (e: CancellationException) {
                _downloads.update { it + (key to DownloadState.Idle) }
                throw e
            } catch (e: Throwable) {
                _downloads.update { it + (key to DownloadState.Failed(e.message ?: appContext.localizedString(R.string.error_download_failed))) }
            } finally {
                jobs.remove(key)
            }
        }
        jobs[key] = job
    }

    // ---- Image model packages (stable-diffusion.cpp) ----
    //
    // Packages live in models/sd/<id>/ subdirectories. refreshLocalModels()
    // only scans the top level of models/ for *.gguf, so image checkpoints
    // (safetensors, or GGUF diffusion weights) can never be listed as — or
    // accidentally loaded as — LLMs.

    val sdModelsDir: File by lazy {
        File(modelsDir, SD_DIR_NAME).apply { mkdirs() }
    }

    private val _localSdModels = MutableStateFlow<List<LocalSdModel>>(emptyList())
    val localSdModels: StateFlow<List<LocalSdModel>> = _localSdModels.asStateFlow()

    fun sdPackageDir(catalogId: String): File = File(sdModelsDir, catalogId)

    fun refreshSdModels() {
        val dirs = sdModelsDir.listFiles { f -> f.isDirectory }
            ?.sortedByDescending { it.lastModified() } ?: emptyList()
        val completeIds = mutableSetOf<String>()
        val newLocals = dirs.map { dir ->
            val catalog = SD_CATALOG.firstOrNull { it.id == dir.name }
            val presentFilesForCompleteness = dir.walkTopDown().filter { it.isFile }.toList()
            if (catalog != null &&
                catalog.isPackageComplete(presentFilesForCompleteness.map { it.relativeTo(dir).path }.toSet())
            ) {
                completeIds += catalog.id
            }
            val size = presentFilesForCompleteness.sumOf { it.length() }
            fun existing(fileName: String): String? =
                File(dir, fileName).takeIf { it.isFile }?.absolutePath
            fun byRole(role: SdFileRole): String? =
                catalog?.fileFor(role)?.let { existing(it.fileName) }
            // Catalog-owned packages resolve paths by role; sideloaded dirs
            // fall back to file-name heuristics (clip_l/clip_g/vae/taesd).
            fun byNameHint(hint: String): String? =
                dir.walkTopDown()
                    .firstOrNull { it.isFile && it.name.contains(hint, ignoreCase = true) }
                    ?.absolutePath
            val auxNames = setOf("clip_l", "clip_g", "vae", "taesd")
            val primary = catalog?.let { existing(it.primaryFileName) }
                ?: dir.walkTopDown().firstOrNull { file ->
                    file.isFile &&
                        (file.name.endsWith(".safetensors", ignoreCase = true) ||
                            file.name.endsWith(".gguf", ignoreCase = true)) &&
                        auxNames.none { file.name.contains(it, ignoreCase = true) }
                }?.absolutePath
            val isDiffusion = catalog?.fileFor(SdFileRole.DIFFUSION_MODEL) != null ||
                (catalog == null && primary != null && auxNames.any {
                    File(primary).name.contains(it, ignoreCase = true)
                })
            LocalSdModel(
                id = dir.name,
                dir = dir,
                catalog = catalog,
                sizeBytes = size,
                modelPath = if (isDiffusion) null else primary,
                diffusionModelPath = if (isDiffusion) primary else null,
                clipLPath = byRole(SdFileRole.CLIP_L) ?: byNameHint("clip_l"),
                clipGPath = byRole(SdFileRole.CLIP_G) ?: byNameHint("clip_g"),
                vaePath = byRole(SdFileRole.VAE) ?: byNameHint("vae"),
                taesdPath = byRole(SdFileRole.TAESD) ?: byNameHint("taesd"),
                lastModified = dir.lastModified(),
            )
        }
        _localModelsState.update { state ->
            state.copy(
                localSdModels = newLocals,
                downloaded = state.downloaded.copy(completeSdIds = completeIds),
            )
        }
        _localSdModels.value = newLocals
    }

    /** Catalog entry whose primary weights file sits at [path], if any. */
    fun sdCatalogForPath(path: String): SdCatalogModel? =
        SD_CATALOG.firstOrNull { catalog ->
            File(File(sdPackageDir(catalog.id), catalog.primaryFileName).absolutePath) == File(path)
        }

    /** Deletes a downloaded image package (caller unloads it first if resident). */
    fun deleteSdModel(model: LocalSdModel) {
        runCatching { model.dir.deleteRecursively() }
        refreshSdModels()
    }

    fun downloadSdPackage(catalog: SdCatalogModel) {
        val key = catalog.id
        if (jobs[key]?.isActive == true) return
        _downloads.update { it + (key to DownloadState.Idle) }
        val job = scope.launch {
            try {
                val pkgDir = sdPackageDir(catalog.id).apply { mkdirs() }
                var completedBytes = 0L
                for (entry in catalog.files) {
                    val target = File(pkgDir, entry.fileName)
                    if (target.isFile && target.length() == entry.sizeBytes) {
                        completedBytes += entry.sizeBytes
                        continue
                    }
                    val base = completedBytes
                    target.parentFile?.mkdirs()
                    downloadFileTo(target, entry.url) { downloaded, total ->
                        _downloads.update { state ->
                            state + (key to DownloadState.Running(
                                downloadedBytes = base + downloaded,
                                totalBytes = base + total.coerceAtLeast(entry.sizeBytes),
                            ))
                        }
                    }
                    // A truncated file that happens to rename into place must
                    // never look complete: verify the exact catalogued size.
                    if (entry.sizeBytes > 0 && target.length() != entry.sizeBytes) {
                        throw IOException(
                            appContext.localizedString(
                                R.string.error_incomplete_download,
                                target.name,
                                target.length(),
                                entry.sizeBytes,
                            )
                        )
                    }
                    completedBytes += target.length()
                }
                _downloads.update { it + (key to DownloadState.Idle) }
                refreshSdModels()
            } catch (e: CancellationException) {
                _downloads.update { it + (key to DownloadState.Idle) }
                throw e
            } catch (e: Throwable) {
                _downloads.update { it + (key to DownloadState.Failed(e.message ?: appContext.localizedString(R.string.error_download_failed))) }
            } finally {
                jobs.remove(key)
            }
        }
        jobs[key] = job
    }

    private fun queryDisplayName(uri: Uri): String? {
        return try {
            appContext.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
                ?.use { cursor ->
                    if (cursor.moveToFirst()) {
                        val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                        if (idx >= 0) cursor.getString(idx) else null
                    } else null
                }
        } catch (e: Exception) {
            null
        }
    }

    companion object {
        private const val MODELS_DIR_NAME = "models"
        private const val AUDIO_DIR_NAME = "audio"
        private const val SD_DIR_NAME = "sd"

        /**
         * Curated catalog, grouped by family. Q4_K_M weights from Unsloth GGUF
         * repos where available, otherwise official (OpenBMB) or community
         * conversions. Sizes are the exact byte sizes from the HF listings.
         */
        val CATALOG: List<CatalogModel> = listOf(
            // ---- Qwen3.5 (Unsloth) ----
            CatalogModel(
                id = "qwen3.5-0.8b",
                title = "Qwen3.5 0.8B",
                family = "Qwen3.5",
                paramsLabel = "0.8B · Q4_K_M",
                groupKey = "qwen3.5-0.8b",
                quantLabel = "Q4_K_M",
                publisher = "Unsloth",
                descriptionRes = R.string.catalog_desc_qwen35_0_8b,
                fileName = "Qwen3.5-0.8B-Q4_K_M.gguf",
                url = "https://huggingface.co/unsloth/Qwen3.5-0.8B-GGUF/resolve/main/Qwen3.5-0.8B-Q4_K_M.gguf",
                sizeBytes = 532_517_120L,
                mmprojFileName = "mmproj-F16.gguf",
                mmprojUrl = "https://huggingface.co/unsloth/Qwen3.5-0.8B-GGUF/resolve/main/mmproj-F16.gguf",
                mmprojSizeBytes = 204_987_232L,
            ),
            CatalogModel(
                id = "qwen3.5-2b",
                title = "Qwen3.5 2B",
                family = "Qwen3.5",
                paramsLabel = "2B · Q4_K_M",
                groupKey = "qwen3.5-2b",
                quantLabel = "Q4_K_M",
                publisher = "Unsloth",
                descriptionRes = R.string.catalog_desc_qwen35_2b,
                fileName = "Qwen3.5-2B-Q4_K_M.gguf",
                url = "https://huggingface.co/unsloth/Qwen3.5-2B-GGUF/resolve/main/Qwen3.5-2B-Q4_K_M.gguf",
                sizeBytes = 1_280_835_840L,
                mmprojFileName = "mmproj-F16.gguf",
                mmprojUrl = "https://huggingface.co/unsloth/Qwen3.5-2B-GGUF/resolve/main/mmproj-F16.gguf",
                mmprojSizeBytes = 668_227_264L,
            ),
            CatalogModel(
                id = "qwen3.5-4b",
                title = "Qwen3.5 4B",
                family = "Qwen3.5",
                paramsLabel = "4B · Q4_K_M",
                groupKey = "qwen3.5-4b",
                quantLabel = "Q4_K_M",
                publisher = "Unsloth",
                descriptionRes = R.string.catalog_desc_qwen35_4b,
                fileName = "Qwen3.5-4B-Q4_K_M.gguf",
                url = "https://huggingface.co/unsloth/Qwen3.5-4B-GGUF/resolve/main/Qwen3.5-4B-Q4_K_M.gguf",
                sizeBytes = 2_740_937_888L,
                mmprojFileName = "mmproj-F16.gguf",
                mmprojUrl = "https://huggingface.co/unsloth/Qwen3.5-4B-GGUF/resolve/main/mmproj-F16.gguf",
                mmprojSizeBytes = 672_423_616L,
            ),
            CatalogModel(
                id = "qwen3.5-9b",
                title = "Qwen3.5 9B",
                family = "Qwen3.5",
                paramsLabel = "9B · Q4_K_M",
                groupKey = "qwen3.5-9b",
                quantLabel = "Q4_K_M",
                publisher = "Unsloth",
                descriptionRes = R.string.catalog_desc_qwen35_9b,
                fileName = "Qwen3.5-9B-Q4_K_M.gguf",
                url = "https://huggingface.co/unsloth/Qwen3.5-9B-GGUF/resolve/main/Qwen3.5-9B-Q4_K_M.gguf",
                sizeBytes = 5_680_522_464L,
                mmprojFileName = "mmproj-F16.gguf",
                mmprojUrl = "https://huggingface.co/unsloth/Qwen3.5-9B-GGUF/resolve/main/mmproj-F16.gguf",
                mmprojSizeBytes = 918_166_080L,
            ),
            // ---- Gemma 4 (Unsloth) ----
            CatalogModel(
                id = "gemma4-e2b",
                title = "Gemma 4 E2B",
                family = "Gemma 4",
                paramsLabel = "E2B · Q4_K_M",
                groupKey = "gemma4-e2b",
                quantLabel = "Q4_K_M",
                publisher = "Unsloth",
                descriptionRes = R.string.catalog_desc_gemma4_e2b,
                fileName = "gemma-4-E2B-it-Q4_K_M.gguf",
                url = "https://huggingface.co/unsloth/gemma-4-E2B-it-GGUF/resolve/main/gemma-4-E2B-it-Q4_K_M.gguf",
                sizeBytes = 3_106_738_272L,
                mmprojFileName = "mmproj-F16.gguf",
                mmprojUrl = "https://huggingface.co/unsloth/gemma-4-E2B-it-GGUF/resolve/main/mmproj-F16.gguf",
                mmprojSizeBytes = 985_654_080L,
            ),
            CatalogModel(
                id = "gemma4-e4b",
                title = "Gemma 4 E4B",
                family = "Gemma 4",
                paramsLabel = "E4B · Q4_K_M",
                groupKey = "gemma4-e4b",
                quantLabel = "Q4_K_M",
                publisher = "Unsloth",
                descriptionRes = R.string.catalog_desc_gemma4_e4b,
                fileName = "gemma-4-E4B-it-Q4_K_M.gguf",
                url = "https://huggingface.co/unsloth/gemma-4-E4B-it-GGUF/resolve/main/gemma-4-E4B-it-Q4_K_M.gguf",
                sizeBytes = 4_977_171_584L,
                mmprojFileName = "mmproj-F16.gguf",
                mmprojUrl = "https://huggingface.co/unsloth/gemma-4-E4B-it-GGUF/resolve/main/mmproj-F16.gguf",
                mmprojSizeBytes = 990_372_672L,
            ),
            CatalogModel(
                id = "gemma4-12b",
                title = "Gemma 4 12B",
                family = "Gemma 4",
                paramsLabel = "12B · Q4_K_M",
                groupKey = "gemma4-12b",
                quantLabel = "Q4_K_M",
                publisher = "Unsloth",
                descriptionRes = R.string.catalog_desc_gemma4_12b,
                fileName = "gemma-4-12b-it-Q4_K_M.gguf",
                url = "https://huggingface.co/unsloth/gemma-4-12b-it-GGUF/resolve/main/gemma-4-12b-it-Q4_K_M.gguf",
                sizeBytes = 7_121_861_440L,
                mmprojFileName = "mmproj-F16.gguf",
                mmprojUrl = "https://huggingface.co/unsloth/gemma-4-12b-it-GGUF/resolve/main/mmproj-F16.gguf",
                mmprojSizeBytes = 175_115_840L,
            ),
            // ---- MiniCPM5 (official OpenBMB; no Unsloth GGUFs) ----
            CatalogModel(
                id = "minicpm5-1b",
                title = "MiniCPM5 1B",
                family = "MiniCPM5",
                paramsLabel = "1B · Q4_K_M",
                groupKey = "minicpm5-1b",
                quantLabel = "Q4_K_M",
                publisher = "OpenBMB",
                descriptionRes = R.string.catalog_desc_minicpm5_1b,
                fileName = "MiniCPM5-1B-Q4_K_M.gguf",
                url = "https://huggingface.co/openbmb/MiniCPM5-1B-GGUF/resolve/main/MiniCPM5-1B-Q4_K_M.gguf",
                sizeBytes = 688_065_920L,
            ),
            CatalogModel(
                id = "minicpm5-2b",
                title = "MiniCPM5 2B",
                family = "MiniCPM5",
                paramsLabel = "2B · Q4_K_M",
                groupKey = "minicpm5-2b",
                quantLabel = "Q4_K_M",
                publisher = "OpenBMB",
                descriptionRes = R.string.catalog_desc_minicpm5_2b,
                fileName = "MiniCPM5-2B-Q4_K_M.gguf",
                url = "https://huggingface.co/openbmb/MiniCPM5-2B-GGUF/resolve/main/MiniCPM5-2B-Q4_K_M.gguf",
                sizeBytes = 1_561_318_368L,
            ),
            // ---- SmolLM3 (Unsloth) ----
            CatalogModel(
                id = "smollm3-3b",
                title = "SmolLM3 3B",
                family = "SmolLM3",
                paramsLabel = "3B · Q4_K_M",
                groupKey = "smollm3-3b",
                quantLabel = "Q4_K_M",
                publisher = "Unsloth",
                descriptionRes = R.string.catalog_desc_smollm3_3b,
                fileName = "SmolLM3-3B-Q4_K_M.gguf",
                url = "https://huggingface.co/unsloth/SmolLM3-3B-GGUF/resolve/main/SmolLM3-3B-Q4_K_M.gguf",
                sizeBytes = 1_915_306_528L,
            ),
            // ---- Llama 3.2 ----
            CatalogModel(
                id = "llama-3.2-1b",
                title = "Llama 3.2 1B Instruct",
                family = "Llama 3.2",
                paramsLabel = "1.2B · Q4_K_M",
                groupKey = "llama-3.2-1b",
                quantLabel = "Q4_K_M",
                publisher = "Unsloth",
                descriptionRes = R.string.catalog_desc_llama_3_2_1b,
                fileName = "Llama-3.2-1B-Instruct-Q4_K_M.gguf",
                url = "https://huggingface.co/unsloth/Llama-3.2-1B-Instruct-GGUF/resolve/main/Llama-3.2-1B-Instruct-Q4_K_M.gguf",
                sizeBytes = 807_694_368L,
            ),
            CatalogModel(
                id = "llama-3.2-3b",
                title = "Llama 3.2 3B Instruct",
                family = "Llama 3.2",
                paramsLabel = "3.2B · Q4_K_M",
                groupKey = "llama-3.2-3b",
                quantLabel = "Q4_K_M",
                publisher = "Unsloth",
                descriptionRes = R.string.catalog_desc_llama_3_2_3b,
                fileName = "Llama-3.2-3B-Instruct-Q4_K_M.gguf",
                url = "https://huggingface.co/unsloth/Llama-3.2-3B-Instruct-GGUF/resolve/main/Llama-3.2-3B-Instruct-Q4_K_M.gguf",
                sizeBytes = 2_019_377_600L,
            ),
            CatalogModel(
                id = "llama-3.2-11b-vision",
                title = "Llama 3.2 11B Vision Instruct",
                family = "Llama 3.2",
                paramsLabel = "11B · Q4_K_M",
                groupKey = "llama-3.2-11b-vision",
                quantLabel = "Q4_K_M",
                publisher = "leafspark",
                descriptionRes = R.string.catalog_desc_llama_3_2_11b_vision,
                fileName = "Llama-3.2-11B-Vision-Instruct.Q4_K_M.gguf",
                url = "https://huggingface.co/leafspark/Llama-3.2-11B-Vision-Instruct-GGUF/resolve/main/Llama-3.2-11B-Vision-Instruct.Q4_K_M.gguf",
                sizeBytes = 5_963_057_216L,
                mmprojFileName = "Llama-3.2-11B-Vision-Instruct-mmproj.f16.gguf",
                mmprojUrl = "https://huggingface.co/leafspark/Llama-3.2-11B-Vision-Instruct-GGUF/resolve/main/Llama-3.2-11B-Vision-Instruct-mmproj.f16.gguf",
                mmprojSizeBytes = 1_938_763_584L,
            ),
        )

        /**
         * Curated audio.cpp packages. Weights are the audio.cpp project's own
         * GGUF conversions (`audio-cpp/audio.cpp-gguf`) of the official model
         * releases — generic whisper.cpp/llama.cpp GGUFs are not loadable by
         * audio.cpp loaders. Only entries whose model license permits
         * redistribution are listed (per upstream `docs/model_licenses.md` at
         * the pinned commit); sizes are the exact HF listing byte sizes.
         */
        val AUDIO_CATALOG: List<AudioCatalogModel> = listOf(
            AudioCatalogModel(
                id = "moonshine-small",
                title = "Moonshine Streaming Small",
                family = "moonshine_asr",
                task = AudioTask.ASR,
                descriptionRes = R.string.catalog_desc_moonshine_small,
                files = listOf(
                    AudioFileEntry(
                        fileName = "moonshine-streaming-small-q8_0.gguf",
                        url = "https://huggingface.co/audio-cpp/audio.cpp-gguf/resolve/main/" +
                            "Moonshine-Streaming-GGUF/moonshine-streaming-small-q8_0.gguf",
                        sizeBytes = 300_622_464L,
                    ),
                ),
                license = "MIT (moonshine-ai/moonshine-streaming-small)",
                publisher = "moonshine-ai",
            ),
            AudioCatalogModel(
                id = "parakeet-tdt",
                title = "Parakeet-TDT 0.6B v3",
                family = "parakeet_tdt",
                task = AudioTask.ASR,
                descriptionRes = R.string.catalog_desc_parakeet_tdt,
                files = listOf(
                    AudioFileEntry(
                        fileName = "parakeet-tdt-0.6b-v3-q8_0.gguf",
                        url = "https://huggingface.co/audio-cpp/audio.cpp-gguf/resolve/main/" +
                            "Parakeet-TDT-0.6B-v3-GGUF/parakeet-tdt-0.6b-v3-q8_0.gguf",
                        sizeBytes = 915_735_472L,
                    ),
                ),
                license = "CC-BY-4.0 (nvidia/parakeet-tdt-0.6b-v3); attribution required",
                publisher = "NVIDIA",
            ),
            AudioCatalogModel(
                id = "pocket-tts-small",
                title = "PocketTTS Small 18M",
                family = "pocket_tts_small",
                task = AudioTask.TTS,
                descriptionRes = R.string.catalog_desc_pocket_tts_small,
                files = listOf(
                    AudioFileEntry(
                        fileName = "english-18m-refl-f32.gguf",
                        url = "https://huggingface.co/audio-cpp/audio.cpp-gguf/resolve/main/" +
                            "PocketTTS-Small-GGUF/english-18m-refl/english-18m-refl-f32.gguf",
                        sizeBytes = 111_809_536L,
                    ),
                    AudioFileEntry(
                        fileName = "embeddings/alba.safetensors",
                        url = "https://huggingface.co/audio-cpp/audio.cpp-gguf/resolve/main/" +
                            "PocketTTS-Small-GGUF/english-18m-refl/embeddings/alba.safetensors",
                        sizeBytes = 4_163_992L,
                    ),
                ),
                license = "CC-BY-4.0 (kyutai/pocket-tts); attribution required",
                publisher = "Kyutai",
            ),
        )

        /**
         * Curated stable-diffusion.cpp packages. v1 ships one phone-feasible
         * checkpoint class: Stable Diffusion v1.5 as an all-in-one safetensors
         * (diffusion + CLIP text encoder + VAE in a single file, loaded via
         * `model_path`). The size is the exact byte size from the Hugging Face
         * listing. Larger SDXL/FLUX-class checkpoints stay out of the catalog
         * until on-device measurements show they fit the memory budget.
         */
        val SD_CATALOG: List<SdCatalogModel> = listOf(
            SdCatalogModel(
                id = "sd15-pruned-emaonly",
                title = "Stable Diffusion v1.5",
                family = "Stable Diffusion 1.5",
                descriptionRes = R.string.catalog_desc_sd15_pruned_emaonly,
                files = listOf(
                    SdFileEntry(
                        fileName = "v1-5-pruned-emaonly.safetensors",
                        url = "https://huggingface.co/stable-diffusion-v1-5/" +
                            "stable-diffusion-v1-5/resolve/main/v1-5-pruned-emaonly.safetensors",
                        sizeBytes = 4_265_146_304L,
                        role = SdFileRole.MODEL,
                    ),
                ),
                license = "CreativeML Open RAIL-M (stable-diffusion-v1-5/stable-diffusion-v1-5)",
                defaultSteps = 20,
                defaultCfg = 7.0f,
                defaultSamplerWire = "euler_a",
                publisher = "stable-diffusion-v1-5",
            ),
        )
    }
}
