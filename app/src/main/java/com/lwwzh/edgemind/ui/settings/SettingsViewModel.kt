package com.lwwzh.edgemind.ui.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.lwwzh.edgemind.core.data.AppSettings
import com.lwwzh.edgemind.core.data.ThemeMode
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import com.lwwzh.edgemind.di.AppContainer

class SettingsViewModel(private val container: AppContainer) : ViewModel() {

    private val _settings = MutableStateFlow(AppSettings())
    val settings: StateFlow<AppSettings> = _settings.asStateFlow()

    init {
        viewModelScope.launch {
            container.settingsRepository.settings.collect { _settings.value = it }
        }
    }

    private fun update(transform: (AppSettings) -> AppSettings) {
        viewModelScope.launch {
            container.settingsRepository.update(transform)
        }
    }

    fun setSystemPrompt(value: String) = update { it.copy(systemPrompt = value) }
    fun setTemperature(value: Float) = update { it.copy(temperature = value) }
    fun setTopP(value: Float) = update { it.copy(topP = value) }
    fun setTopK(value: Int) = update { it.copy(topK = value) }
    fun setRepeatPenalty(value: Float) = update { it.copy(repeatPenalty = value) }
    fun setMaxTokens(value: Int) = update { it.copy(maxTokens = value) }
    fun setContextSize(value: Int) = update { it.copy(contextSize = value) }
    fun setThreadCount(value: Int) = update { it.copy(threadCount = value) }
    fun setTtsVoice(value: String) =
        update { it.copy(ttsVoice = value.trim().takeIf { voice -> voice.isNotEmpty() }) }

    fun setTtsSpeed(value: Float) = update { it.copy(ttsSpeed = value) }

    fun setThemeMode(value: ThemeMode) = update { it.copy(themeMode = value) }
    fun setDynamicColor(value: Boolean) = update { it.copy(dynamicColor = value) }
}
