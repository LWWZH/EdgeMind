package com.lwwzh.edgemind.core.inference

import androidx.annotation.StringRes
import com.lwwzh.edgemind.R
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow

/**
 * Sampler method names at the pinned stable-diffusion.cpp commit
 * (see `docs/guides/sampling.md` upstream). The wire values are passed
 * verbatim to the native `sample.method` option.
 */
enum class SdSampler(val wire: String, @StringRes val labelRes: Int) {
    AUTO("auto", R.string.sampler_auto),
    EULER_A("euler_a", R.string.sampler_euler_ancestral),
    EULER("euler", R.string.sampler_euler),
    HEUN("heun", R.string.sampler_heun),
    DPM_PP_2M("dpm++2m", R.string.sampler_dpm_pp_2m),
    DDIM_TRAILING("ddim_trailing", R.string.sampler_ddim_trailing),
    LCM("lcm", R.string.sampler_lcm);

    companion object {
        fun fromWire(value: String?): SdSampler =
            entries.firstOrNull { it.wire.equals(value?.trim(), ignoreCase = true) } ?: AUTO
    }
}

/**
 * One text-to-image request. Values are normalised by [normalized] before
 * they reach the native layer; the bounds are the tested v1 ranges.
 */
data class SdGenerationRequest(
    val prompt: String,
    val negativePrompt: String = "",
    val width: Int = 512,
    val height: Int = 512,
    val steps: Int = 20,
    val cfgScale: Float = 7.0f,
    /** Null = engine picks a random seed (reported back in the result). */
    val seed: Long? = null,
    val sampler: SdSampler = SdSampler.EULER_A,
) {
    fun normalized(): SdGenerationRequest = copy(
        prompt = prompt.trim(),
        negativePrompt = negativePrompt.trim(),
        width = snapDimension(width),
        height = snapDimension(height),
        steps = steps.coerceIn(MIN_STEPS, MAX_STEPS),
        cfgScale = cfgScale.coerceIn(MIN_CFG, MAX_CFG),
    )

    companion object {
        const val MIN_WIDTH = 256
        const val MAX_WIDTH = 1024
        const val MIN_HEIGHT = 256
        const val MAX_HEIGHT = 1024

        /** Latent models work in 8x-downsampled space; 64 keeps every preset aligned. */
        const val DIMENSION_MULTIPLE = 64
        const val MIN_STEPS = 1
        const val MAX_STEPS = 50
        const val MIN_CFG = 0.0f
        const val MAX_CFG = 20.0f

        fun snapDimension(value: Int): Int {
            val snapped = ((value + DIMENSION_MULTIPLE / 2) / DIMENSION_MULTIPLE) * DIMENSION_MULTIPLE
            return snapped.coerceIn(MIN_WIDTH, MAX_WIDTH)
        }
    }
}

/** A finished image: interleaved RGB bytes (row-major, 3 bytes per pixel). */
class SdGeneratedImage(
    val rgb: ByteArray,
    val width: Int,
    val height: Int,
    val seed: Long,
    val request: SdGenerationRequest,
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is SdGeneratedImage) return false
        return width == other.width && height == other.height && seed == other.seed &&
            rgb.contentEquals(other.rgb)
    }

    override fun hashCode(): Int {
        var result = rgb.contentHashCode()
        result = 31 * result + width
        result = 31 * result + height
        result = 31 * result + seed.hashCode()
        return result
    }
}

/** Progress events of one generation; a [Done] event ends the flow. */
sealed interface SdGenerationProgress {
    data class Step(val fraction: Float, val step: Int, val totalSteps: Int) : SdGenerationProgress
    data class Done(val image: SdGeneratedImage) : SdGenerationProgress
}

/**
 * File paths of one diffusion model package: either an all-in-one checkpoint
 * ([modelPath], e.g. a v1.5 safetensors) or a split package
 * ([diffusionModelPath] plus text encoders/VAE). Paths must be absolute.
 */
data class SdModelSpec(
    val modelPath: String? = null,
    val diffusionModelPath: String? = null,
    val clipLPath: String? = null,
    val clipGPath: String? = null,
    val vaePath: String? = null,
    val taesdPath: String? = null,
) {
    /** Primary weights file handed to the UI/settings as "the model path". */
    val primaryPath: String? get() = diffusionModelPath ?: modelPath

    fun allPaths(): List<String> =
        listOfNotNull(modelPath, diffusionModelPath, clipLPath, clipGPath, vaePath, taesdPath)
}

/** Static capabilities of the currently loaded image model, reported by the native layer. */
data class SdModelInfo(
    val libraryVersion: String,
    val modelDescription: String,
    val sizeBytes: Long,
)

sealed interface SdEngineState {
    data object Uninitialized : SdEngineState
    data object Initializing : SdEngineState
    data object Ready : SdEngineState
    data class Loading(val modelPath: String) : SdEngineState
    data class Loaded(val modelPath: String, val info: SdModelInfo) : SdEngineState
    data class Error(val message: String) : SdEngineState
}

/**
 * Local text-to-image backend (stable-diffusion.cpp via JNI), alongside —
 * not instead of — [LlmEngine]. At most one model is loaded at a time and
 * implementations live at application scope, like [AudioEngine].
 */
interface SdEngine {
    val state: StateFlow<SdEngineState>

    /** Engine kind discriminator, mirroring [LlmEngine.engineKind]. */
    val engineKind: String get() = "sd"

    /** Loads the model package described by [spec]. */
    suspend fun loadModel(spec: SdModelSpec, threadCount: Int)

    suspend fun unloadModel()

    /**
     * Generates one image, emitting [SdGenerationProgress.Step]s and finally
     * [SdGenerationProgress.Done]. Cancelling collection stops native work
     * (see [requestStop]).
     */
    fun generate(request: SdGenerationRequest): Flow<SdGenerationProgress>

    /** Asks the in-flight native generation to stop; safe to call from any thread. */
    fun requestStop()
}
