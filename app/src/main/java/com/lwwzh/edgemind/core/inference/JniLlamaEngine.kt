package com.lwwzh.edgemind.core.inference

import android.content.Context
import android.util.Log
import com.lwwzh.edgemind.core.model.AttachmentKind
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

    override suspend fun loadModel(
        modelPath: String,
        contextSize: Int,
        threadCount: Int,
        projectorPath: String?,
    ) {
        withContext(nativeDispatcher) {
            check(nativeReady) { "llama.cpp backend is not initialised" }
            val file = File(modelPath)
            require(file.isFile && file.canRead()) { "Model file is not readable: $modelPath" }

            _state.value = EngineState.Loading(modelPath)
            val threads = if (threadCount > 0) threadCount else defaultThreadCount()
            val rc = nativeLoad(modelPath, contextSize.coerceAtLeast(512), threads, projectorPath)
            if (rc != 0) {
                val message = if (rc == 3) {
                    "Failed to load the vision/audio projector (mmproj) file. " +
                        "It may be corrupt or mismatched with this model."
                } else {
                    "Failed to load model (native error $rc). " +
                        "The file may be corrupt or not a valid GGUF."
                }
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

        // Plan media: decode attachments the loaded projector supports into
        // raw units + "<__media__>" markers (mtmd_default_marker); everything
        // else becomes an explicit text placeholder so the model knows a
        // file was attached even when it cannot be processed.
        val info = (_state.value as? EngineState.Loaded)?.info
        val canVision = info?.hasProjector == true && info.supportsVision
        val canAudio = info?.hasProjector == true && info.supportsAudio
        val mediaKinds = mutableListOf<Int>()
        val mediaImages = mutableListOf<ByteArray>()
        val mediaDims = mutableListOf<Int>()
        val mediaAudio = mutableListOf<FloatArray>()

        val contents = messages.map { message ->
            val segments = mutableListOf<String>()
            val placeholders = mutableListOf<String>()
            for (attachment in message.attachments) {
                when (attachment.kind) {
                    AttachmentKind.IMAGE -> {
                        val decoded = if (canVision) {
                            MediaDecoder.decodeImage(File(attachment.path))
                        } else {
                            null
                        }
                        if (decoded != null) {
                            mediaKinds += MEDIA_IMAGE
                            mediaImages += decoded.rgb
                            mediaDims += decoded.width
                            mediaDims += decoded.height
                            segments += MEDIA_MARKER
                        } else {
                            placeholders += "[Image attachment: ${attachment.fileName} " +
                                "(not visible to the current text model)]"
                        }
                    }
                    AttachmentKind.VIDEO -> {
                        var frames: List<DecodedImage> = emptyList()
                        if (canVision) {
                            val cfg = runCatching { nativeVideoConfig(0, 0, 0, 0f) }.getOrNull()
                            val maxFrames = cfg?.getOrNull(2)?.takeIf { it > 0 }?.coerceIn(1, 12) ?: 8
                            val maxEdge = cfg?.getOrNull(3)?.takeIf { it > 0 }?.coerceIn(224, 1024) ?: 448
                            frames = MediaDecoder.decodeVideoFrames(File(attachment.path), maxFrames, maxEdge)
                        }
                        if (frames.isNotEmpty()) {
                            frames.forEach { frame ->
                                mediaKinds += MEDIA_VIDEO_FRAME
                                mediaImages += frame.rgb
                                mediaDims += frame.width
                                mediaDims += frame.height
                                segments += MEDIA_MARKER
                            }
                        } else {
                            placeholders += "[Video attachment: ${attachment.fileName} " +
                                "(not visible to the current text model)]"
                        }
                    }
                    AttachmentKind.AUDIO -> {
                        val decoded = if (canAudio) {
                            MediaDecoder.decodeAudio(File(attachment.path), info.audioSampleRate)
                        } else {
                            null
                        }
                        if (decoded != null) {
                            mediaKinds += MEDIA_AUDIO
                            mediaAudio += decoded.samples
                            segments += MEDIA_MARKER
                        } else {
                            placeholders += "[Audio attachment: ${attachment.fileName} " +
                                "(not understood by the current model)]"
                        }
                    }
                    else -> Unit // TEXT/FILE already handled in the message content
                }
            }
            if (message.content.isNotBlank()) {
                segments += message.content
            }
            segments += placeholders
            segments.joinToString("\n").trim()
        }

        val roles = messages.map { it.role.wire }.toTypedArray()
        val rc = nativePrepare(
            roles,
            contents.toTypedArray(),
            params.temperature.coerceIn(0f, 2f),
            params.topP.coerceIn(0f, 1f),
            params.topK.coerceAtLeast(0),
            params.repeatPenalty.coerceIn(0.5f, 2f),
            params.maxTokens.coerceIn(16, 8192),
            mediaKinds.toIntArray(),
            mediaImages.toTypedArray(),
            mediaDims.toIntArray(),
            mediaAudio.toTypedArray(),
        )
        check(rc == 0) {
            when (rc) {
                1 -> "No model is loaded"
                2 -> "Prompt is too long for the current context size. " +
                    "Start a new chat or raise the context size in Settings, then reload the model."
                4 -> "The attached media could not be processed by this model."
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
            hasProjector = part(7) == "1",
            supportsVision = part(8) == "1",
            supportsAudio = part(9) == "1",
            audioSampleRate = part(10).toIntOrNull() ?: -1,
        )
    }

    // ---- JNI (implemented in app/src/main/cpp/jni_llama.cpp) ----

    private external fun nativeInit(nativeLibDir: String)
    private external fun nativeLoad(
        modelPath: String,
        nCtx: Int,
        nThreads: Int,
        projectorPath: String?,
    ): Int

    private external fun nativeModelInfo(): String?
    private external fun nativeUnload()
    private external fun nativeRequestStop()
    private external fun nativeVideoConfig(srcW: Int, srcH: Int, srcNFrames: Int, srcFps: Float): IntArray
    private external fun nativePrepare(
        roles: Array<String>,
        contents: Array<String>,
        temp: Float,
        topP: Float,
        topK: Int,
        repeatPenalty: Float,
        maxTokens: Int,
        mediaKinds: IntArray,
        mediaImages: Array<ByteArray>,
        mediaDims: IntArray,
        mediaAudio: Array<FloatArray>,
    ): Int

    private external fun nativeNextToken(): String?
    private external fun nativeFinish()

    companion object {
        private const val TAG = "JniLlamaEngine"
        private const val LIB_NAME = "edgemind_llama"

        // Must match mtmd_default_marker() in the pinned llama.cpp.
        private const val MEDIA_MARKER = "<__media__>"
        private const val MEDIA_IMAGE = 0
        private const val MEDIA_VIDEO_FRAME = 1
        private const val MEDIA_AUDIO = 2
    }
}
