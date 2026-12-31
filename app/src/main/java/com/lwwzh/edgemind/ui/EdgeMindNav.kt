package com.lwwzh.edgemind.ui

import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ChatBubble
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.viewmodel.compose.viewModel
import com.lwwzh.edgemind.di.AppContainer
import com.lwwzh.edgemind.ui.chat.ChatScreen
import com.lwwzh.edgemind.ui.chat.ChatViewModel
import com.lwwzh.edgemind.ui.models.ModelsScreen
import com.lwwzh.edgemind.ui.models.ModelsViewModel
import com.lwwzh.edgemind.ui.settings.SettingsScreen
import com.lwwzh.edgemind.ui.settings.SettingsViewModel

private enum class Tab(val label: String) {
    CHAT("Chat"),
    MODELS("Models"),
    SETTINGS("Settings"),
}

@Composable
fun EdgeMindNav(container: AppContainer, modifier: Modifier = Modifier) {
    var tab by rememberSaveable { mutableStateOf(Tab.CHAT) }
    val factory = remember(container) { ViewModelFactory(container) }

    Scaffold(
        modifier = modifier,
        bottomBar = {
            NavigationBar {
                NavigationBarItem(
                    selected = tab == Tab.CHAT,
                    onClick = { tab = Tab.CHAT },
                    icon = { Icon(Icons.Filled.ChatBubble, contentDescription = Tab.CHAT.label) },
                    label = { Text(Tab.CHAT.label) },
                )
                NavigationBarItem(
                    selected = tab == Tab.MODELS,
                    onClick = { tab = Tab.MODELS },
                    icon = { Icon(Icons.Filled.Memory, contentDescription = Tab.MODELS.label) },
                    label = { Text(Tab.MODELS.label) },
                )
                NavigationBarItem(
                    selected = tab == Tab.SETTINGS,
                    onClick = { tab = Tab.SETTINGS },
                    icon = { Icon(Icons.Filled.Settings, contentDescription = Tab.SETTINGS.label) },
                    label = { Text(Tab.SETTINGS.label) },
                )
            }
        },
    ) { padding ->
        val contentModifier = Modifier.padding(padding)
        when (tab) {
            Tab.CHAT -> {
                val chatViewModel: ChatViewModel = viewModel(factory = factory)
                ChatScreen(
                    viewModel = chatViewModel,
                    onOpenModels = { tab = Tab.MODELS },
                    modifier = contentModifier,
                )
            }
            Tab.MODELS -> {
                val modelsViewModel: ModelsViewModel = viewModel(factory = factory)
                ModelsScreen(viewModel = modelsViewModel, modifier = contentModifier)
            }
            Tab.SETTINGS -> {
                val settingsViewModel: SettingsViewModel = viewModel(factory = factory)
                SettingsScreen(viewModel = settingsViewModel, modifier = contentModifier)
            }
        }
    }
}
