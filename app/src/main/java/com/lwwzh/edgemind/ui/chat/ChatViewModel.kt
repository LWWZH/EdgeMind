package com.lwwzh.edgemind.ui.chat

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.annotation.StringRes
import com.lwwzh.edgemind.R
import com.lwwzh.edgemind.core.data.AppSettings
import com.lwwzh.edgemind.core.data.AttachmentRepository
import com.lwwzh.edgemind.core.data.ChatSession
import com.lwwzh.edgemind.core.inference.AudioEngineState
import com.lwwzh.edgemind.core.inference.AudioModelInfo
import com.lwwzh.edgemind.core.inference.EngineState
import com.lwwzh.edgemind.core.inference.MediaDecoder
import com.lwwzh.edgemind.core.inference.SdEngineState
import com.lwwzh.edgemind.core.inference.SynthesisParams
import com.lwwzh.edgemind.core.inference.TranscriptionParams
import com.lwwzh.edgemind.core.model.AttachmentKind
import com.lwwzh.edgemind.core.model.AttachmentRef
import com.lwwzh.edgemind.core.model.ChatMessage
import com.lwwzh.edgemind.core.model.Role
import com.lwwzh.edgemind.core.models.AudioTask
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
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.io.File

class ChatViewModel(private val container: AppContainer) : ViewModel() {

    private fun str(@StringRes id: Int, vararg args: Any): String =
        container.appContext.getString(id, *args)

    val sessions: StateFlow<List<ChatSession>> = container.chatRepository.sessions

    val settings: StateFlow<AppSettings> = container.settingsRepository.settings
        .stateIn(viewModelScope, SharingStarted.Eagerly, AppSettings())

    val engineState: StateFlow<EngineState> = container.llmEngine.state

    val audioEngineState: StateFlow<AudioEngineState> = container.audioEngine.state

    private val _transcribingAttachmentId = MutableStateFlow<String?>(null)
    val transcribingAttachmentId: StateFlow<String?> = _transcribingAttachmentId

    private val _speakingKey = MutableStateFlow<String?>(null)
    val speakingKey: StateFlow<String?> = _speakingKey

    private val _activeSessionId = MutableStateFlow<String?>(null)
    val activeSessionId: StateFlow<String?> = _activeSessionId

    val currentSession: StateFlow<ChatSession?> = combine(sessions, _activeSessionId) { list, id ->
        list.firstOrNull { it.id == id } ?: list.firstOrNull()
    }.stateIn(viewModelScope, SharingStarted.Eagerly, null)

    private val _streamingText = MutableStateFlow<String?>(null)
    val streamingText: StateFlow<String?> = _streamingText

    private val _isGenerating = MutableStateFlow(false)
    val isGenerating: StateFlow<Boolean> = _isGenerating

    private val _errorMessage = MutableStateFlow<String?>(null)
    val errorMessage: StateFlow<String?> = _errorMessage

    private val _pendingAttachments = MutableStateFlow<List<AttachmentRef>>(emptyList())
    val pendingAttachments: StateFlow<List<AttachmentRef>> = _pendingAttachments

    private val _importingAttachments = MutableStateFlow(false)
    val importingAttachments: StateFlow<Boolean> = _importingAttachments

    private var generationJob: Job? = null
    private var transcriptionJob: Job? = null
    private var speakingJob: Job? = null
    private var autoLoadAttemptedForPath: String? = null

    @Volatile
    private var audioTrack: AudioTrack? = null

    @Volatile
    private var audioTrackRate: Int = 0

    init {
        viewModelScope.launch {
            sessions.collect { list ->
                val current = _activeSessionId.value
                if (current == null || list.none { it.id == current }) {
                    _activeSessionId.value = list.firstOrNull()?.id
                }
            }
        }
        // Re-load the previously active model once, so reopening the chat is instant.
        // Skipped while a speech/image model is resident: the one-engine memory
        // policy means loading the LLM here would unload it out from under the user.
        viewModelScope.launch {
            val path = container.settingsRepository.settings.first().activeModelPath
            val audioResident = container.audioEngine.state.value is AudioEngineState.Loaded ||
                container.audioEngine.state.value is AudioEngineState.Loading
            val sdResident = container.sdEngine.state.value is SdEngineState.Loaded ||
                container.sdEngine.state.value is SdEngineState.Loading
            if (!path.isNullOrBlank() && autoLoadAttemptedForPath != path && File(path).isFile &&
                !audioResident && !sdResident
            ) {
                autoLoadAttemptedForPath = path
                loadModel(path, showErrors = false)
            }
        }
    }

    fun selectSession(id: String) {
        if (_isGenerating.value) return
        _activeSessionId.value = id
    }

    fun newChat() {
        if (_isGenerating.value) return
        viewModelScope.launch {
            val loaded = engineState.value as? EngineState.Loaded
            val session = container.chatRepository.createSession(loaded?.modelPath)
            _activeSessionId.value = session.id
        }
    }

    fun deleteSession(id: String) {
        if (_isGenerating.value) return
        viewModelScope.launch {
            val session = sessions.value.firstOrNull { it.id == id }
            container.chatRepository.deleteSession(id)
            session?.let { deleteAttachmentFiles(it) }
        }
    }

    fun clearCurrentSession() {
        if (_isGenerating.value) return
        val session = currentSession.value ?: return
        viewModelScope.launch {
            container.chatRepository.clearMessages(session.id)
            deleteAttachmentFiles(session)
        }
    }

    private fun deleteAttachmentFiles(session: ChatSession) {
        session.messages.flatMap { it.attachments }.forEach { container.attachmentRepository.delete(it) }
    }

    fun importAttachments(uris: List<Uri>) {
        if (uris.isEmpty() || _importingAttachments.value) return
        viewModelScope.launch {
            _importingAttachments.value = true
            try {
                val slots = (AttachmentRepository.MAX_ATTACHMENTS_PER_MESSAGE -
                    _pendingAttachments.value.size).coerceAtLeast(0)
                val result = container.attachmentRepository.importUris(uris, slots)
                if (result.imported.isNotEmpty()) {
                    _pendingAttachments.value = _pendingAttachments.value + result.imported
                }
                result.errors.firstOrNull()?.let { _errorMessage.value = it }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                _errorMessage.value = e.message ?: str(R.string.error_could_not_import_attachments)
            } finally {
                _importingAttachments.value = false
            }
        }
    }

    fun removePendingAttachment(id: String) {
        val target = _pendingAttachments.value.firstOrNull { it.id == id } ?: return
        _pendingAttachments.value = _pendingAttachments.value.filter { it.id != id }
        viewModelScope.launch {
            container.attachmentRepository.delete(target)
        }
    }

    fun loadModel(modelPath: String, showErrors: Boolean = true) {
        viewModelScope.launch {
            try {
                val current = settings.value
                // Coordinator unloads any resident audio model first (memory policy).
                container.loadLlmModel(modelPath, current.contextSize, current.threadCount)
                container.settingsRepository.update { it.copy(activeModelPath = modelPath) }
                autoLoadAttemptedForPath = modelPath
                val session = currentSession.value
                if (session != null) {
                    container.chatRepository.saveSession(session.copy(modelPath = modelPath))
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                if (showErrors) {
                    _errorMessage.value = e.message ?: str(R.string.error_could_not_load_model)
                }
            }
        }
    }

    fun unloadModel() {
        stopGeneration()
        viewModelScope.launch {
            container.llmEngine.unloadModel()
            container.settingsRepository.update { it.copy(activeModelPath = null) }
            autoLoadAttemptedForPath = null
        }
    }

    fun send(text: String) {
        val trimmed = text.trim()
        val attachments = _pendingAttachments.value
        if ((trimmed.isEmpty() && attachments.isEmpty()) || _isGenerating.value) return
        _pendingAttachments.value = emptyList()
        viewModelScope.launch {
            val session = ensureSession()
            val userMessage = ChatMessage(
                role = Role.USER,
                content = trimmed,
                attachments = attachments,
            )
            val updated = session.copy(
                messages = session.messages + userMessage,
                title = if (session.messages.isEmpty()) {
                    trimmed.takeIf { it.isNotEmpty() }
                        ?.take(48)?.replace('\n', ' ')
                        ?: attachments.firstOrNull()?.fileName?.take(48)
                        ?: session.title
                } else {
                    session.title
                },
            )
            container.chatRepository.saveSession(updated)
            generateReply(updated)
        }
    }

    fun regenerate() {
        if (_isGenerating.value) return
        val session = currentSession.value ?: return
        if (session.messages.none { it.role == Role.USER }) return
        viewModelScope.launch {
            val truncated = session.messages.dropLastWhile { it.role == Role.ASSISTANT }
            val updated = session.copy(messages = truncated)
            container.chatRepository.saveSession(updated)
            generateReply(updated)
        }
    }

    fun stopGeneration() {
        container.llmEngine.requestStop()
        generationJob?.cancel()
    }

    fun consumeError() {
        _errorMessage.value = null
    }

    // ---- Speech (audio.cpp): transcribe attachments, read replies aloud ----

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
     * Transcribes an audio attachment with the selected ASR model and appends the
     * transcript as a new user message, so the LLM can reason over it in later
     * turns. The original message (and its placeholder semantics) is untouched.
     * Loading ASR unloads the resident LLM (memory policy); the previously
     * active LLM is reloaded afterwards when one was selected.
     */
    fun transcribeAttachment(attachment: AttachmentRef) {
        if (_transcribingAttachmentId.value != null) return
        if (_isGenerating.value) {
            _errorMessage.value = str(R.string.error_stop_reply_before_transcribing)
            return
        }
        stopSpeaking()
        transcriptionJob = viewModelScope.launch {
            _transcribingAttachmentId.value = attachment.id
            var restoreLlmPath: String? = null
            var appended = false
            try {
                val current = container.settingsRepository.settings.first()
                restoreLlmPath = (engineState.value as? EngineState.Loaded)?.modelPath
                    ?: current.activeModelPath?.takeIf { File(it).isFile }
                val info = ensureAudioLoaded(AudioTask.ASR) ?: return@launch
                check(info.supportsAsr) { str(R.string.error_speech_model_cannot_transcribe) }
                val decoded = MediaDecoder.decodeAudio(File(attachment.path), ASR_SAMPLE_RATE)
                    ?: throw IllegalStateException(
                        str(R.string.error_could_not_decode_audio, attachment.fileName)
                    )
                val result = container.audioEngine.transcribe(
                    decoded.samples,
                    decoded.sampleRate,
                    TranscriptionParams(),
                )
                val text = result.text.trim()
                if (text.isEmpty()) {
                    throw IllegalStateException(
                        str(R.string.error_no_speech_detected, attachment.fileName)
                    )
                }
                val session = currentSession.value ?: return@launch
                val transcript = ChatMessage(
                    role = Role.USER,
                    content = transcriptMessageContent(
                        container.appContext.getString(R.string.chat_transcript_heading),
                        attachment.fileName,
                        text,
                    ),
                )
                container.chatRepository.saveSession(
                    session.copy(messages = session.messages + transcript)
                )
                appended = true
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                _errorMessage.value = e.message ?: str(R.string.error_transcription_failed)
            } finally {
                _transcribingAttachmentId.value = null
                transcriptionJob = null
                if (appended && restoreLlmPath != null) {
                    loadModel(restoreLlmPath, showErrors = false)
                }
            }
        }
    }

    /** Toggles read-aloud for an assistant [message]; tapping again while speaking stops. */
    fun speakMessage(message: ChatMessage) {
        val key = messageSpeechKey(message)
        if (_speakingKey.value == key) {
            stopSpeaking()
            return
        }
        if (_isGenerating.value) return
        stopSpeaking()
        speakingJob = viewModelScope.launch(Dispatchers.IO) {
            _speakingKey.value = key
            try {
                val info = ensureAudioLoaded(AudioTask.TTS) ?: return@launch
                check(info.supportsTts) { str(R.string.error_speech_model_cannot_speak) }
                val current = container.settingsRepository.settings.first()
                val params = SynthesisParams(
                    voiceId = current.ttsVoice,
                    speed = current.ttsSpeed,
                )
                val chunks = chunkForSpeech(stripMarkdownForSpeech(message.content))
                for (chunkText in chunks) {
                    kotlinx.coroutines.currentCoroutineContext().ensureActive()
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
                releaseAudioTrack()
                _speakingKey.value = null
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
            kotlinx.coroutines.currentCoroutineContext().ensureActive()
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

    /**
     * Appends an externally produced assistant message (e.g. an image generated
     * on the Create tab) to the active session, creating one when needed.
     * Mirrors how [transcribeAttachment] appends its transcript.
     */
    fun appendAssistantMessage(content: String, attachment: AttachmentRef) {
        viewModelScope.launch {
            val session = ensureSession()
            val message = ChatMessage(
                role = Role.ASSISTANT,
                content = content,
                attachments = listOf(attachment),
            )
            container.chatRepository.saveSession(
                session.copy(messages = session.messages + message)
            )
        }
    }

    private suspend fun ensureSession(): ChatSession {
        currentSession.value?.let { return it }
        val loaded = engineState.value as? EngineState.Loaded
        val created = container.chatRepository.createSession(loaded?.modelPath)
        _activeSessionId.value = created.id
        return created
    }

    private fun generateReply(session: ChatSession) {
        generationJob?.cancel()
        generationJob = viewModelScope.launch {
            _isGenerating.value = true
            _streamingText.value = ""
            val builder = StringBuilder()
            var tokenCount = 0
            var firstTokenAtMillis: Long? = null
            try {
                val currentSettings = settings.value
                val promptMessages = buildPromptMessages(session.messages, currentSettings)
                container.llmEngine.generate(promptMessages, currentSettings.generationParams())
                    .collect { piece ->
                        if (firstTokenAtMillis == null) {
                            firstTokenAtMillis = System.currentTimeMillis()
                        }
                        tokenCount++
                        builder.append(piece)
                        _streamingText.value = builder.toString()
                    }
            } catch (e: CancellationException) {
                // User pressed stop: keep whatever was generated.
            } catch (e: Throwable) {
                _errorMessage.value = e.message ?: str(R.string.error_generation_failed)
            } finally {
                _isGenerating.value = false
                _streamingText.value = null
                generationJob = null
            }

            val elapsedSeconds = firstTokenAtMillis?.let { first ->
                ((System.currentTimeMillis() - first) / 1000f).coerceAtLeast(0.1f)
            }
            val tps = if (elapsedSeconds != null && tokenCount > 0) {
                tokenCount / elapsedSeconds
            } else {
                null
            }
            val latest = currentSession.value ?: session
            if (builder.isNotBlank()) {
                val assistant = ChatMessage(
                    role = Role.ASSISTANT,
                    content = builder.toString(),
                    tokensPerSecond = tps,
                    generatedTokens = tokenCount.takeIf { it > 0 },
                )
                container.chatRepository.saveSession(latest.copy(messages = latest.messages + assistant))
            }
        }
    }

    private fun buildPromptMessages(history: List<ChatMessage>, settings: AppSettings): List<ChatMessage> {
        val system = settings.systemPrompt.trim()
            .takeIf { it.isNotEmpty() }
            ?.let { ChatMessage(role = Role.SYSTEM, content = it) }
        val budgetTokens = (settings.contextSize - settings.maxTokens - 256).coerceAtLeast(512)
        val withAttachments = withAttachmentsForPrompt(history)
        val trimmed = trimHistoryToTokenBudget(withAttachments, budgetTokens)
        return listOfNotNull(system) + trimmed
    }

    companion object {
        /** Total extracted attachment text injected into one prompt, in characters. */
        const val MAX_ATTACHMENT_PROMPT_CHARS = 16_000

        /** Sample rate the shipped ASR families consume (mono F32). */
        const val ASR_SAMPLE_RATE = 16_000

        /** Stable per-message key shared by the lazy list and read-aloud state. */
        fun messageSpeechKey(message: ChatMessage): String =
            "${message.timestampMillis}-${message.content.hashCode()}"

        /**
         * Shapes a transcript into the user message appended after transcription,
         * so the stored chat reads naturally and the LLM can quote/reason over it.
         */
        fun transcriptMessageContent(format: String, fileName: String, transcript: String): String =
            String.format(format, fileName, transcript.trim())

        /**
         * Reduces Markdown to speakable plain text: links keep their label,
         * lists/headings/quotes lose their markers, table cells are joined with
         * commas, and emphasis/code markers are dropped.
         */
        fun stripMarkdownForSpeech(markdown: String): String {
            var inFence = false
            val out = mutableListOf<String>()
            for (rawLine in markdown.lineSequence()) {
                if (rawLine.trimStart().startsWith("```")) {
                    inFence = !inFence
                    continue
                }
                var line = rawLine
                if (!inFence) {
                    // Images keep alt text; links keep their label.
                    line = line.replace(Regex("!\\[([^]]*)]\\([^)]*\\)"), "$1")
                    line = line.replace(Regex("\\[([^]]*)]\\([^)]*\\)"), "$1")
                    line = line.replace(Regex("^\\s*#{1,6}\\s+"), "")
                    line = line.replace(Regex("^\\s*>\\s?"), "")
                    line = line.replace(Regex("^\\s*([-*_+])\\s+"), "")
                    line = line.replace(Regex("^\\s*\\d+[.)]\\s+"), "")
                    if (line.trim().matches(Regex("^[|:+\\-\\s]+$")) && line.contains('-')) {
                        continue // table separator row
                    }
                    if (line.contains('|')) {
                        line = line.trim().trim('|')
                            .split('|').joinToString(", ") { it.trim() }
                    }
                    line = line.replace("**", "").replace("__", "")
                        .replace("~~", "").replace("`", "")
                        .replace(Regex("(?<![\\w*])[*](?=[^\\s*])"), "")
                        .replace(Regex("(?<=[^\\s*])[*](?![\\w*])"), "")
                }
                out += line
            }
            return out.joinToString("\n")
                .replace(Regex("[ \\t]+"), " ")
                .replace(Regex("\\n{3,}"), "\n\n")
                .trim()
        }

        /**
         * Splits [text] into speakable chunks of at most [maxChars], packing
         * whole sentences where possible and hard-splitting overlong ones.
         */
        fun chunkForSpeech(text: String, maxChars: Int = 240): List<String> {
            val limit = maxChars.coerceAtLeast(40)
            val sentences = Regex("[^.!?\\n]+(?:[.!?]+['\")\\]]*\\s*|\\n+|$)")
                .findAll(text)
                .map { it.value.trim() }
                .filter { it.isNotEmpty() }
                .toList()
            val chunks = mutableListOf<String>()
            val current = StringBuilder()

            fun flush() {
                if (current.isNotEmpty()) {
                    chunks += current.toString().trim()
                    current.clear()
                }
            }

            for (sentence in sentences) {
                var rest = sentence
                while (rest.length > limit) {
                    flush()
                    val cut = rest.lastIndexOf(' ', limit).takeIf { it > limit / 2 } ?: limit
                    chunks += rest.substring(0, cut).trim()
                    rest = rest.substring(cut).trim()
                }
                if (current.isNotEmpty() && current.length + 1 + rest.length > limit) {
                    flush()
                }
                if (current.isNotEmpty()) current.append(' ')
                current.append(rest)
            }
            flush()
            return chunks
        }

        /**
         * Inlines attachment content into the prompt copy of each message (stored
         * messages keep only references). Text attachments contribute their extracted
         * text up to a shared character budget; images/files are referenced by name.
         * The current engine is text-only, so image/binary content is not readable
         * by the model — the prompt says so explicitly instead of pretending.
         */
        fun withAttachmentsForPrompt(messages: List<ChatMessage>): List<ChatMessage> {
            // Allocate the shared text budget newest-first so the latest
            // attachment is never starved by older ones in the history.
            val allocation = mutableMapOf<String, String>()
            var remainingChars = MAX_ATTACHMENT_PROMPT_CHARS
            for (message in messages.asReversed()) {
                for (attachment in message.attachments.asReversed()) {
                    if (attachment.kind == AttachmentKind.TEXT) {
                        val text = attachment.extractedText.orEmpty()
                        val take = text.take(remainingChars.coerceAtLeast(0))
                        allocation[attachment.id] = take
                        remainingChars -= take.length
                    }
                }
            }
            return messages.map { message ->
                if (message.attachments.isEmpty()) {
                    message
                } else {
                    val builder = StringBuilder(message.content)
                    message.attachments.forEach { attachment ->
                        when (attachment.kind) {
                            AttachmentKind.TEXT -> {
                                val text = attachment.extractedText.orEmpty()
                                val take = allocation[attachment.id].orEmpty()
                                builder.append("\n\n--- Attached text file: ${attachment.fileName} ---\n")
                                builder.append(take)
                                if (take.length < text.length) {
                                    builder.append("\n[... attachment truncated ...]")
                                }
                                builder.append("\n--- End of attached file: ${attachment.fileName} ---")
                            }
                            // Media kinds are handled by the engine (markers for
                            // supported models, placeholders otherwise).
                            AttachmentKind.IMAGE, AttachmentKind.VIDEO, AttachmentKind.AUDIO -> Unit
                            AttachmentKind.FILE -> builder.append(
                                "\n\n[File attachment: ${attachment.fileName} " +
                                    "(binary content is not readable by the current text model)]"
                            )
                        }
                    }
                    message.copy(content = builder.toString().trim())
                }
            }
        }

        /**
         * Drops oldest exchanges so the history fits [budgetTokens] (rough 4 chars/token
         * estimate). Always keeps the most recent message.
         */
        fun trimHistoryToTokenBudget(messages: List<ChatMessage>, budgetTokens: Int): List<ChatMessage> {
            if (messages.isEmpty()) return messages
            var remaining = budgetTokens
            val kept = mutableListOf<ChatMessage>()
            for (message in messages.asReversed()) {
                val cost = (message.content.length / 4).coerceAtLeast(1)
                if (kept.isNotEmpty() && cost > remaining) break
                kept.add(message)
                remaining -= cost
            }
            return kept.asReversed()
        }
    }
}
