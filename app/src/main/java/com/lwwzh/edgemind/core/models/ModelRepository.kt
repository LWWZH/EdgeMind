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
    val paramsLabel: String,
    val description: String,
    val fileName: String,
    val url: String,
    /** Advertised size in bytes (from the repository listing); informational only. */
    val sizeBytes: Long,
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
        val files = modelsDir.listFiles { f -> f.isFile && f.name.endsWith(".gguf", ignoreCase = true) }
            ?.sortedByDescending { it.lastModified() }
            ?: emptyList()
        _localModels.value = files.map { LocalModel(name = it.name, file = it, sizeBytes = it.length()) }
    }

    fun isDownloaded(catalog: CatalogModel): Boolean =
        File(modelsDir, catalog.fileName).isFile

    fun download(catalog: CatalogModel) {
        if (jobs[catalog.id]?.isActive == true) return
        _downloads.update { it + (catalog.id to DownloadState.Idle) }
        val job = scope.launch {
            try {
                downloadInternal(catalog)
                _downloads.update { it + (catalog.id to DownloadState.Idle) }
                refreshLocalModels()
            } catch (e: CancellationException) {
                _downloads.update { it + (catalog.id to DownloadState.Idle) }
                throw e
            } catch (e: Throwable) {
                _downloads.update { it + (catalog.id to DownloadState.Failed(e.message ?: "Download failed")) }
            } finally {
                jobs.remove(catalog.id)
            }
        }
        jobs[catalog.id] = job
    }

    fun cancelDownload(catalogId: String) {
        jobs[catalogId]?.cancel()
        jobs.remove(catalogId)
    }

    private fun downloadInternal(catalog: CatalogModel) {
        val target = File(modelsDir, catalog.fileName)
        val part = File(modelsDir, catalog.fileName + ".part")
        val resumeFrom = if (part.isFile) part.length() else 0L

        val requestBuilder = Request.Builder().url(catalog.url).header("User-Agent", "EdgeMind/1.0")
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
                downloadInternal(catalog)
                return
            }
            throw IOException("HTTP ${response.code} while downloading ${catalog.fileName}")
        }
        val body = response.body ?: run {
            response.close()
            throw IOException("Empty response while downloading ${catalog.fileName}")
        }
        val append = response.code == 206 && resumeFrom > 0
        val total = resumeFrom + body.contentLength().coerceAtLeast(0L)
        var downloaded = if (append) resumeFrom else 0L
        _downloads.update { it + (catalog.id to DownloadState.Running(downloaded, total)) }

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
                        state + (catalog.id to DownloadState.Running(downloaded, total))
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

        /** Curated, license-friendly starter catalog. Sizes verified against HF listings. */
        val CATALOG: List<CatalogModel> = listOf(
            CatalogModel(
                id = "llama-3.2-1b-q4_k_m",
                title = "Llama 3.2 1B Instruct",
                paramsLabel = "1.2B · Q4_K_M",
                description = "Meta's smallest Llama 3.2. Fastest to download; good for trying EdgeMind.",
                fileName = "Llama-3.2-1B-Instruct-Q4_K_M.gguf",
                url = "https://huggingface.co/bartowski/Llama-3.2-1B-Instruct-GGUF/resolve/main/Llama-3.2-1B-Instruct-Q4_K_M.gguf",
                sizeBytes = 807_694_464L,
            ),
            CatalogModel(
                id = "qwen2.5-1.5b-q4_k_m",
                title = "Qwen2.5 1.5B Instruct",
                paramsLabel = "1.5B · Q4_K_M",
                description = "Strong multilingual chat model. Recommended starting point.",
                fileName = "qwen2.5-1.5b-instruct-q4_k_m.gguf",
                url = "https://huggingface.co/Qwen/Qwen2.5-1.5B-Instruct-GGUF/resolve/main/qwen2.5-1.5b-instruct-q4_k_m.gguf",
                sizeBytes = 1_117_320_736L,
            ),
            CatalogModel(
                id = "smollm2-1.7b-q4_k_m",
                title = "SmolLM2 1.7B Instruct",
                paramsLabel = "1.7B · Q4_K_M",
                description = "Hugging Face's on-device-focused SmolLM2, Apache-2.0.",
                fileName = "smollm2-1.7b-instruct-q4_k_m.gguf",
                url = "https://huggingface.co/HuggingFaceTB/SmolLM2-1.7B-Instruct-GGUF/resolve/main/smollm2-1.7b-instruct-q4_k_m.gguf",
                sizeBytes = 1_055_609_536L,
            ),
            CatalogModel(
                id = "qwen2.5-3b-q4_k_m",
                title = "Qwen2.5 3B Instruct",
                paramsLabel = "3.1B · Q4_K_M",
                description = "Noticeably smarter. Needs roughly 4 GB free RAM; best on 8 GB+ devices.",
                fileName = "qwen2.5-3b-instruct-q4_k_m.gguf",
                url = "https://huggingface.co/Qwen/Qwen2.5-3B-Instruct-GGUF/resolve/main/qwen2.5-3b-instruct-q4_k_m.gguf",
                sizeBytes = 2_104_932_768L,
            ),
        )
    }
}
