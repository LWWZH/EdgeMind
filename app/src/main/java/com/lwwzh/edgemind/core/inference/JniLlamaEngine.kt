package com.lwwzh.edgemind.core.inference

import android.content.Context
import android.util.Log
import com.lwwzh.edgemind.core.model.ChatMessage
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
 * [LlmEngine] backed by the pinned llama.cpp submodule via JNI (libedgemind_llama).
 *
 * All native calls run on a single-threaded dispatcher because llama contexts
 * are not thread-safe. The engine is intended to live at application scope so
 * rotation/navigation never reloads the model.
 */
class JniLlamaEngine(context: Context) : LlmEngine {

    private val appContext: Context = context.applicationContext

    private val _state = MutableStateFlow<EngineState>(EngineState.Uninitialized)
    override val state: StateFlow<EngineState> = _state.asStateFlow()

    @OptIn(ExperimentalCoroutinesApi::class)
    private val nativeDispatcher = Dispatchers.IO.limitedParallelism(1)
    private val nativeScope = CoroutineScope(nativeDispatcher + SupervisorJob())

    @Volatile
    private var nativeReady = false

    init {
        nativeScope.launch {
            _state.value = EngineState.Initializing
            try {
                System.loadLibrary(LIB_NAME)
                nativeInit(appContext.applicationInfo.nativeLibraryDir)
                nativeReady = true
                _state.value = EngineState.Ready
                Log.i(TAG, "llama.cpp backend initialised")
            } catch (t: Throwable) {
                Log.e(TAG, "Failed to initialise llama.cpp backend", t)
                _state.value = EngineState.Error(
                    "Native library failed to load (${t.message}). " +
                        "This build targets arm64-v8a devices only."
                )
            }
        }
    }

    override suspend fun loadModel(modelPath: String, contextSize: Int, threadCount: Int) {
        withContext(nativeDispatcher) {
            check(nativeReady) { "llama.cpp backend is not initialised" }
            val file = File(modelPath)
            require(file.isFile && file.canRead()) { "Model file is not readable: $modelPath" }

            _state.value = EngineState.Loading(modelPath)
            val threads = if (threadCount > 0) threadCount else defaultThreadCount()
            val rc = nativeLoad(modelPath, contextSize.coerceAtLeast(512), threads)
            if (rc != 0) {
                val message = "Failed to load model (native error $rc). " +
                    "The file may be corrupt or not a valid GGUF."
                _state.value = EngineState.Error(message)
                throw IllegalStateException(message)
            }
            val info = parseModelInfo(nativeModelInfo())
            _state.value = EngineState.Loaded(modelPath, info)
            Log.i(TAG, "Loaded ${info.description} (${info.paramCount} params, ctx=${info.contextSize})")
        }
    }

    override suspend fun unloadModel() {
        withContext(nativeDispatcher) {
            if (nativeReady) {
                nativeUnload()
            }
            if (_state.value is EngineState.Loaded || _state.value is EngineState.Loading ||
                _state.value is EngineState.Error
            ) {
                _state.value = if (nativeReady) EngineState.Ready else EngineState.Uninitialized
            }
        }
    }

    override fun generate(messages: List<ChatMessage>, params: GenerationParams): Flow<String> = flow {
        require(messages.isNotEmpty()) { "Cannot generate from an empty conversation" }
        val roles = messages.map { it.role.wire }.toTypedArray()
        val contents = messages.map { it.content }.toTypedArray()
        val rc = nativePrepare(
            roles,
            contents,
            params.temperature.coerceIn(0f, 2f),
            params.topP.coerceIn(0f, 1f),
            params.topK.coerceAtLeast(0),
            params.repeatPenalty.coerceIn(0.5f, 2f),
            params.maxTokens.coerceIn(16, 8192),
        )
        check(rc == 0) {
            when (rc) {
                1 -> "No model is loaded"
                2 -> "Prompt is too long for the current context size. " +
                    "Start a new chat or raise the context size in Settings, then reload the model."
                else -> "Native generation failed (error $rc)"
            }
        }
        try {
            while (true) {
                currentCoroutineContext().ensureActive()
                val piece = nativeNextToken() ?: break
                if (piece.isNotEmpty()) {
                    emit(piece)
                }
            }
        } catch (e: CancellationException) {
            requestStop()
            throw e
        } finally {
            nativeFinish()
        }
    }.flowOn(nativeDispatcher)

    override fun requestStop() {
        if (nativeReady) {
            runCatching { nativeRequestStop() }
        }
    }

    private fun defaultThreadCount(): Int {
        val cores = Runtime.getRuntime().availableProcessors()
        // Leave one core for the UI/system; llama.cpp thread oversubscription hurts on phones.
        return (cores - 1).coerceIn(2, 8)
    }

    private fun parseModelInfo(raw: String?): ModelInfo {
        val parts = raw?.split('\u001F') ?: emptyList()
        fun part(index: Int) = parts.getOrElse(index) { "" }
        return ModelInfo(
            description = part(0).ifBlank { "GGUF model" },
            paramCount = part(1).toLongOrNull() ?: 0L,
            sizeBytes = part(2).toLongOrNull() ?: 0L,
            contextTrain = part(3).toIntOrNull() ?: 0,
            vocabSize = part(4).toIntOrNull() ?: 0,
            hasChatTemplate = part(5) == "1",
            contextSize = part(6).toIntOrNull() ?: 0,
        )
    }

    // ---- JNI (implemented in app/src/main/cpp/jni_llama.cpp) ----

    private external fun nativeInit(nativeLibDir: String)
    private external fun nativeLoad(modelPath: String, nCtx: Int, nThreads: Int): Int
    private external fun nativeModelInfo(): String?
    private external fun nativeUnload()
    private external fun nativeRequestStop()
    private external fun nativePrepare(
        roles: Array<String>,
        contents: Array<String>,
        temp: Float,
        topP: Float,
        topK: Int,
        repeatPenalty: Float,
        maxTokens: Int,
    ): Int

    private external fun nativeNextToken(): String?
    private external fun nativeFinish()

    companion object {
        private const val TAG = "JniLlamaEngine"
        private const val LIB_NAME = "edgemind_llama"
    }
}
