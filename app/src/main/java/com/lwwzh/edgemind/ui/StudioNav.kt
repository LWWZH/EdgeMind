package com.lwwzh.edgemind.ui

import androidx.annotation.StringRes
import com.lwwzh.edgemind.R

/**
 * Pure navigation model for the three studios (issue #4).
 *
 * No Compose/Android runtime state lives here so JVM unit tests can pin the
 * default modes and the Models section anchor computation. Selection state
 * itself is `rememberSaveable` in [EdgeMindNav] (manual state, per repo
 * invariant); cold start always lands on [Studio.TEXT] / [TextMode.CHAT].
 */
enum class Studio(
    @StringRes val barLabelRes: Int,
    @StringRes val fullNameRes: Int,
) {
    TEXT(R.string.studio_text_bar, R.string.studio_text_full),
    AUDIO(R.string.studio_audio_bar, R.string.studio_audio_full),
    VISUAL(R.string.studio_visual_bar, R.string.studio_visual_full),
}

enum class TextMode(@StringRes val labelRes: Int) {
    CHAT(R.string.mode_chat),
    AGENT_WORK(R.string.mode_agent_work),
}

enum class AudioMode(@StringRes val labelRes: Int) {
    SPEECH(R.string.mode_speech),
    MUSIC(R.string.mode_music),
}

enum class VisualMode(@StringRes val labelRes: Int) {
    IMAGE(R.string.mode_image),
    VIDEO(R.string.mode_video),
}

/** Non-studio destinations presented over the current studio. */
enum class Overlay {
    NONE,
    MODELS,
    SETTINGS,
}

/** Engine section inside Models that a model CTA should scroll to. */
enum class ModelsSection {
    TEXT,
    SPEECH,
    IMAGE,
}

/** The Models section a studio's header/CTA defaults to. */
fun modelsSectionForStudio(studio: Studio): ModelsSection = when (studio) {
    Studio.TEXT -> ModelsSection.TEXT
    Studio.AUDIO -> ModelsSection.SPEECH
    Studio.VISUAL -> ModelsSection.IMAGE
}

/**
 * LazyColumn index of the anchor item for [section] in ModelsScreen.
 *
 * Mirrors ModelsScreen's item order exactly:
 * intro, downloaded-header, [text rows | empty row],
 * [audio downloaded header + rows], [image downloaded header + rows],
 * import, LLM catalog header, [family header + rows]*,
 * speech catalog header, [task header + rows]*, image catalog header, …
 * Kept in sync by [com.lwwzh.edgemind.StudioNavTest].
 */
fun modelsSectionIndex(
    section: ModelsSection,
    localTextCount: Int,
    localAudioCount: Int,
    localSdCount: Int,
    llmGroupSizes: List<Int>,
    audioGroupSizes: List<Int>,
): Int {
    var next = 0
    next++ // intro
    val downloadedHeader = next
    next++ // downloaded-header
    next += if (localTextCount == 0) 1 else localTextCount // empty row or text rows
    var audioDownloadedHeader: Int? = null
    if (localAudioCount > 0) {
        audioDownloadedHeader = next
        next++
        next += localAudioCount
    }
    var sdDownloadedHeader: Int? = null
    if (localSdCount > 0) {
        sdDownloadedHeader = next
        next++
        next += localSdCount
    }
    next++ // import button
    next++ // LLM catalog header
    for (size in llmGroupSizes) {
        next++ // family header
        next += size
    }
    val audioCatalogHeader = next
    next++
    for (size in audioGroupSizes) {
        next++ // task header
        next += size
    }
    val sdCatalogHeader = next
    return when (section) {
        ModelsSection.TEXT -> downloadedHeader
        ModelsSection.SPEECH -> audioDownloadedHeader ?: audioCatalogHeader
        ModelsSection.IMAGE -> sdDownloadedHeader ?: sdCatalogHeader
    }
}
