package com.lwwzh.edgemind.core.inference

import android.content.Context
import android.util.Log
import com.lwwzh.edgemind.R
import com.lwwzh.edgemind.core.localizedString
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.random.Random

/**
 * [SdEngine] backed by the pinned stable-diffusion.cpp submodule via JNI
 * (libedgemind_sd). Mirrors [JniAudioEngine]: all native generation calls
 * run on a single-threaded dispatcher because sd contexts must not generate
 * concurrently, and the engine lives at application scope so
 * navigation/rotation never reloads the model.
 *
 * Progress is polled: the native progress callback only stores atomics, and
 * the collecting coroutine reads them via [nativeProgress] while the
 * blocking native call runs in [nativeScope].
 */
class JniSdEngine(context: Context) : SdEngine {

    private val appContext: Context = context.applicationContext

    private val _state = MutableStateFlow<SdEngineState>(SdEngineState.Uninitialized)
    override val state: StateFlow<SdEngineState> = _state.asStateFlow()

    @OptIn(ExperimentalCoroutinesApi::class)
    private val nativeDispatcher = Dispatchers.IO.limitedParallelism(1)
    private val nativeScope = CoroutineScope(nativeDispatcher + SupervisorJob())

    @Volatile
    private var nativeReady = false

    @Volatile
    private var threadCount: Int = 0

    init {
        nativeScope.launch {
            _state.value = SdEngineState.Initializing
            try {
                System.loadLibrary(LIB_NAME)
                val rc = nativeInit()
                check(rc == 0) { appContext.localizedString(R.string.error_sd_init_failed, rc) }
                nativeReady = true
                _state.value = SdEngineState.Ready
                Log.i(TAG, "stable-diffusion.cpp backend initialised")
            } catch (t: Throwable) {
                Log.e(TAG, "Failed to initialise stable-diffusion.cpp backend", t)
                _state.value = SdEngineState.Error(
                    appContext.localizedString(R.string.error_image_engine_failed_to_load, t.message)
                )
            }
        }
    }

    override suspend fun loadModel(spec: SdModelSpec, threadCount: Int) {
        withContext(nativeDispatcher) {
            check(nativeReady) { appContext.localizedString(R.string.error_sd_backend_not_initialised) }
            val primary = spec.primaryPath
                ?: throw IllegalArgumentException(appContext.localizedString(R.string.error_image_model_spec_no_weights))
            for (path in spec.allPaths()) {
                val file = File(path)
                require(file.isFile && file.canRead()) {
                    appContext.localizedString(R.string.error_image_model_file_not_readable, file.name)
                }
            }

            _state.value = SdEngineState.Loading(primary)
            this@JniSdEngine.threadCount =
                if (threadCount > 0) threadCount else defaultThreadCount()
            val rc = nativeLoad(
                spec.modelPath,
                spec.diffusionModelPath,
                spec.clipLPath,
                spec.clipGPath,
                spec.vaePath,
                spec.taesdPath,
                this@JniSdEngine.threadCount,
            )
            if (rc != 0) {
                val detail = nativeLastError().orEmpty()
                val base = appContext.localizedString(R.string.error_image_model_load_failed, rc)
                val message = if (detail.isBlank()) base else "$base $detail"
                _state.value = SdEngineState.Error(message)
                throw IllegalStateException(message)
            }
            val info = parseModelInfo(
                nativeModelInfo(),
                spec.allPaths().sumOf { File(it).length() },
            )
            _state.value = SdEngineState.Loaded(primary, info)
            Log.i(TAG, "Loaded image model ${info.modelDescription} (${info.libraryVersion})")
        }
    }

    override suspend fun unloadModel() {
        withContext(nativeDispatcher) {
            if (nativeReady) {
                nativeUnload()
            }
            if (_state.value is SdEngineState.Loaded || _state.value is SdEngineState.Loading ||
                _state.value is SdEngineState.Error
            ) {
                _state.value = if (nativeReady) SdEngineState.Ready else SdEngineState.Uninitialized
            }
        }
    }

    override fun generate(request: SdGenerationRequest): Flow<SdGenerationProgress> = flow {
        val normalized = request.normalized()
        require(normalized.prompt.isNotEmpty()) { appContext.localizedString(R.string.error_image_prompt_empty) }
        if (_state.value !is SdEngineState.Loaded) {
            throw IllegalStateException(appContext.localizedString(R.string.error_no_image_model_loaded))
        }
        check(nativeReady) { appContext.localizedString(R.string.error_sd_backend_not_initialised) }

        // Resolve the seed here so the result can report (and reproduce) it.
        val seed = normalized.seed ?: Random.Default.nextLong(Long.MAX_VALUE)
        val effective = normalized.copy(seed = seed)

        val generation = nativeScope.async {
            nativeGenerate(
                effective.prompt,
                effective.negativePrompt,
                effective.width,
                effective.height,
                effective.steps,
                effective.cfgScale,
                seed,
                effective.sampler.wire,
            )
        }
        try {
            while (!generation.isCompleted) {
                val progress = nativeProgress()
                val total = progress.getOrElse(2) { 0f }.toInt()
                if (total > 0) {
                    emit(
                        SdGenerationProgress.Step(
                            fraction = progress.getOrElse(0) { 0f }.coerceIn(0f, 1f),
                            step = progress.getOrElse(1) { 0f }.toInt(),
                            totalSteps = total,
                        )
                    )
                }
                delay(PROGRESS_POLL_MS)
            }
            val rgb = generation.await()
                ?: throw IllegalStateException(nativeError(appContext.localizedString(R.string.error_image_generation_failed)))
            val width = nativeGeneratedWidth()
            val height = nativeGeneratedHeight()
            check(width > 0 && height > 0 && rgb.size == width * height * CHANNELS) {
                appContext.localizedString(R.string.error_sd_unexpected_dimensions)
            }
            emit(
                SdGenerationProgress.Done(
                    SdGeneratedImage(
                        rgb = rgb,
                        width = width,
                        height = height,
                        seed = seed,
                        request = effective,
                    )
                )
            )
        } catch (e: CancellationException) {
            requestStop()
            throw e
        }
    }

    override fun requestStop() {
        if (nativeReady) {
            runCatching { nativeRequestStop() }
        }
    }

    private fun nativeError(fallback: String): String {
        val detail = runCatching { nativeLastError() }.getOrNull().orEmpty()
        return if (detail.isBlank()) fallback else "$fallback: $detail"
    }

    private fun defaultThreadCount(): Int {
        val cores = Runtime.getRuntime().availableProcessors()
        // Leave one core for the UI/system, matching JniLlamaEngine.
        return (cores - 1).coerceIn(2, 8)
    }

    private fun parseModelInfo(raw: String?, sizeBytes: Long): SdModelInfo {
        val parts = raw?.split('\u001F') ?: emptyList()
        return SdModelInfo(
            libraryVersion = parts.getOrElse(0) { "" }.ifBlank { "?" },
            modelDescription = parts.getOrElse(1) { "" }.ifBlank { appContext.localizedString(R.string.model_info_image_fallback) },
            sizeBytes = sizeBytes,
        )
    }

    // ---- JNI (implemented in app/src/main/cpp/jni_sd.cpp) ----

    private external fun nativeInit(): Int

    private external fun nativeLoad(
        modelPath: String?,
        diffusionModelPath: String?,
        clipLPath: String?,
        clipGPath: String?,
        vaePath: String?,
        taesdPath: String?,
        threads: Int,
    ): Int

    private external fun nativeModelInfo(): String?

    private external fun nativeUnload()

    private external fun nativeProgress(): FloatArray

    private external fun nativeGeneratedWidth(): Int

    private external fun nativeGeneratedHeight(): Int

    private external fun nativeGenerate(
        prompt: String,
        negativePrompt: String,
        width: Int,
        height: Int,
        steps: Int,
        cfgScale: Float,
        seed: Long,
        method: String,
    ): ByteArray?

    private external fun nativeLastError(): String?

    private external fun nativeRequestStop()

    companion object {
        private const val TAG = "JniSdEngine"
        private const val LIB_NAME = "edgemind_sd"
        private const val CHANNELS = 3

        /** Progress poll cadence while a generation runs (~7 Hz is plenty for a bar). */
        private const val PROGRESS_POLL_MS = 150L
    }
}
