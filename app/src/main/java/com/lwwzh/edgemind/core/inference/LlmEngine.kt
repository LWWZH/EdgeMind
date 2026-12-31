package com.lwwzh.edgemind.core.inference

import com.lwwzh.edgemind.core.model.ChatMessage
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow

/** Sampling parameters for one generation. Values are coerced to sane ranges by the engine. */
data class GenerationParams(
    val temperature: Float = 0.7f,
    val topP: Float = 0.95f,
    val topK: Int = 40,
    val repeatPenalty: Float = 1.1f,
    val maxTokens: Int = 1024,
)

data class ModelInfo(
    val description: String,
    val paramCount: Long,
    val sizeBytes: Long,
    val contextTrain: Int,
    val vocabSize: Int,
    val hasChatTemplate: Boolean,
    val contextSize: Int,
    /** A vision/audio projector (mmproj) is loaded alongside the model. */
    val hasProjector: Boolean = false,
    val supportsVision: Boolean = false,
    val supportsAudio: Boolean = false,
    val audioSampleRate: Int = -1,
)

sealed interface EngineState {
    data object Uninitialized : EngineState
    data object Initializing : EngineState
    data object Ready : EngineState
    data class Loading(val modelPath: String) : EngineState
    data class Loaded(val modelPath: String, val info: ModelInfo) : EngineState
    data class Error(val message: String) : EngineState
}

/**
 * Local LLM inference backend.
 *
 * Implementations keep at most one model loaded. [generate] re-renders the full
 * conversation (including any leading system message) on every turn, so callers
 * own history and can regenerate or edit freely.
 */
interface LlmEngine {
    val state: StateFlow<EngineState>

    /** Engine kind discriminator; future audio.cpp / stable-diffusion.cpp engines plug in alongside. */
    val engineKind: String get() = "llm"

    suspend fun loadModel(
        modelPath: String,
        contextSize: Int,
        threadCount: Int,
        projectorPath: String? = null,
    )

    suspend fun unloadModel()

    /** Streams generated text piece by piece. Cancelling collection stops generation. */
    fun generate(messages: List<ChatMessage>, params: GenerationParams): Flow<String>

    /** Asks the native loop to stop after the current token; safe to call from any thread. */
    fun requestStop()
}
