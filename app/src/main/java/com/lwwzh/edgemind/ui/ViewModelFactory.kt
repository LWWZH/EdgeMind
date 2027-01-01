package com.lwwzh.edgemind.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import com.lwwzh.edgemind.di.AppContainer
import com.lwwzh.edgemind.ui.audio.SpeechViewModel
import com.lwwzh.edgemind.ui.chat.ChatViewModel
import com.lwwzh.edgemind.ui.create.CreateViewModel
import com.lwwzh.edgemind.ui.models.ModelsViewModel
import com.lwwzh.edgemind.ui.settings.SettingsViewModel

class ViewModelFactory(private val container: AppContainer) : ViewModelProvider.Factory {

    /**
     * Single shared speech ViewModel instance (issue #4): the in-Chat
     * Transcribe/read-aloud shortcuts and the Audio Studio Speech mode must
     * operate on one AudioTrack/engine owner, so ChatViewModel and the
     * SpeechViewModel lookup both receive this instance. Returning it through
     * [create] still lets the Nav host's ViewModelStore own its lifecycle.
     */
    private val sharedSpeechViewModel: SpeechViewModel by lazy { SpeechViewModel(container) }

    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T = when (modelClass) {
        ChatViewModel::class.java -> ChatViewModel(container, sharedSpeechViewModel) as T
        SpeechViewModel::class.java -> sharedSpeechViewModel as T
        CreateViewModel::class.java -> CreateViewModel(container) as T
        ModelsViewModel::class.java -> ModelsViewModel(container) as T
        SettingsViewModel::class.java -> SettingsViewModel(container) as T
        else -> throw IllegalArgumentException("Unknown ViewModel class: ${modelClass.name}")
    }
}
