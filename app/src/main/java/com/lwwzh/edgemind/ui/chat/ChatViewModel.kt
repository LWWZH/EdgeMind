package com.lwwzh.edgemind.ui.chat

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.annotation.StringRes
import com.lwwzh.edgemind.R
import com.lwwzh.edgemind.core.data.AppSettings
import com.lwwzh.edgemind.core.data.AttachmentRepository
import com.lwwzh.edgemind.core.data.ChatSession
import com.lwwzh.edgemind.core.inference.AudioEngineState
import com.lwwzh.edgemind.core.inference.EngineState
import com.lwwzh.edgemind.core.inference.SdEngineState
import com.lwwzh.edgemind.core.model.AttachmentKind
import com.lwwzh.edgemind.core.model.AttachmentRef
import com.lwwzh.edgemind.core.model.ChatMessage
import com.lwwzh.edgemind.core.model.Role
import com.lwwzh.edgemind.di.AppContainer
import com.lwwzh.edgemind.ui.audio.SpeechText
import com.lwwzh.edgemind.ui.audio.SpeechViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.io.File

class ChatViewModel(
    private val container: AppContainer,
    /** Shared speech engine logic, also backing the Audio Studio Speech mode. */
    val speechViewModel: SpeechViewModel = SpeechViewModel(container),
) : ViewModel() {

    private fun str(@StringRes id: Int, vararg args: Any): String =
        container.appContext.getString(id, *args)

    val sessions: StateFlow<List<ChatSession>> = container.chatRepository.sessions

    val settings: StateFlow<AppSettings> = container.settingsRepository.settings
        .stateIn(viewModelScope, SharingStarted.Eagerly, AppSettings())

    val engineState: StateFlow<EngineState> = container.llmEngine.state

    val audioEngineState: StateFlow<AudioEngineState> = container.audioEngine.state

    // Speech state lives in the shared SpeechViewModel (issue #4); these
    // aliases keep ChatScreen's collection sites unchanged.
    val transcribingAttachmentId: StateFlow<String?> = speechViewModel.transcribingAttachmentId

    val speakingKey: StateFlow<String?> = speechViewModel.speakingKey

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
    private var autoLoadAttemptedForPath: String? = null

    // Draft input lives here (not in ChatScreen composition) so it survives
    // studio/mode switches within the app session (issue #4, Phase 3).
    private val _draftInput = MutableStateFlow("")
    val draftInput: StateFlow<String> = _draftInput

    fun onDraftInputChange(value: String) {
        _draftInput.value = value
    }

    fun clearDraftInput() {
        _draftInput.value = ""
    }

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
     * Transcribes an audio attachment with the selected ASR model (shared
     * [SpeechViewModel] logic) and appends the transcript as a new user
     * message, so the LLM can reason over it in later turns. The original
     * message (and its placeholder semantics) is untouched. Loading ASR
     * unloads the resident LLM (memory policy); the previously active LLM is
     * reloaded afterwards when one was selected. The standalone Speech mode
     * path does not restore the LLM (see [SpeechViewModel.transcribeFile]).
     */
    fun transcribeAttachment(attachment: AttachmentRef) {
        if (speechViewModel.isTranscribing.value) return
        if (_isGenerating.value) {
            _errorMessage.value = str(R.string.error_stop_reply_before_transcribing)
            return
        }
        speechViewModel.stopSpeaking()
        viewModelScope.launch {
            var restoreLlmPath: String? = null
            var appended = false
            try {
                val current = container.settingsRepository.settings.first()
                restoreLlmPath = (engineState.value as? EngineState.Loaded)?.modelPath
                    ?: current.activeModelPath?.takeIf { File(it).isFile }
                val text = speechViewModel.transcribeFile(
                    File(attachment.path),
                    attachment.fileName,
                    attachment.id,
                ) ?: return@launch
                val session = currentSession.value ?: return@launch
                val transcript = ChatMessage(
                    role = Role.USER,
                    content = SpeechText.transcriptMessageContent(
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
                if (appended && restoreLlmPath != null) {
                    loadModel(restoreLlmPath, showErrors = false)
                }
            }
        }
    }

    /**
     * Toggles read-aloud for an assistant [message] via the shared
     * [SpeechViewModel]; tapping again while speaking stops. The
     * stop-the-reply guard stays here: starting read-aloud is refused while
     * a reply streams (toggling off is always allowed).
     */
    fun speakMessage(message: ChatMessage) {
        if (speechViewModel.speakingKey.value == SpeechText.messageSpeechKey(message)) {
            speechViewModel.stopSpeaking()
            return
        }
        if (_isGenerating.value) return
        speechViewModel.speakMessage(message)
    }

    fun stopSpeaking() {
        speechViewModel.stopSpeaking()
    }

    override fun onCleared() {
        stopSpeaking()
        super.onCleared()
    }

    /**
     * Appends an externally produced user message (e.g. a transcript sent
     * from the Audio Studio Speech mode) to the active session, creating one
     * when needed. Does not start generation.
     */
    fun appendUserMessage(content: String) {
        viewModelScope.launch {
            val session = ensureSession()
            val message = ChatMessage(role = Role.USER, content = content)
            // Re-read the latest persisted copy so a reply finishing in the
            // background is not overwritten by this append.
            val latest = container.chatRepository.sessions.value
                .firstOrNull { it.id == session.id } ?: session
            container.chatRepository.saveSession(
                latest.copy(messages = latest.messages + message)
            )
        }
    }

    /**
     * Appends an externally produced assistant message (e.g. an image generated
     * in Visual Studio) to the active session, creating one when needed.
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
            val latest = container.chatRepository.sessions.value
                .firstOrNull { it.id == session.id } ?: session
            container.chatRepository.saveSession(
                latest.copy(messages = latest.messages + message)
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
