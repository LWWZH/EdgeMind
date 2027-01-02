package com.lwwzh.edgemind

import com.lwwzh.edgemind.ui.AudioMode
import com.lwwzh.edgemind.ui.ModelsSection
import com.lwwzh.edgemind.ui.Studio
import com.lwwzh.edgemind.ui.TextMode
import com.lwwzh.edgemind.ui.VisualMode
import com.lwwzh.edgemind.ui.modelsSectionForStudio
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

    // Issue #8: studio CTAs preselect the Models kind (and a derived
    // On-device/Discover segment) directly. The old LazyColumn scroll-index
    // computation (`modelsSectionIndex`) is gone; segment derivation is
    // pinned in ModelsCatalogLogicTest.segmentForKind_*.
}
