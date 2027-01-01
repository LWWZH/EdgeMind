package com.lwwzh.edgemind

import com.lwwzh.edgemind.core.inference.SynthesisParams
import com.lwwzh.edgemind.core.inference.TranscriptionParams
import com.lwwzh.edgemind.core.model.AttachmentKind
import com.lwwzh.edgemind.core.model.AttachmentRef
import com.lwwzh.edgemind.core.model.ChatMessage
import com.lwwzh.edgemind.core.model.Role
import com.lwwzh.edgemind.core.models.AudioFileEntry
import com.lwwzh.edgemind.core.models.AudioTask
import com.lwwzh.edgemind.core.models.AudioCatalogModel
import com.lwwzh.edgemind.ui.audio.SpeechText
import com.lwwzh.edgemind.ui.chat.ChatViewModel
import com.lwwzh.edgemind.ui.formatBytes
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ChatViewModelTest {

    private fun message(role: Role, content: String, ts: Long = 0L) =
        ChatMessage(role = role, content = content, timestampMillis = ts)

    private fun attachment(
        id: String,
        kind: AttachmentKind,
        extractedText: String? = null,
        fileName: String = "$id.txt",
    ) = AttachmentRef(
        id = id,
        fileName = fileName,
        mimeType = if (kind == AttachmentKind.IMAGE) "image/png" else "text/plain",
        kind = kind,
        path = "/tmp/$id",
        sizeBytes = 1024,
        extractedText = extractedText,
    )

    @Test
    fun trim_keepsNewestMessagesWithinBudget() {
        val messages = listOf(
            message(Role.USER, "a".repeat(400), ts = 1),       // ~100 tokens
            message(Role.ASSISTANT, "b".repeat(400), ts = 2),  // ~100 tokens
            message(Role.USER, "c".repeat(400), ts = 3),       // ~100 tokens
        )
        val trimmed = ChatViewModel.trimHistoryToTokenBudget(messages, budgetTokens = 150)
        assertEquals(1, trimmed.size)
        assertEquals(messages[2], trimmed[0])
    }

    @Test
    fun trim_alwaysKeepsMostRecentMessage() {
        val messages = listOf(
            message(Role.USER, "x".repeat(40_000), ts = 1),
            message(Role.USER, "latest", ts = 2),
        )
        val trimmed = ChatViewModel.trimHistoryToTokenBudget(messages, budgetTokens = 16)
        assertEquals(listOf(messages[1]), trimmed)
    }

    @Test
    fun attachment_textIsInlinedIntoPromptCopy() {
        val original = message(
            Role.USER,
            "Summarize this",
            ts = 1,
        ).copy(attachments = listOf(attachment("t1", AttachmentKind.TEXT, extractedText = "hello file content")))
        val prompted = ChatViewModel.withAttachmentsForPrompt(listOf(original))

        assertEquals(1, prompted.size)
        assertTrue(prompted[0].content.startsWith("Summarize this"))
        assertTrue(prompted[0].content.contains("hello file content"))
        assertTrue(prompted[0].content.contains("--- Attached text file: t1.txt ---"))
        // Stored message is untouched (only references).
        assertEquals("Summarize this", original.content)
    }

    @Test
    fun attachment_mediaIsLeftForTheEngine() {
        // IMAGE/VIDEO/AUDIO are not inlined here: the engine either turns them
        // into multimodal markers (projector models) or placeholders.
        val original = message(Role.USER, "look at this", ts = 1).copy(
            attachments = listOf(
                attachment("i1", AttachmentKind.IMAGE, fileName = "photo.png"),
                attachment("v1", AttachmentKind.VIDEO, fileName = "clip.mp4"),
                attachment("a1", AttachmentKind.AUDIO, fileName = "note.m4a"),
            )
        )
        val prompted = ChatViewModel.withAttachmentsForPrompt(listOf(original))

        assertEquals("look at this", prompted[0].content)
        assertEquals(3, prompted[0].attachments.size)
    }

    @Test
    fun attachment_budgetIsAllocatedNewestFirst() {
        val oldestText = "OLDEST_HEAD" + "o".repeat(10_000) + "OLDEST_TAIL"
        val newestText = "NEWEST_HEAD" + "n".repeat(10_000) + "NEWEST_TAIL"
        val messages = listOf(
            message(Role.USER, "old", ts = 1).copy(
                attachments = listOf(attachment("old", AttachmentKind.TEXT, extractedText = oldestText))
            ),
            message(Role.USER, "new", ts = 2).copy(
                attachments = listOf(attachment("new", AttachmentKind.TEXT, extractedText = newestText))
            ),
        )
        val prompted = ChatViewModel.withAttachmentsForPrompt(messages)

        // Newest attachment fits fully; oldest is truncated to the remaining budget.
        assertTrue(prompted[1].content.contains("NEWEST_TAIL"))
        assertFalse(prompted[0].content.contains("OLDEST_TAIL"))
        assertTrue(prompted[0].content.contains("[... attachment truncated ...]"))
    }

    @Test
    fun transcript_shapedAsUserMessage() {
        val content = SpeechText.transcriptMessageContent(
            "Transcript of attached audio \"%1\$s\":\n\n%2\$s",
            "meeting.m4a",
            "  hello world  ",
        )
        assertEquals("Transcript of attached audio \"meeting.m4a\":\n\nhello world", content)
    }

    @Test
    fun speech_stripsMarkdownMarkers() {
        val spoken = SpeechText.stripMarkdownForSpeech(
            "# Title\n\nSome **bold** and [a link](https://example.com) here.\n" +
                "- first item\n2. second\n\n| A | B |\n|---|---|\n| 1 | 2 |"
        )
        assertEquals("Title\n\nSome bold and a link here.\nfirst item\nsecond\n\nA, B\n1, 2", spoken)
    }

    @Test
    fun speech_chunksPackWholeSentences() {
        // 40 is the minimum chunk size; the first two sentences pack together,
        // the third would overflow and starts a new chunk.
        val chunks = SpeechText.chunkForSpeech(
            "Alpha one here. Beta two here! Gamma three?", maxChars = 40,
        )
        assertEquals(listOf("Alpha one here. Beta two here!", "Gamma three?"), chunks)
    }

    @Test
    fun speech_chunksSplitOverlongSentence() {
        val text = "alpha beta gamma delta epsilon zeta eta theta"
        val chunks = SpeechText.chunkForSpeech(text, maxChars = 40)
        assertTrue(chunks.size > 1)
        assertTrue(chunks.all { it.length <= 40 })
        assertEquals(text, chunks.joinToString(" "))
    }

    @Test
    fun synthesisParams_speedIsCoercedAndVoiceTrimmed() {
        assertEquals(2.0f, SynthesisParams(speed = 9f).normalized().speed, 0.0f)
        assertEquals(0.5f, SynthesisParams(speed = 0.1f).normalized().speed, 0.0f)
        assertEquals(null, SynthesisParams(voiceId = "  ").normalized().voiceId)
        assertEquals("alba", SynthesisParams(voiceId = " alba ").normalized().voiceId)
    }

    @Test
    fun transcriptionParams_blankLanguageBecomesNull() {
        assertEquals(null, TranscriptionParams(language = " ").normalized().language)
        assertEquals("en", TranscriptionParams(language = " en ").normalized().language)
    }

    @Test
    fun audioPackage_completenessRequiresEveryFile() {
        val catalog = AudioCatalogModel(
            id = "pkg",
            title = "Pkg",
            family = "pocket_tts_small",
            task = AudioTask.TTS,
            descriptionRes = R.string.app_name,
            files = listOf(
                AudioFileEntry("model.gguf", "https://example.com/m", 10),
                AudioFileEntry("embeddings/alba.safetensors", "https://example.com/a", 5),
            ),
            license = "CC-BY-4.0",
        )
        assertEquals(15L, catalog.totalSizeBytes)
        assertFalse(catalog.isPackageComplete(setOf("model.gguf")))
        assertTrue(catalog.isPackageComplete(setOf("model.gguf", "embeddings/alba.safetensors")))
    }

    @Test
    fun formatBytes_scalesUnits() {
        assertEquals("512 B", formatBytes(512, java.util.Locale.US))
        assertEquals("1.5 KiB", formatBytes(1536, java.util.Locale.US))
        assertEquals("1.0 MiB", formatBytes(1024 * 1024, java.util.Locale.US))
    }
}
