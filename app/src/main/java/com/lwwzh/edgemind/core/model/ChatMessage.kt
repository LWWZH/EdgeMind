package com.lwwzh.edgemind.core.model

enum class Role(val wire: String) {
    SYSTEM("system"),
    USER("user"),
    ASSISTANT("assistant");

    companion object {
        fun fromWire(value: String): Role = entries.firstOrNull { it.wire == value } ?: USER
    }
}

/** A single exchange line, shared by inference, persistence and UI layers. */
data class ChatMessage(
    val role: Role,
    val content: String,
    val timestampMillis: Long = System.currentTimeMillis(),
    val attachments: List<AttachmentRef> = emptyList(),
    /** Measured generation speed for assistant messages, null when unknown. */
    val tokensPerSecond: Float? = null,
    /** Approximate number of generated tokens for assistant messages. */
    val generatedTokens: Int? = null,
)
