package com.lwwzh.edgemind.ui

import androidx.annotation.StringRes
import com.lwwzh.edgemind.R

/**
 * Pure navigation model for the three studios (issue #4).
 *
 * No Compose/Android runtime state lives here so JVM unit tests can pin the
 * default modes and the studio-to-Models-kind mapping. Selection state
 * itself is `rememberSaveable` in [EdgeMindNav] (manual state, per repo
 * invariant); cold start always lands on [Studio.TEXT] / [TextMode.CHAT].
 * Studio CTAs preselect a Models kind directly (issue #8) — there is no
 * scroll-to-section index computation any more.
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

/**
 * Engine kind inside Models that a model CTA should preselect (issue #8;
 * formerly the scroll-to section anchor).
 */
enum class ModelsSection {
    TEXT,
    SPEECH,
    IMAGE,
}

/** The Models kind a studio's header/CTA defaults to. */
fun modelsSectionForStudio(studio: Studio): ModelsSection = when (studio) {
    Studio.TEXT -> ModelsSection.TEXT
    Studio.AUDIO -> ModelsSection.SPEECH
    Studio.VISUAL -> ModelsSection.IMAGE
}
