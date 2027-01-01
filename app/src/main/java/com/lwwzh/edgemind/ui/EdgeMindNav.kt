package com.lwwzh.edgemind.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.ChatBubble
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.lwwzh.edgemind.R
import com.lwwzh.edgemind.di.AppContainer
import com.lwwzh.edgemind.ui.audio.SpeechScreen
import com.lwwzh.edgemind.ui.audio.SpeechViewModel
import com.lwwzh.edgemind.ui.chat.ChatScreen
import com.lwwzh.edgemind.ui.chat.ChatViewModel
import com.lwwzh.edgemind.ui.create.CreateScreen
import com.lwwzh.edgemind.ui.create.CreateViewModel
import com.lwwzh.edgemind.ui.models.ModelsScreen
import com.lwwzh.edgemind.ui.models.ModelsViewModel
import com.lwwzh.edgemind.ui.settings.SettingsScreen
import com.lwwzh.edgemind.ui.settings.SettingsViewModel

private fun studioIcon(studio: Studio): ImageVector = when (studio) {
    Studio.TEXT -> Icons.Filled.ChatBubble
    Studio.AUDIO -> Icons.Filled.Mic
    Studio.VISUAL -> Icons.Filled.Image
}

/**
 * Three-studio navigation host (issue #4).
 *
 * First level: [Studio] in the bottom bar. Second level: the mode dropdown
 * in the Nav-owned header row (each studio remembers its own mode). Models
 * and Settings are overlays reached from the header actions, so they stay
 * one tap away from every studio without crowding the bottom bar.
 *
 * State is manual `rememberSaveable` (no navigation-compose, per repo
 * invariant); cold start lands on Text Studio / Chat. Navigation alone never
 * loads or unloads an engine — the shared ViewModels below only touch
 * engines on explicit Load/Generate/Transcribe/Speak actions, and hoisting
 * them here lets in-flight work continue across studio/mode switches.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EdgeMindNav(container: AppContainer, modifier: Modifier = Modifier) {
    var studio by rememberSaveable { mutableStateOf(Studio.TEXT) }
    var textMode by rememberSaveable { mutableStateOf(TextMode.CHAT) }
    var audioMode by rememberSaveable { mutableStateOf(AudioMode.SPEECH) }
    var visualMode by rememberSaveable { mutableStateOf(VisualMode.IMAGE) }
    var overlay by rememberSaveable { mutableStateOf(Overlay.NONE) }
    var modelsSection by rememberSaveable { mutableStateOf(ModelsSection.TEXT) }
    var modelsRequestId by rememberSaveable { mutableStateOf(0) }

    val factory = remember(container) { ViewModelFactory(container) }
    // Hoisted so work survives studio/mode switches. One ChatViewModel lets
    // Create's "Save to chat" and Speech's "Send to chat" land in the active
    // session; one SpeechViewModel backs both Chat shortcuts and Speech mode.
    val chatViewModel: ChatViewModel = viewModel(factory = factory)
    val speechViewModel: SpeechViewModel = viewModel(factory = factory)
    val createViewModel: CreateViewModel = viewModel(factory = factory)

    fun openModels(section: ModelsSection) {
        modelsSection = section
        modelsRequestId += 1
        overlay = Overlay.MODELS
    }

    // System back closes the overlay instead of exiting the app.
    BackHandler(enabled = overlay != Overlay.NONE) { overlay = Overlay.NONE }

    Scaffold(
        modifier = modifier,
        topBar = {
            if (overlay == Overlay.NONE) {
                StudioHeader(
                    studio = studio,
                    textMode = textMode,
                    audioMode = audioMode,
                    visualMode = visualMode,
                    onTextModeChange = { textMode = it },
                    onAudioModeChange = { audioMode = it },
                    onVisualModeChange = { visualMode = it },
                    onOpenModels = { openModels(modelsSectionForStudio(studio)) },
                    onOpenSettings = { overlay = Overlay.SETTINGS },
                )
            }
        },
        bottomBar = {
            NavigationBar {
                Studio.entries.forEach { item ->
                    NavigationBarItem(
                        selected = overlay == Overlay.NONE && studio == item,
                        onClick = {
                            studio = item
                            overlay = Overlay.NONE
                        },
                        icon = {
                            Icon(
                                studioIcon(item),
                                contentDescription = stringResource(item.fullNameRes),
                            )
                        },
                        label = { Text(stringResource(item.barLabelRes)) },
                    )
                }
            }
        },
    ) { padding ->
        val contentModifier = Modifier.padding(padding)
        when (overlay) {
            Overlay.MODELS -> {
                val modelsViewModel: ModelsViewModel = viewModel(factory = factory)
                ModelsScreen(
                    viewModel = modelsViewModel,
                    modifier = contentModifier,
                    section = modelsSection,
                    sectionRequestId = modelsRequestId,
                    onClose = { overlay = Overlay.NONE },
                )
            }
            Overlay.SETTINGS -> {
                val settingsViewModel: SettingsViewModel = viewModel(factory = factory)
                SettingsScreen(
                    viewModel = settingsViewModel,
                    modifier = contentModifier,
                    onClose = { overlay = Overlay.NONE },
                )
            }
            Overlay.NONE -> when (studio) {
                Studio.TEXT -> when (textMode) {
                    TextMode.CHAT -> ChatScreen(
                        viewModel = chatViewModel,
                        speechViewModel = speechViewModel,
                        onOpenModels = { section -> openModels(section) },
                        modifier = contentModifier,
                    )
                    TextMode.AGENT_WORK -> ComingSoonScreen(
                        modeLabelRes = TextMode.AGENT_WORK.labelRes,
                        bodyRes = R.string.coming_soon_agent_body,
                        icon = Icons.Filled.Build,
                        modifier = contentModifier,
                    )
                }
                Studio.AUDIO -> when (audioMode) {
                    AudioMode.SPEECH -> SpeechScreen(
                        viewModel = speechViewModel,
                        onOpenModels = { openModels(ModelsSection.SPEECH) },
                        onSendTranscriptToChat = {
                            speechViewModel.sendTranscriptToChat { content ->
                                chatViewModel.appendUserMessage(content)
                            }
                        },
                        modifier = contentModifier,
                    )
                    AudioMode.MUSIC -> ComingSoonScreen(
                        modeLabelRes = AudioMode.MUSIC.labelRes,
                        bodyRes = R.string.coming_soon_music_body,
                        icon = Icons.Filled.MusicNote,
                        modifier = contentModifier,
                    )
                }
                Studio.VISUAL -> when (visualMode) {
                    VisualMode.IMAGE -> CreateScreen(
                        viewModel = createViewModel,
                        onOpenModels = { section -> openModels(section) },
                        onSaveToChat = { content, attachment ->
                            chatViewModel.appendAssistantMessage(content, attachment)
                        },
                        modifier = contentModifier,
                    )
                    VisualMode.VIDEO -> ComingSoonScreen(
                        modeLabelRes = VisualMode.VIDEO.labelRes,
                        bodyRes = R.string.coming_soon_video_body,
                        icon = Icons.Filled.Videocam,
                        modifier = contentModifier,
                    )
                }
            }
        }
    }
}

private data class ModeOption(
    val label: String,
    val icon: ImageVector,
    val selected: Boolean,
    val onClick: () -> Unit,
)

/**
 * Nav-owned studio header: mode dropdown + Models/Settings actions. Owning
 * this at the root keeps inner screens' TopAppBars (Chat's model pill,
 * Create's title) untouched and preserves root-only window insets.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun StudioHeader(
    studio: Studio,
    textMode: TextMode,
    audioMode: AudioMode,
    visualMode: VisualMode,
    onTextModeChange: (TextMode) -> Unit,
    onAudioModeChange: (AudioMode) -> Unit,
    onVisualModeChange: (VisualMode) -> Unit,
    onOpenModels: () -> Unit,
    onOpenSettings: () -> Unit,
) {
    val options: List<ModeOption> = when (studio) {
        Studio.TEXT -> TextMode.entries.map { mode ->
            ModeOption(
                label = stringResource(mode.labelRes),
                icon = if (mode == TextMode.CHAT) Icons.Filled.ChatBubble else Icons.Filled.Build,
                selected = mode == textMode,
                onClick = { onTextModeChange(mode) },
            )
        }
        Studio.AUDIO -> AudioMode.entries.map { mode ->
            ModeOption(
                label = stringResource(mode.labelRes),
                icon = if (mode == AudioMode.SPEECH) Icons.Filled.Mic else Icons.Filled.MusicNote,
                selected = mode == audioMode,
                onClick = { onAudioModeChange(mode) },
            )
        }
        Studio.VISUAL -> VisualMode.entries.map { mode ->
            ModeOption(
                label = stringResource(mode.labelRes),
                icon = if (mode == VisualMode.IMAGE) Icons.Filled.Image else Icons.Filled.Videocam,
                selected = mode == visualMode,
                onClick = { onVisualModeChange(mode) },
            )
        }
    }

    // Root-owned bar: keep the default window insets so the header sits
    // below the status bar. (Inner screens keep WindowInsets(0,0,0,0) —
    // the root Scaffold insets their content slot, per AGENTS.md.)
    TopAppBar(
        title = { StudioModeDropdown(options) },
        actions = {
            IconButton(onClick = onOpenModels) {
                Icon(
                    Icons.Filled.Memory,
                    contentDescription = stringResource(R.string.nav_models),
                )
            }
            IconButton(onClick = onOpenSettings) {
                Icon(
                    Icons.Filled.Settings,
                    contentDescription = stringResource(R.string.nav_settings),
                )
            }
        },
    )
}

@Composable
private fun StudioModeDropdown(options: List<ModeOption>) {
    var expanded by remember { mutableStateOf(false) }
    val current = options.firstOrNull { it.selected } ?: options.first()
    val switcherCd = stringResource(R.string.studio_mode_switch_cd, current.label)
    Box {
        TextButton(
            onClick = { expanded = true },
            modifier = Modifier.semantics { contentDescription = switcherCd },
        ) {
            Icon(current.icon, contentDescription = null, modifier = Modifier.size(20.dp))
            Spacer(Modifier.size(6.dp))
            Text(current.label, maxLines = 1)
            Icon(Icons.Filled.ArrowDropDown, contentDescription = null)
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            options.forEach { option ->
                DropdownMenuItem(
                    text = { Text(option.label) },
                    leadingIcon = {
                        Icon(option.icon, contentDescription = null, modifier = Modifier.size(20.dp))
                    },
                    trailingIcon = {
                        if (option.selected) {
                            Icon(Icons.Filled.Check, contentDescription = null)
                        }
                    },
                    onClick = {
                        option.onClick()
                        expanded = false
                    },
                )
            }
        }
    }
}

/**
 * Selectable placeholder for modes with no implementation yet. Selecting one
 * is safe by construction: it creates no ViewModel and loads no engine.
 */
@Composable
private fun ComingSoonScreen(
    modeLabelRes: Int,
    bodyRes: Int,
    icon: ImageVector,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = androidx.compose.foundation.layout.Arrangement.Center,
    ) {
        Icon(
            icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(64.dp),
        )
        Spacer(Modifier.height(16.dp))
        Text(
            text = stringResource(modeLabelRes),
            style = MaterialTheme.typography.headlineSmall,
        )
        Spacer(Modifier.height(8.dp))
        Text(
            text = stringResource(R.string.coming_soon_title),
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.primary,
        )
        Spacer(Modifier.height(8.dp))
        Text(
            text = stringResource(bodyRes),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}
