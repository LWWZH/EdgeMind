package com.lwwzh.edgemind.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import com.lwwzh.edgemind.di.AppContainer
import com.lwwzh.edgemind.ui.chat.ChatViewModel
import com.lwwzh.edgemind.ui.create.CreateViewModel
import com.lwwzh.edgemind.ui.models.ModelsViewModel
import com.lwwzh.edgemind.ui.settings.SettingsViewModel

class ViewModelFactory(private val container: AppContainer) : ViewModelProvider.Factory {

    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T = when (modelClass) {
        ChatViewModel::class.java -> ChatViewModel(container) as T
        CreateViewModel::class.java -> CreateViewModel(container) as T
        ModelsViewModel::class.java -> ModelsViewModel(container) as T
        SettingsViewModel::class.java -> SettingsViewModel(container) as T
        else -> throw IllegalArgumentException("Unknown ViewModel class: ${modelClass.name}")
    }
}
