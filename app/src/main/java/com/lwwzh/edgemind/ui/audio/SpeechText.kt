package com.lwwzh.edgemind.ui.audio

import com.lwwzh.edgemind.core.model.ChatMessage

/**
 * Pure text shaping for speech (Markdown → speakable text, chunking, transcript
 * formatting). No Android/framework dependencies so JVM unit tests can call it,
 * per repo convention for helpers extracted from a ViewModel.
 */
object SpeechText {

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
}
