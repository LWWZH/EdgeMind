package com.lwwzh.edgemind.ui

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ChatBubble
import androidx.compose.material.icons.filled.Create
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
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.viewmodel.compose.viewModel
import com.lwwzh.edgemind.R
import com.lwwzh.edgemind.di.AppContainer
import com.lwwzh.edgemind.ui.chat.ChatScreen
import com.lwwzh.edgemind.ui.chat.ChatViewModel
import com.lwwzh.edgemind.ui.create.CreateScreen
import com.lwwzh.edgemind.ui.create.CreateViewModel
import com.lwwzh.edgemind.ui.models.ModelsScreen
import com.lwwzh.edgemind.ui.models.ModelsViewModel
import com.lwwzh.edgemind.ui.settings.SettingsScreen
import com.lwwzh.edgemind.ui.settings.SettingsViewModel

private enum class Tab(@StringRes val labelRes: Int) {
    CHAT(R.string.nav_chat),
    CREATE(R.string.nav_create),
    MODELS(R.string.nav_models),
    SETTINGS(R.string.nav_settings),
}

@Composable
fun EdgeMindNav(container: AppContainer, modifier: Modifier = Modifier) {
    var tab by rememberSaveable { mutableStateOf(Tab.CHAT) }
    val factory = remember(container) { ViewModelFactory(container) }
    // One ChatViewModel for the whole Nav host so the Create tab can append
    // generated images to the same active session.
    val chatViewModel: ChatViewModel = viewModel(factory = factory)

    Scaffold(
        modifier = modifier,
        bottomBar = {
            NavigationBar {
                NavigationBarItem(
                    selected = tab == Tab.CHAT,
                    onClick = { tab = Tab.CHAT },
                    icon = { Icon(Icons.Filled.ChatBubble, contentDescription = stringResource(Tab.CHAT.labelRes)) },
                    label = { Text(stringResource(Tab.CHAT.labelRes)) },
                )
                NavigationBarItem(
                    selected = tab == Tab.CREATE,
                    onClick = { tab = Tab.CREATE },
                    icon = { Icon(Icons.Filled.Create, contentDescription = stringResource(Tab.CREATE.labelRes)) },
                    label = { Text(stringResource(Tab.CREATE.labelRes)) },
                )
                NavigationBarItem(
                    selected = tab == Tab.MODELS,
                    onClick = { tab = Tab.MODELS },
                    icon = { Icon(Icons.Filled.Memory, contentDescription = stringResource(Tab.MODELS.labelRes)) },
                    label = { Text(stringResource(Tab.MODELS.labelRes)) },
                )
                NavigationBarItem(
                    selected = tab == Tab.SETTINGS,
                    onClick = { tab = Tab.SETTINGS },
                    icon = { Icon(Icons.Filled.Settings, contentDescription = stringResource(Tab.SETTINGS.labelRes)) },
                    label = { Text(stringResource(Tab.SETTINGS.labelRes)) },
                )
            }
        },
    ) { padding ->
        val contentModifier = Modifier.padding(padding)
        when (tab) {
            Tab.CHAT -> {
                ChatScreen(
                    viewModel = chatViewModel,
                    onOpenModels = { tab = Tab.MODELS },
                    modifier = contentModifier,
                )
            }
            Tab.CREATE -> {
                val createViewModel: CreateViewModel = viewModel(factory = factory)
                CreateScreen(
                    viewModel = createViewModel,
                    onOpenModels = { tab = Tab.MODELS },
                    onSaveToChat = { content, attachment ->
                        chatViewModel.appendAssistantMessage(content, attachment)
                    },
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
