package com.lwwzh.edgemind.core.model

enum class AttachmentKind(val wire: String) {
    IMAGE("image"),
    VIDEO("video"),
    AUDIO("audio"),
    TEXT("text"),
    FILE("file");

    companion object {
        fun fromWire(value: String): AttachmentKind =
            entries.firstOrNull { it.wire == value } ?: FILE
    }
}

/**
 * A file attached to a chat message, copied into app-private storage.
 *
 * [path] is the absolute path of the copy. For [AttachmentKind.TEXT] the readable
 * content (truncated for the model's context) is kept in [extractedText] and
 * injected into the prompt; images/files are shown in the UI and referenced by
 * name in the prompt.
 */
data class AttachmentRef(
    val id: String,
    val fileName: String,
    val mimeType: String,
    val kind: AttachmentKind,
    val path: String,
    val sizeBytes: Long,
    val extractedText: String? = null,
)
