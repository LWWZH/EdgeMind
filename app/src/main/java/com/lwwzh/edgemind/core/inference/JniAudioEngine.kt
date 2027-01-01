package com.lwwzh.edgemind.core.inference

import android.content.Context
import android.util.Log
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

/**
 * [AudioEngine] backed by the pinned audio.cpp submodule via JNI
 * (libedgemind_audio wrapping libaudiocpp).
 *
 * Mirrors [JniLlamaEngine]: all native calls run on a single-threaded dispatcher
 * because audio contexts are not thread-safe, and the engine lives at
 * application scope so navigation/rotation never reloads the model.
 */
class JniAudioEngine(context: Context) : AudioEngine {

    private val _state = MutableStateFlow<AudioEngineState>(AudioEngineState.Uninitialized)
    override val state: StateFlow<AudioEngineState> = _state.asStateFlow()

    @OptIn(ExperimentalCoroutinesApi::class)
    private val nativeDispatcher = Dispatchers.IO.limitedParallelism(1)
    private val nativeScope = CoroutineScope(nativeDispatcher + SupervisorJob())

    @Volatile
    private var nativeReady = false

    @Volatile
    private var threadCount: Int = 0

    init {
        nativeScope.launch {
            _state.value = AudioEngineState.Initializing
            try {
                System.loadLibrary(LIB_NAME)
                val rc = nativeInit()
                check(rc == 0) { "audio.cpp ABI check failed (rc=$rc)" }
                nativeReady = true
                _state.value = AudioEngineState.Ready
                Log.i(TAG, "audio.cpp backend initialised")
            } catch (t: Throwable) {
                Log.e(TAG, "Failed to initialise audio.cpp backend", t)
                _state.value = AudioEngineState.Error(
                    "Speech engine failed to load (${t.message}). " +
                        "This build targets arm64-v8a devices only."
                )
            }
        }
    }

    override suspend fun loadModel(modelPath: String, familyHint: String?, threadCount: Int) {
        withContext(nativeDispatcher) {
            check(nativeReady) { "audio.cpp backend is not initialised" }
            val file = File(modelPath)
            require(file.isFile && file.canRead()) { "Audio model file is not readable: $modelPath" }

            _state.value = AudioEngineState.Loading(modelPath)
            this@JniAudioEngine.threadCount =
                if (threadCount > 0) threadCount else defaultThreadCount()
            val rc = nativeLoad(modelPath, this@JniAudioEngine.threadCount, familyHint)
            if (rc != 0) {
                val detail = nativeLastError().orEmpty()
                val message = buildString {
                    append("Failed to load the speech model (native error $rc). ")
                    append("The file may be corrupt or not an audio.cpp package for this build.")
                    if (detail.isNotBlank()) append(" ").append(detail)
                }
                _state.value = AudioEngineState.Error(message)
                throw IllegalStateException(message)
            }
            val info = parseModelInfo(nativeModelInfo(), file.length())
            _state.value = AudioEngineState.Loaded(modelPath, info)
            Log.i(TAG, "Loaded ${info.family} (${info.description}, asr=${info.supportsAsr}, tts=${info.supportsTts})")
        }
    }

    override suspend fun unloadModel() {
        withContext(nativeDispatcher) {
            if (nativeReady) {
                nativeUnload()
            }
            if (_state.value is AudioEngineState.Loaded || _state.value is AudioEngineState.Loading ||
                _state.value is AudioEngineState.Error
            ) {
                _state.value = if (nativeReady) AudioEngineState.Ready else AudioEngineState.Uninitialized
            }
        }
    }

    override suspend fun transcribe(
        samples: FloatArray,
        sampleRate: Int,
        params: TranscriptionParams,
    ): TranscriptionResult {
        require(samples.isNotEmpty()) { "No audio samples to transcribe" }
        require(sampleRate > 0) { "Invalid sample rate: $sampleRate" }
        return withContext(nativeDispatcher) {
            val info = (_state.value as? AudioEngineState.Loaded)?.info
                ?: throw IllegalStateException("No speech model is loaded")
            check(info.supportsAsr) { "The loaded speech model cannot transcribe audio" }
            val language = params.normalized().language
            val raw = nativeTranscribe(samples, sampleRate, language)
                ?: throw IllegalStateException(nativeError("Transcription failed"))
            val parts = raw.split('\u001F')
            TranscriptionResult(
                text = parts.getOrElse(0) { "" },
                language = parts.getOrElse(1) { "" }.ifBlank { null },
            )
        }
    }

    override fun synthesize(text: String, params: SynthesisParams): Flow<AudioChunk> = flow {
        require(text.isNotBlank()) { "No text to speak" }
        val normalized = params.normalized()
        val info = (_state.value as? AudioEngineState.Loaded)?.info
            ?: throw IllegalStateException("No speech model is loaded")
        check(info.supportsTts) { "The loaded speech model cannot speak" }
        // Materialise the whole utterance natively first, then stream it to the
        // caller in bounded chunks so playback can start while we hand PCM over.
        val samples = try {
            nativeSynthesize(text, normalized.voiceId, normalized.speed)
                ?: throw IllegalStateException(nativeError("Speech synthesis failed"))
        } catch (e: CancellationException) {
            requestStop()
            throw e
        }
        val rate = nativeSynthesizeRate()
        check(rate > 0) { nativeError("Speech synthesis returned no sample rate") }
        currentCoroutineContext().ensureActive()
        var offset = 0
        while (offset < samples.size) {
            currentCoroutineContext().ensureActive()
            val end = minOf(offset + CHUNK_FRAMES, samples.size)
            emit(AudioChunk(samples.copyOfRange(offset, end), rate))
            offset = end
        }
    }.flowOn(nativeDispatcher)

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

    private fun parseModelInfo(raw: String?, sizeBytes: Long): AudioModelInfo {
        val parts = raw?.split('\u001F') ?: emptyList()
        fun part(index: Int) = parts.getOrElse(index) { "" }
        return AudioModelInfo(
            description = part(0).ifBlank { "Audio model" },
            family = part(1).ifBlank { "unknown" },
            supportsAsr = part(2) == "1",
            supportsTts = part(3) == "1",
            supportsTimestamps = part(4) == "1",
            languages = part(5).split(',').map { it.trim() }.filter { it.isNotEmpty() },
            abiVersion = part(6).ifBlank { "?" },
            buildVersion = part(7).ifBlank { "?" },
            sizeBytes = sizeBytes,
        )
    }

    // ---- JNI (implemented in app/src/main/cpp/jni_audio.cpp) ----

    private external fun nativeInit(): Int

    private external fun nativeLoad(modelPath: String, threads: Int, familyHint: String?): Int

    private external fun nativeModelInfo(): String?

    private external fun nativeUnload()

    private external fun nativeTranscribe(
        samples: FloatArray,
        sampleRate: Int,
        language: String?,
    ): String?

    private external fun nativeSynthesize(text: String, voiceId: String?, speed: Float): FloatArray?

    private external fun nativeSynthesizeRate(): Int

    private external fun nativeLastError(): String?

    private external fun nativeRequestStop()

    companion object {
        private const val TAG = "JniAudioEngine"
        private const val LIB_NAME = "edgemind_audio"

        /** Frames per emitted [AudioChunk] (~0.5 s at 24 kHz). */
        private const val CHUNK_FRAMES = 12_000
    }
}
