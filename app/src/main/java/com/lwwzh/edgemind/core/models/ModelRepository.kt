package com.lwwzh.edgemind.core.models

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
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
) {
    val path: String get() = file.absolutePath
}

data class CatalogModel(
    val id: String,
    val title: String,
    val family: String,
    val paramsLabel: String,
    val description: String,
    val fileName: String,
    val url: String,
    /** Advertised size in bytes (from the repository listing); informational only. */
    val sizeBytes: Long,
    /** Vision/audio projector (mmproj) companion file, when the model supports media input. */
    val mmprojFileName: String? = null,
    val mmprojUrl: String? = null,
    val mmprojSizeBytes: Long = 0L,
)

sealed interface DownloadState {
    data object Idle : DownloadState
    data class Running(val downloadedBytes: Long, val totalBytes: Long) : DownloadState {
        val fraction: Float get() = if (totalBytes > 0) downloadedBytes.toFloat() / totalBytes else 0f
    }
    data class Failed(val message: String) : DownloadState
}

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

    fun refreshLocalModels() {
        val files = modelsDir.listFiles { f ->
            f.isFile && f.name.endsWith(".gguf", ignoreCase = true) &&
                !f.name.contains("mmproj", ignoreCase = true)
        }?.sortedByDescending { it.lastModified() } ?: emptyList()
        _localModels.value = files.map { LocalModel(name = it.name, file = it, sizeBytes = it.length()) }
    }

    fun isDownloaded(catalog: CatalogModel): Boolean =
        File(modelsDir, catalog.fileName).isFile

    fun isProjectorDownloaded(catalog: CatalogModel): Boolean =
        projectorFile(catalog) != null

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
                _downloads.update { it + (key to DownloadState.Failed(e.message ?: "Download failed")) }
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
        val target = File(modelsDir, fileName)
        val part = File(modelsDir, fileName + ".part")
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
                downloadInternal(key, fileName, url)
                return
            }
            throw IOException("HTTP ${response.code} while downloading $fileName")
        }
        val body = response.body ?: run {
            response.close()
            throw IOException("Empty response while downloading $fileName")
        }
        val append = response.code == 206 && resumeFrom > 0
        val total = resumeFrom + body.contentLength().coerceAtLeast(0L)
        var downloaded = if (append) resumeFrom else 0L
        _downloads.update { it + (key to DownloadState.Running(downloaded, total)) }

        body.byteStream().use { input ->
            part.parentFile?.mkdirs()
            FileOutputStream(part, append).use { output ->
                val buffer = ByteArray(64 * 1024)
                while (true) {
                    val read = input.read(buffer)
                    if (read < 0) break
                    output.write(buffer, 0, read)
                    downloaded += read
                    _downloads.update { state ->
                        state + (key to DownloadState.Running(downloaded, total))
                    }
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
        } ?: throw IOException("Could not open the selected file")
        if (target.exists()) target.delete()
        temp.renameTo(target)
        refreshLocalModels()
        target
    }

    fun deleteLocalModel(model: LocalModel) {
        runCatching { model.file.delete() }
        refreshLocalModels()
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
                description = "Smallest Qwen3.5. Very fast; fits any modern phone.",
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
                description = "Good everyday balance of speed and quality.",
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
                description = "Noticeably smarter. Needs roughly 6 GB free RAM.",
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
                description = "Largest Qwen3.5. Flagship phones only (12 GB+ RAM); slow to load and generate.",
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
                description = "Google's efficient Gemma 4 (effective ~2.3B). The GGUF also carries vision weights, hence the larger file.",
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
                description = "Larger Gemma 4 (effective ~4.5B). Needs roughly 8 GB free RAM.",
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
                description = "Full-size Gemma 4. Large download; flagship phones with 12 GB+ RAM only.",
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
                description = "OpenBMB's compact MiniCPM5. Fastest MiniCPM; ideal for low-RAM phones.",
                fileName = "MiniCPM5-1B-Q4_K_M.gguf",
                url = "https://huggingface.co/openbmb/MiniCPM5-1B-GGUF/resolve/main/MiniCPM5-1B-Q4_K_M.gguf",
                sizeBytes = 688_065_920L,
            ),
            CatalogModel(
                id = "minicpm5-2b",
                title = "MiniCPM5 2B",
                family = "MiniCPM5",
                paramsLabel = "2B · Q4_K_M",
                description = "Official OpenBMB GGUF. Strong small-model chat quality.",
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
                description = "Hugging Face's SmolLM3. Good reasoning for its size; needs roughly 6 GB free RAM.",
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
                description = "Meta's smallest Llama 3.2 (Unsloth quant). Fastest way to try EdgeMind.",
                fileName = "Llama-3.2-1B-Instruct-Q4_K_M.gguf",
                url = "https://huggingface.co/unsloth/Llama-3.2-1B-Instruct-GGUF/resolve/main/Llama-3.2-1B-Instruct-Q4_K_M.gguf",
                sizeBytes = 807_694_368L,
            ),
            CatalogModel(
                id = "llama-3.2-3b",
                title = "Llama 3.2 3B Instruct",
                family = "Llama 3.2",
                paramsLabel = "3.2B · Q4_K_M",
                description = "Meta's Llama 3.2 3B (Unsloth quant). Needs roughly 6 GB free RAM.",
                fileName = "Llama-3.2-3B-Instruct-Q4_K_M.gguf",
                url = "https://huggingface.co/unsloth/Llama-3.2-3B-Instruct-GGUF/resolve/main/Llama-3.2-3B-Instruct-Q4_K_M.gguf",
                sizeBytes = 2_019_377_600L,
            ),
            CatalogModel(
                id = "llama-3.2-11b-vision",
                title = "Llama 3.2 11B Vision Instruct",
                family = "Llama 3.2",
                paramsLabel = "11B · Q4_K_M",
                description = "Vision model run in text mode (community GGUF conversion; no Unsloth/official public GGUF). Largest download; needs 12 GB+ RAM.",
                fileName = "Llama-3.2-11B-Vision-Instruct.Q4_K_M.gguf",
                url = "https://huggingface.co/leafspark/Llama-3.2-11B-Vision-Instruct-GGUF/resolve/main/Llama-3.2-11B-Vision-Instruct.Q4_K_M.gguf",
                sizeBytes = 5_963_057_216L,
                mmprojFileName = "Llama-3.2-11B-Vision-Instruct-mmproj.f16.gguf",
                mmprojUrl = "https://huggingface.co/leafspark/Llama-3.2-11B-Vision-Instruct-GGUF/resolve/main/Llama-3.2-11B-Vision-Instruct-mmproj.f16.gguf",
                mmprojSizeBytes = 1_938_763_584L,
            ),
        )
    }
}
