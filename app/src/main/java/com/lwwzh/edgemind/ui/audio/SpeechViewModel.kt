package com.lwwzh.edgemind.ui.audio

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.net.Uri
import androidx.annotation.StringRes
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.lwwzh.edgemind.R
import com.lwwzh.edgemind.core.data.AppSettings
import com.lwwzh.edgemind.core.inference.AudioEngineState
import com.lwwzh.edgemind.core.inference.AudioModelInfo
import com.lwwzh.edgemind.core.inference.MediaDecoder
import com.lwwzh.edgemind.core.inference.SynthesisParams
import com.lwwzh.edgemind.core.inference.TranscriptionParams
import com.lwwzh.edgemind.core.model.AttachmentRef
import com.lwwzh.edgemind.core.model.ChatMessage
import com.lwwzh.edgemind.core.models.AudioTask
import com.lwwzh.edgemind.core.models.LocalAudioModel
import com.lwwzh.edgemind.di.AppContainer
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.io.File

/**
 * Shared speech logic (audio.cpp) for both the in-Chat Transcribe/read-aloud
 * shortcuts and the standalone Speech mode in Audio Studio (issue #4).
 *
 * One Nav-hoisted instance owns the AudioTrack, the transcription flags and
 * the speaking job so the two surfaces never fight over the engine. Creation
 * is side-effect free: building this ViewModel never loads/unloads an engine;
 * only explicit Transcribe/Speak actions do (via [AppContainer]'s
 * ensure-loaded paths, which respect the one-heavy-engine memory policy).
 *
 * Chat-specific policy (stop-the-reply guard, LLM restore after an in-Chat
 * transcription) stays in ChatViewModel, which calls [transcribeFile] and
 * then appends/restores. Standalone transcription deliberately does not
 * reload the LLM.
 */
class SpeechViewModel(private val container: AppContainer) : ViewModel() {

    private fun str(@StringRes id: Int, vararg args: Any): String =
        container.appContext.getString(id, *args)

    val settings: StateFlow<AppSettings> = container.settingsRepository.settings
        .stateIn(viewModelScope, SharingStarted.Eagerly, AppSettings())

    val audioEngineState: StateFlow<AudioEngineState> = container.audioEngine.state

    val localAudioModels: StateFlow<List<LocalAudioModel>> =
        container.modelRepository.localAudioModels

    /** Persisted ASR selection resolved against downloaded packages, if any. */
    val selectedAsrModel: StateFlow<LocalAudioModel?> = combine(settings, localAudioModels) { s, models ->
        models.firstOrNull { it.path == s.activeAsrModelPath }
    }.stateIn(viewModelScope, SharingStarted.Eagerly, null)

    /** Persisted TTS selection resolved against downloaded packages, if any. */
    val selectedTtsModel: StateFlow<LocalAudioModel?> = combine(settings, localAudioModels) { s, models ->
        models.firstOrNull { it.path == s.activeTtsModelPath }
    }.stateIn(viewModelScope, SharingStarted.Eagerly, null)

    private val _isTranscribing = MutableStateFlow(false)
    val isTranscribing: StateFlow<Boolean> = _isTranscribing

    private val _isImporting = MutableStateFlow(false)
    val isImporting: StateFlow<Boolean> = _isImporting

    /** Attachment id being transcribed from Chat; null for standalone runs. */
    private val _transcribingAttachmentId = MutableStateFlow<String?>(null)
    val transcribingAttachmentId: StateFlow<String?> = _transcribingAttachmentId

    private val _transcribingFileName = MutableStateFlow<String?>(null)
    val transcribingFileName: StateFlow<String?> = _transcribingFileName

    // ---- Standalone Speech mode state ----

    private val _transcript = MutableStateFlow("")
    val transcript: StateFlow<String> = _transcript

    private val _transcriptFileName = MutableStateFlow<String?>(null)
    val transcriptFileName: StateFlow<String?> = _transcriptFileName

    private val _transcriptSentToChat = MutableStateFlow(false)
    val transcriptSentToChat: StateFlow<Boolean> = _transcriptSentToChat

    private val _ttsDraft = MutableStateFlow("")
    val ttsDraft: StateFlow<String> = _ttsDraft

    /** Message speech key while read-aloud runs; [STANDALONE_SPEAKING_KEY] for typed text. */
    private val _speakingKey = MutableStateFlow<String?>(null)
    val speakingKey: StateFlow<String?> = _speakingKey

    val isSpeakingStandalone: StateFlow<Boolean> = _speakingKey.map { it == STANDALONE_SPEAKING_KEY }
        .stateIn(viewModelScope, SharingStarted.Eagerly, false)

    private val _errorMessage = MutableStateFlow<String?>(null)
    val errorMessage: StateFlow<String?> = _errorMessage

    private var transcriptionJob: Job? = null

    @Volatile
    private var speakingJob: Job? = null

    @Volatile
    private var audioTrack: AudioTrack? = null

    @Volatile
    private var audioTrackRate: Int = 0

    fun consumeError() {
        _errorMessage.value = null
    }

    // ---- Shared engine plumbing ----

    /**
     * Loads (or reuses) the selected model for [task] and returns its info.
     * Returns null after setting [errorMessage] when no model is selected.
     */
    private suspend fun ensureAudioLoaded(task: AudioTask): AudioModelInfo? {
        val current = container.settingsRepository.settings.first()
        val path = when (task) {
            AudioTask.ASR -> current.activeAsrModelPath
            AudioTask.TTS -> current.activeTtsModelPath
        }
        if (path.isNullOrBlank()) {
            _errorMessage.value = str(
                if (task == AudioTask.ASR) R.string.error_no_transcription_model_selected
                else R.string.error_no_speech_model_selected,
            )
            return null
        }
        val local = container.modelRepository.localAudioModels.value.firstOrNull { it.path == path }
        val family = local?.family ?: container.modelRepository.audioCatalogForPath(path)?.family
        container.ensureAudioModelLoaded(path, family, current.threadCount)
        return (container.audioEngine.state.value as? AudioEngineState.Loaded)?.info
    }

    /**
     * Transcribes [file] with the selected ASR model. Returns the trimmed
     * transcript, or null when no ASR model is selected ([errorMessage] set).
     * Other failures throw with a user-readable message for the caller to
     * surface. Manages the shared transcribing flags for the duration.
     */
    suspend fun transcribeFile(file: File, fileName: String, attachmentId: String? = null): String? {
        if (_isTranscribing.value) return null
        _isTranscribing.value = true
        _transcribingAttachmentId.value = attachmentId
        _transcribingFileName.value = fileName
        try {
            val info = ensureAudioLoaded(AudioTask.ASR) ?: return null
            check(info.supportsAsr) { str(R.string.error_speech_model_cannot_transcribe) }
            val decoded = MediaDecoder.decodeAudio(file, SpeechText.ASR_SAMPLE_RATE)
                ?: throw IllegalStateException(str(R.string.error_could_not_decode_audio, fileName))
            val result = container.audioEngine.transcribe(
                decoded.samples,
                decoded.sampleRate,
                TranscriptionParams(),
            )
            val text = result.text.trim()
            if (text.isEmpty()) {
                throw IllegalStateException(str(R.string.error_no_speech_detected, fileName))
            }
            return text
        } finally {
            _isTranscribing.value = false
            _transcribingAttachmentId.value = null
            _transcribingFileName.value = null
        }
    }

    // ---- Standalone transcription (file pick in Speech mode) ----

    /** Imports a picked audio [uri] into attachment storage, transcribes it, then drops the copy. */
    fun importAndTranscribe(uri: Uri) {
        if (_isTranscribing.value || _isImporting.value) return
        stopSpeaking()
        transcriptionJob = viewModelScope.launch {
            _isImporting.value = true
            var ref: AttachmentRef? = null
            try {
                val result = container.attachmentRepository.importUris(listOf(uri), 1)
                ref = result.imported.firstOrNull()
                if (ref == null) {
                    _errorMessage.value = result.errors.firstOrNull()
                        ?: str(R.string.error_could_not_import_attachments)
                    return@launch
                }
                val text = transcribeFile(File(ref.path), ref.fileName) ?: return@launch
                _transcript.value = text
                _transcriptFileName.value = ref.fileName
                _transcriptSentToChat.value = false
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                _errorMessage.value = e.message ?: str(R.string.error_transcription_failed)
            } finally {
                _isImporting.value = false
                transcriptionJob = null
                // The standalone copy is not referenced by any chat message.
                ref?.let { container.attachmentRepository.delete(it) }
            }
        }
    }

    /**
     * Builds the chat message for the current standalone transcript and hands
     * it to [append], marking it sent so double-taps cannot duplicate it.
     */
    fun sendTranscriptToChat(append: (String) -> Unit) {
        val text = _transcript.value.trim()
        if (text.isEmpty() || _transcriptSentToChat.value) return
        val fileName = _transcriptFileName.value
        val content = if (fileName != null) {
            SpeechText.transcriptMessageContent(
                str(R.string.chat_transcript_heading),
                fileName,
                text,
            )
        } else {
            text
        }
        append(content)
        _transcriptSentToChat.value = true
    }

    // ---- Read-aloud (shared by Chat replies and typed Speech text) ----

    fun onTtsDraftChange(value: String) {
        _ttsDraft.value = value
    }

    /** Toggles read-aloud for an assistant [message]; tapping again while speaking stops. */
    fun speakMessage(message: ChatMessage) {
        val key = SpeechText.messageSpeechKey(message)
        if (_speakingKey.value == key) {
            stopSpeaking()
            return
        }
        stopSpeaking()
        speakingJob = viewModelScope.launch(Dispatchers.IO) {
            runSynthesis(SpeechText.stripMarkdownForSpeech(message.content), key)
        }
    }

    /** Speaks the typed [ttsDraft]; tapping again while speaking stops. */
    fun speakDraft() {
        if (_speakingKey.value == STANDALONE_SPEAKING_KEY) {
            stopSpeaking()
            return
        }
        val text = _ttsDraft.value.trim()
        if (text.isEmpty()) {
            _errorMessage.value = str(R.string.error_no_text_to_speak)
            return
        }
        stopSpeaking()
        speakingJob = viewModelScope.launch(Dispatchers.IO) {
            runSynthesis(text, STANDALONE_SPEAKING_KEY)
        }
    }

    private suspend fun runSynthesis(spokenText: String, key: String) {
        _speakingKey.value = key
        try {
            val info = ensureAudioLoaded(AudioTask.TTS) ?: return
            check(info.supportsTts) { str(R.string.error_speech_model_cannot_speak) }
            val current = container.settingsRepository.settings.first()
            val params = SynthesisParams(
                voiceId = current.ttsVoice,
                speed = current.ttsSpeed,
            )
            val chunks = SpeechText.chunkForSpeech(spokenText)
            for (chunkText in chunks) {
                currentCoroutineContext().ensureActive()
                container.audioEngine.synthesize(chunkText, params).collect { chunk ->
                    val track = ensureAudioTrack(chunk.sampleRate)
                    writePcm(track, chunk.samples)
                }
            }
        } catch (e: CancellationException) {
            // User pressed stop: nothing to surface.
        } catch (e: Throwable) {
            _errorMessage.value = e.message ?: str(R.string.error_read_aloud_failed)
        } finally {
            // Only the still-current synthesis may clear shared state: a
            // superseded job finishing late must not clobber the key, job
            // handle, or AudioTrack of the synthesis that replaced it.
            val thisJob = currentCoroutineContext()[Job]
            if (_speakingKey.value == key) {
                _speakingKey.value = null
                releaseAudioTrack()
            }
            if (speakingJob === thisJob) {
                speakingJob = null
            }
        }
    }

    fun stopSpeaking() {
        container.audioEngine.requestStop()
        speakingJob?.cancel()
        speakingJob = null
        // Pause/flush to unblock a WRITE_BLOCKING write on the IO thread.
        audioTrack?.let { track ->
            runCatching { track.pause() }
            runCatching { track.flush() }
        }
    }

    private fun ensureAudioTrack(sampleRate: Int): AudioTrack {
        val existing = audioTrack
        if (existing != null && audioTrackRate == sampleRate) return existing
        releaseAudioTrack()
        val minBuffer = AudioTrack.getMinBufferSize(
            sampleRate,
            AudioFormat.CHANNEL_OUT_MONO,
            AudioFormat.ENCODING_PCM_FLOAT,
        ).coerceAtLeast(sampleRate * 4) // >= 1 s of F32 mono
        val track = AudioTrack.Builder()
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                    .build()
            )
            .setAudioFormat(
                AudioFormat.Builder()
                    .setSampleRate(sampleRate)
                    .setEncoding(AudioFormat.ENCODING_PCM_FLOAT)
                    .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                    .build()
            )
            .setBufferSizeInBytes(minBuffer)
            .setTransferMode(AudioTrack.MODE_STREAM)
            .build()
        check(track.state == AudioTrack.STATE_INITIALIZED) { str(R.string.error_audio_output_unavailable) }
        track.play()
        audioTrack = track
        audioTrackRate = sampleRate
        return track
    }

    private suspend fun writePcm(track: AudioTrack, samples: FloatArray) {
        var offset = 0
        while (offset < samples.size) {
            currentCoroutineContext().ensureActive()
            val written = track.write(
                samples, offset, samples.size - offset, AudioTrack.WRITE_BLOCKING,
            )
            if (written < 0) {
                throw IllegalStateException(str(R.string.error_audio_playback_failed, written))
            }
            offset += written
        }
    }

    private fun releaseAudioTrack() {
        audioTrack?.let { track ->
            runCatching { track.pause() }
            runCatching { track.flush() }
            runCatching { track.stop() }
            runCatching { track.release() }
        }
        audioTrack = null
        audioTrackRate = 0
    }

    override fun onCleared() {
        stopSpeaking()
        transcriptionJob?.cancel()
        super.onCleared()
    }

    companion object {
        const val STANDALONE_SPEAKING_KEY = "speech-mode-draft"
    }
}
