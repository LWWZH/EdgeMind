package com.lwwzh.edgemind

import com.lwwzh.edgemind.ui.AudioMode
import com.lwwzh.edgemind.ui.ModelsSection
import com.lwwzh.edgemind.ui.Studio
import com.lwwzh.edgemind.ui.TextMode
import com.lwwzh.edgemind.ui.VisualMode
import com.lwwzh.edgemind.ui.modelsSectionForStudio
import com.lwwzh.edgemind.ui.modelsSectionIndex
import org.junit.Assert.assertEquals
import org.junit.Test

class StudioNavTest {

    @Test
    fun studios_haveExpectedDefaultModes() {
        assertEquals(3, Studio.entries.size)
        // Cold start (EdgeMindNav) lands on first entries: Text/Chat, Audio/Speech, Visual/Image.
        assertEquals(TextMode.CHAT, TextMode.entries.first())
        assertEquals(AudioMode.SPEECH, AudioMode.entries.first())
        assertEquals(VisualMode.IMAGE, VisualMode.entries.first())
    }

    @Test
    fun modelsSectionForStudio_mapsEachStudioToItsEngine() {
        assertEquals(ModelsSection.TEXT, modelsSectionForStudio(Studio.TEXT))
        assertEquals(ModelsSection.SPEECH, modelsSectionForStudio(Studio.AUDIO))
        assertEquals(ModelsSection.IMAGE, modelsSectionForStudio(Studio.VISUAL))
    }

    @Test
    fun sectionIndex_withoutDownloadedModels_pointsAtCatalogHeaders() {
        val llmGroups = listOf(2, 1)
        val audioGroups = listOf(2, 1)
        assertEquals(
            1,
            modelsSectionIndex(ModelsSection.TEXT, 0, 0, 0, llmGroups, audioGroups),
        )
        assertEquals(
            10,
            modelsSectionIndex(ModelsSection.SPEECH, 0, 0, 0, llmGroups, audioGroups),
        )
        assertEquals(
            16,
            modelsSectionIndex(ModelsSection.IMAGE, 0, 0, 0, llmGroups, audioGroups),
        )
    }

    @Test
    fun sectionIndex_withDownloadedModels_pointsAtOnDeviceHeaders() {
        val llmGroups = listOf(4)
        val audioGroups = listOf(1)
        assertEquals(
            1,
            modelsSectionIndex(ModelsSection.TEXT, 2, 3, 1, llmGroups, audioGroups),
        )
        assertEquals(
            4,
            modelsSectionIndex(ModelsSection.SPEECH, 2, 3, 1, llmGroups, audioGroups),
        )
        assertEquals(
            8,
            modelsSectionIndex(ModelsSection.IMAGE, 2, 3, 1, llmGroups, audioGroups),
        )
    }
}
