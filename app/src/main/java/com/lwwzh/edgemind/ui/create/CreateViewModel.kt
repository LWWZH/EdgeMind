package com.lwwzh.edgemind.ui.create

import android.graphics.Bitmap
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.annotation.StringRes
import com.lwwzh.edgemind.R
import com.lwwzh.edgemind.core.data.AppSettings
import com.lwwzh.edgemind.core.data.rgbToBitmap
import com.lwwzh.edgemind.core.inference.SdEngineState
import com.lwwzh.edgemind.core.inference.SdGeneratedImage
import com.lwwzh.edgemind.core.inference.SdGenerationProgress
import com.lwwzh.edgemind.core.inference.SdGenerationRequest
import com.lwwzh.edgemind.core.inference.SdSampler
import com.lwwzh.edgemind.core.model.AttachmentRef
import com.lwwzh.edgemind.core.models.LocalSdModel
import com.lwwzh.edgemind.di.AppContainer
import com.lwwzh.edgemind.ui.models.toSpec
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class CreateViewModel(private val container: AppContainer) : ViewModel() {

    private fun str(@StringRes id: Int, vararg args: Any): String =
        container.localizedString(id, *args)

    val settings: StateFlow<AppSettings> = container.settingsRepository.settings
        .stateIn(viewModelScope, SharingStarted.Eagerly, AppSettings())
    val sdEngineState: StateFlow<SdEngineState> = container.sdEngine.state
    val localSdModels: StateFlow<List<LocalSdModel>> = container.modelRepository.localSdModels

    /** The persisted active image model, resolved against downloaded packages. */
    val selectedModel: StateFlow<LocalSdModel?> = combine(settings, localSdModels) { s, models ->
        val path = s.activeSdModelPath
        models.firstOrNull { it.primaryPath == path }
    }.stateIn(viewModelScope, SharingStarted.Eagerly, null)

    private val _prompt = MutableStateFlow("")
    val prompt: StateFlow<String> = _prompt

    private val _negativePrompt = MutableStateFlow("")
    val negativePrompt: StateFlow<String> = _negativePrompt

    private val _width = MutableStateFlow(512)
    val width: StateFlow<Int> = _width

    private val _height = MutableStateFlow(512)
    val height: StateFlow<Int> = _height

    private val _steps = MutableStateFlow(20)
    val steps: StateFlow<Int> = _steps

    private val _cfg = MutableStateFlow(7.0f)
    val cfg: StateFlow<Float> = _cfg

    private val _sampler = MutableStateFlow(SdSampler.EULER_A)
    val sampler: StateFlow<SdSampler> = _sampler

    private val _seedText = MutableStateFlow("")
    val seedText: StateFlow<String> = _seedText

    private val _isGenerating = MutableStateFlow(false)
    val isGenerating: StateFlow<Boolean> = _isGenerating

    private val _progressFraction = MutableStateFlow<Float?>(null)
    val progressFraction: StateFlow<Float?> = _progressFraction

    private val _progressLabel = MutableStateFlow<String?>(null)
    val progressLabel: StateFlow<String?> = _progressLabel

    private val _result = MutableStateFlow<SdGeneratedImage?>(null)
    val result: StateFlow<SdGeneratedImage?> = _result

    private val _resultBitmap = MutableStateFlow<Bitmap?>(null)
    val resultBitmap: StateFlow<Bitmap?> = _resultBitmap

    /** PNG copy of the current result in attachment storage (share/save-to-chat source). */
    private val _savedRef = MutableStateFlow<AttachmentRef?>(null)
    val savedRef: StateFlow<AttachmentRef?> = _savedRef

    private val _savedToChat = MutableStateFlow(false)
    val savedToChat: StateFlow<Boolean> = _savedToChat

    private val _errorMessage = MutableStateFlow<String?>(null)
    val errorMessage: StateFlow<String?> = _errorMessage

    private var generationJob: Job? = null

    init {
        // Seed the controls from the persisted last-used defaults.
        viewModelScope.launch {
            val s = container.settingsRepository.settings.first()
            _width.value = s.sdWidth
            _height.value = s.sdHeight
            _steps.value = s.sdSteps
            _cfg.value = s.sdCfg
            _sampler.value = SdSampler.fromWire(s.sdSampler)
            _seedText.value = if (s.sdSeed >= 0) s.sdSeed.toString() else ""
        }
    }

    fun onPromptChange(value: String) { _prompt.value = value }
    fun onNegativePromptChange(value: String) { _negativePrompt.value = value }
    fun onSizeChange(width: Int, height: Int) {
        _width.value = width
        _height.value = height
    }
    fun onStepsChange(value: Int) { _steps.value = value }
    fun onCfgChange(value: Float) { _cfg.value = value }
    fun onSamplerChange(value: SdSampler) { _sampler.value = value }
    fun onSeedChange(value: String) { _seedText.value = value.filter { it.isDigit() || it == '-' } }

    fun generate() {
        if (generationJob?.isActive == true) return
        val model = selectedModel.value
        if (model == null) {
            _errorMessage.value = str(R.string.error_no_image_model_selected)
            return
        }
        if (_prompt.value.isBlank()) {
            _errorMessage.value = str(R.string.error_describe_image_first)
            return
        }
        val seedText = _seedText.value.trim()
        val seed: Long? = when {
            seedText.isEmpty() -> null
            else -> seedText.toLongOrNull() ?: run {
                _errorMessage.value = str(R.string.error_seed_must_be_number)
                return
            }
        }

        generationJob = viewModelScope.launch {
            _isGenerating.value = true
            _errorMessage.value = null
            _progressFraction.value = null
            _progressLabel.value = null
            // Drop the previous result's PNG file unless it was saved into chat
            // (then the chat message references it and it must stay).
            val previousSavedToChat = _savedToChat.value
            _savedToChat.value = false
            _savedRef.value?.let { ref ->
                if (!previousSavedToChat) container.attachmentRepository.delete(ref)
            }
            _savedRef.value = null
            _result.value = null
            _resultBitmap.value = null
            try {
                val currentSettings = container.settingsRepository.settings.first()
                // Coordinator unloads any resident LLM/audio model first (memory policy).
                container.ensureSdModelLoaded(model.toSpec(), currentSettings.threadCount)

                val request = SdGenerationRequest(
                    prompt = _prompt.value,
                    negativePrompt = _negativePrompt.value,
                    width = _width.value,
                    height = _height.value,
                    steps = _steps.value,
                    cfgScale = _cfg.value,
                    seed = seed,
                    sampler = _sampler.value,
                ).normalized()

                container.settingsRepository.update { s ->
                    s.copy(
                        sdWidth = request.width,
                        sdHeight = request.height,
                        sdSteps = request.steps,
                        sdCfg = request.cfgScale,
                        sdSeed = seed ?: -1L,
                        sdSampler = request.sampler.wire,
                    )
                }

                container.sdEngine.generate(request).collect { event ->
                    when (event) {
                        is SdGenerationProgress.Step -> {
                            _progressFraction.value = event.fraction
                            _progressLabel.value = str(R.string.create_step_progress, event.step, event.totalSteps)
                        }
                        is SdGenerationProgress.Done -> {
                            val image = event.image
                            _result.value = image
                            _resultBitmap.value = rgbToBitmap(image.rgb, image.width, image.height)
                            // Pin the resolved seed so Regenerate reproduces this image.
                            _seedText.value = image.seed.toString()
                            container.settingsRepository.update { it.copy(sdSeed = image.seed) }
                            _savedRef.value = container.attachmentRepository.saveGeneratedImage(
                                rgb = image.rgb,
                                width = image.width,
                                height = image.height,
                                displayName = "generated-${image.seed}.png",
                            )
                        }
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (t: Throwable) {
                _errorMessage.value = t.message ?: str(R.string.error_image_generation_failed)
            } finally {
                _isGenerating.value = false
                _progressFraction.value = null
                _progressLabel.value = null
                generationJob = null
            }
        }
    }

    fun cancelGeneration() {
        container.sdEngine.requestStop()
    }

    /** Appends the current result to the active chat via [append] (wired to ChatViewModel in Nav). */
    fun saveToChat(append: (content: String, attachment: AttachmentRef) -> Unit) {
        val ref = _savedRef.value ?: return
        val image = _result.value ?: return
        val req = image.request
        val localizedContext = container.localizedContext
        val caption = localizedContext.getString(
            R.string.create_saved_caption,
            req.prompt,
            image.width,
            image.height,
            localizedContext.resources.getQuantityString(R.plurals.create_steps, req.steps, req.steps),
            localizedContext.getString(R.string.create_cfg_value, String.format(localizedContext.resources.configuration.locales[0], "%.1f", req.cfgScale)),
            image.seed,
            localizedContext.getString(req.sampler.labelRes),
        )
        append(caption, ref)
        _savedToChat.value = true
    }

    fun consumeError() {
        _errorMessage.value = null
    }

    override fun onCleared() {
        cancelGeneration()
        generationJob?.cancel()
        super.onCleared()
    }
}
