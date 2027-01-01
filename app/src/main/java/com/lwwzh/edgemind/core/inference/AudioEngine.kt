package com.lwwzh.edgemind.core.inference

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow

/** Parameters for one transcription. Values are normalised by [normalized]. */
data class TranscriptionParams(
    /** Optional spoken-language hint (e.g. "en"); null/blank lets the model auto-detect. */
    val language: String? = null,
) {
    fun normalized(): TranscriptionParams =
        copy(language = language?.trim()?.takeIf { it.isNotEmpty() })
}

/** Verbatim transcript of one audio buffer. [language] is the detected language, when reported. */
data class TranscriptionResult(
    val text: String,
    val language: String?,
)

/** Parameters for speech synthesis. Values are normalised by [normalized]. */
data class SynthesisParams(
    /** Built-in voice id of the loaded TTS family (e.g. PocketTTS "alba"); null = model default. */
    val voiceId: String? = null,
    val speed: Float = 1.0f,
) {
    fun normalized(): SynthesisParams = copy(
        voiceId = voiceId?.trim()?.takeIf { it.isNotEmpty() },
        speed = speed.coerceIn(MIN_SPEED, MAX_SPEED),
    )

    companion object {
        const val MIN_SPEED = 0.5f
        const val MAX_SPEED = 2.0f
    }
}

/** Mono PCM F32 samples at [sampleRate], as produced by a TTS session. */
class AudioChunk(val samples: FloatArray, val sampleRate: Int)

/** Static capabilities of the currently loaded audio model, reported by the native layer. */
data class AudioModelInfo(
    val description: String,
    val family: String,
    val sizeBytes: Long,
    val supportsAsr: Boolean,
    val supportsTts: Boolean,
    val supportsTimestamps: Boolean,
    val languages: List<String>,
    val abiVersion: String,
    val buildVersion: String,
)

sealed interface AudioEngineState {
    data object Uninitialized : AudioEngineState
    data object Initializing : AudioEngineState
    data object Ready : AudioEngineState
    data class Loading(val modelPath: String) : AudioEngineState
    data class Loaded(val modelPath: String, val info: AudioModelInfo) : AudioEngineState
    data class Error(val message: String) : AudioEngineState
}

/**
 * Local speech backend (audio.cpp via JNI), alongside — not instead of — [LlmEngine].
 *
 * Implementations keep at most one model loaded and are intended to live at
 * application scope. Transcription and synthesis are whole-utterance operations
 * over PCM buffers, so they do not fit [LlmEngine]'s token-streaming shape.
 */
interface AudioEngine {
    val state: StateFlow<AudioEngineState>

    /** Engine kind discriminator, mirroring [LlmEngine.engineKind]. */
    val engineKind: String get() = "audio"

    /**
     * Loads the audio model package whose primary file is [modelPath].
     * [familyHint] is the audio.cpp family name (e.g. "moonshine_asr") when the
     * caller knows it from the catalog; null lets the loader identify the package.
     */
    suspend fun loadModel(modelPath: String, familyHint: String?, threadCount: Int)

    suspend fun unloadModel()

    /** Transcribes mono F32 [samples] at [sampleRate] to text. */
    suspend fun transcribe(
        samples: FloatArray,
        sampleRate: Int,
        params: TranscriptionParams,
    ): TranscriptionResult

    /**
     * Synthesizes [text] and emits the resulting PCM in [AudioChunk]s.
     * Cancelling collection stops native work (see [requestStop]).
     */
    fun synthesize(text: String, params: SynthesisParams): Flow<AudioChunk>

    /** Asks the in-flight native run to stop; safe to call from any thread. */
    fun requestStop()
}
