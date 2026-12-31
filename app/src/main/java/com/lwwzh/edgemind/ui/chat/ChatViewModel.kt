package com.lwwzh.edgemind.ui.chat

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.lwwzh.edgemind.core.data.AppSettings
import com.lwwzh.edgemind.core.data.AttachmentRepository
import com.lwwzh.edgemind.core.data.ChatSession
import com.lwwzh.edgemind.core.inference.EngineState
import com.lwwzh.edgemind.core.model.AttachmentKind
import com.lwwzh.edgemind.core.model.AttachmentRef
import com.lwwzh.edgemind.core.model.ChatMessage
import com.lwwzh.edgemind.core.model.Role
import com.lwwzh.edgemind.di.AppContainer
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

class ChatViewModel(private val container: AppContainer) : ViewModel() {

    val sessions: StateFlow<List<ChatSession>> = container.chatRepository.sessions

    val settings: StateFlow<AppSettings> = container.settingsRepository.settings
        .stateIn(viewModelScope, SharingStarted.Eagerly, AppSettings())

    val engineState: StateFlow<EngineState> = container.llmEngine.state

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
        viewModelScope.launch {
            val path = container.settingsRepository.settings.first().activeModelPath
            if (!path.isNullOrBlank() && autoLoadAttemptedForPath != path && File(path).isFile) {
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
                _errorMessage.value = e.message ?: "Could not import attachments"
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
                container.llmEngine.loadModel(
                    modelPath,
                    current.contextSize,
                    current.threadCount,
                    projectorPath = container.modelRepository.projectorForPath(modelPath)?.absolutePath,
                )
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
                    _errorMessage.value = e.message ?: "Could not load the model"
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
                _errorMessage.value = e.message ?: "Generation failed"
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
