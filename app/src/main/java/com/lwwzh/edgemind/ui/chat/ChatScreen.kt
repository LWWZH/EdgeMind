package com.lwwzh.edgemind.ui.chat

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.interaction.DragInteraction
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Audiotrack
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.AttachFile
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.automirrored.filled.InsertDriveFile
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.RecordVoiceOver
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberTopAppBarState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.core.content.FileProvider
import com.lwwzh.edgemind.R
import com.lwwzh.edgemind.core.inference.EngineState
import com.lwwzh.edgemind.core.model.AttachmentKind
import com.lwwzh.edgemind.core.model.AttachmentRef
import com.lwwzh.edgemind.core.model.ChatMessage
import com.lwwzh.edgemind.core.model.Role
import com.lwwzh.edgemind.ui.ModelsSection
import com.lwwzh.edgemind.ui.audio.SpeechText
import com.lwwzh.edgemind.ui.audio.SpeechViewModel
import com.lwwzh.edgemind.ui.formatBytes
import com.mikepenz.markdown.m3.Markdown
import com.mikepenz.markdown.m3.markdownColor
import com.mikepenz.markdown.m3.markdownTypography
import com.mikepenz.markdown.model.rememberStreamingMarkdownState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext
import java.io.File
import java.text.DateFormat
import java.util.Date

/** True when the last item is visible and its bottom is within tolerance of the viewport end. */
private fun LazyListState.isAtBottom(): Boolean {
    val info = layoutInfo
    if (info.totalItemsCount == 0) return true
    val last = info.visibleItemsInfo.lastOrNull() ?: return false
    return last.index == info.totalItemsCount - 1 &&
        (last.offset + last.size) <= info.viewportEndOffset + 32
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChatScreen(
    viewModel: ChatViewModel,
    speechViewModel: SpeechViewModel,
    onOpenModels: (ModelsSection) -> Unit,
    modifier: Modifier = Modifier,
) {
    val session by viewModel.currentSession.collectAsStateWithLifecycle()
    val sessions by viewModel.sessions.collectAsStateWithLifecycle()
    val engineState by viewModel.engineState.collectAsStateWithLifecycle()
    val streamingText by viewModel.streamingText.collectAsStateWithLifecycle()
    val isGenerating by viewModel.isGenerating.collectAsStateWithLifecycle()
    val errorMessage by viewModel.errorMessage.collectAsStateWithLifecycle()
    // Read-aloud failures surface on the shared SpeechViewModel.
    val speechErrorMessage by speechViewModel.errorMessage.collectAsStateWithLifecycle()
    val pendingAttachments by viewModel.pendingAttachments.collectAsStateWithLifecycle()
    val importingAttachments by viewModel.importingAttachments.collectAsStateWithLifecycle()
    val transcribingAttachmentId by viewModel.transcribingAttachmentId.collectAsStateWithLifecycle()
    val speakingKey by viewModel.speakingKey.collectAsStateWithLifecycle()

    val attachLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments(),
    ) { uris ->
        if (uris.isNotEmpty()) {
            viewModel.importAttachments(uris)
        }
    }

    val snackbarHostState = remember { SnackbarHostState() }
    LaunchedEffect(errorMessage) {
        errorMessage?.let { message ->
            snackbarHostState.showSnackbar(message)
            viewModel.consumeError()
        }
    }
    LaunchedEffect(speechErrorMessage) {
        speechErrorMessage?.let { message ->
            snackbarHostState.showSnackbar(message)
            speechViewModel.consumeError()
        }
    }

    val loaded = engineState as? EngineState.Loaded
    val isLoadingModel = engineState is EngineState.Loading
    // Draft lives in the ViewModel so it survives studio/mode switches.
    val input by viewModel.draftInput.collectAsStateWithLifecycle()
    var menuExpanded by remember { mutableStateOf(false) }
    var showSessions by remember { mutableStateOf(false) }

    // Stick-to-bottom scrolling: follow the generating text only while the user
    // is at the bottom. Scrolling away (and settling) releases the stick;
    // returning to the bottom re-engages it.
    val listState = rememberLazyListState()
    var stickToBottom by remember { mutableStateOf(true) }
    var autoscrolling by remember { mutableStateOf(false) }

    LaunchedEffect(listState) {
        var wasScrolling = false
        snapshotFlow { listState.isScrollInProgress }.collect { scrolling ->
            if (wasScrolling && !scrolling && !autoscrolling) {
                stickToBottom = listState.isAtBottom()
            }
            wasScrolling = scrolling
        }
    }

    // Detach immediately when the user grabs the list, so incoming tokens
    // cannot fight an in-progress drag; the settle check above re-engages
    // stick-to-bottom if the drag ends at the bottom.
    LaunchedEffect(listState) {
        listState.interactionSource.interactions.collect { interaction ->
            if (interaction is DragInteraction.Start) {
                stickToBottom = false
            }
        }
    }

    suspend fun scrollToBottom(lastIndex: Int) {
        if (lastIndex < 0) return
        autoscrolling = true
        try {
            // animateScrollToItem's scrollOffset signs are inverted: to place the
            // item's *bottom* at the viewport end, offset = itemSize - viewportEnd.
            val info = listState.layoutInfo
            val lastVisible = info.visibleItemsInfo.lastOrNull()
            if (lastVisible != null && lastVisible.index == lastIndex) {
                listState.animateScrollToItem(
                    lastIndex,
                    scrollOffset = lastVisible.size - info.viewportEndOffset,
                )
            } else {
                // Not laid out yet (e.g. first streaming token below the fold):
                // bring it into view, then bottom-align once its size is known.
                listState.animateScrollToItem(lastIndex)
                val updated = listState.layoutInfo
                val item = updated.visibleItemsInfo.firstOrNull { it.index == lastIndex }
                if (item != null) {
                    listState.animateScrollToItem(
                        lastIndex,
                        scrollOffset = item.size - updated.viewportEndOffset,
                    )
                }
            }
        } finally {
            autoscrolling = false
        }
    }

    fun sendInput() {
        if ((input.isBlank() && pendingAttachments.isEmpty()) || isGenerating || loaded == null) return
        val text = input
        viewModel.clearDraftInput()
        stickToBottom = true
        viewModel.send(text)
    }

    val canSend = (input.isNotBlank() || pendingAttachments.isNotEmpty()) && loaded != null && !isGenerating

    val topAppBarState = rememberTopAppBarState()
    val scrollBehavior = TopAppBarDefaults.pinnedScrollBehavior(topAppBarState)

    Scaffold(
        modifier = modifier,
        // Nested inside EdgeMindNav's Scaffold, which already applies the window
        // insets once; applying them here too would double the status-bar area.
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                navigationIcon = {
                    IconButton(onClick = { showSessions = true }) {
                        Icon(Icons.Filled.History, contentDescription = stringResource(R.string.chat_history))
                    }
                },
                title = {
                    // Model switcher pill: tapping jumps to the Models screen (text section).
                    val (pillLabel, pillContainer, pillContent) = when (val state = engineState) {
                        is EngineState.Loaded -> Triple(
                            state.info.description,
                            MaterialTheme.colorScheme.secondaryContainer,
                            MaterialTheme.colorScheme.onSecondaryContainer,
                        )
                        is EngineState.Loading -> Triple(
                            stringResource(R.string.chat_model_loading_pill),
                            MaterialTheme.colorScheme.surfaceContainerHigh,
                            MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        is EngineState.Error -> Triple(
                            stringResource(R.string.chat_model_error_pill),
                            MaterialTheme.colorScheme.errorContainer,
                            MaterialTheme.colorScheme.onErrorContainer,
                        )
                        else -> Triple(
                            stringResource(R.string.chat_no_model_loaded),
                            MaterialTheme.colorScheme.surfaceContainerHigh,
                            MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Surface(
                        onClick = { onOpenModels(ModelsSection.TEXT) },
                        shape = CircleShape,
                        color = pillContainer,
                        contentColor = pillContent,
                        modifier = Modifier.widthIn(max = 220.dp),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(
                                Icons.Filled.Memory,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp),
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = pillLabel,
                                style = MaterialTheme.typography.labelLarge,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f, fill = false),
                            )
                            Icon(
                                Icons.Filled.ArrowDropDown,
                                contentDescription = stringResource(R.string.chat_switch_model_cd),
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }
                },
                actions = {
                    FilledTonalIconButton(onClick = { viewModel.newChat() }) {
                        Icon(Icons.Filled.Add, contentDescription = stringResource(R.string.chat_new_chat_cd))
                    }
                    Box {
                        IconButton(onClick = { menuExpanded = true }) {
                            Icon(Icons.Filled.MoreVert, contentDescription = stringResource(R.string.chat_options_cd))
                        }
                        DropdownMenu(expanded = menuExpanded, onDismissRequest = { menuExpanded = false }) {
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.chat_regenerate_last_reply)) },
                                enabled = !isGenerating && session?.messages?.any { it.role == Role.USER } == true,
                                leadingIcon = { Icon(Icons.Filled.Refresh, contentDescription = null) },
                                onClick = {
                                    menuExpanded = false
                                    stickToBottom = true
                                    viewModel.regenerate()
                                },
                            )
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.chat_clear_chat)) },
                                enabled = !isGenerating && !session?.messages.isNullOrEmpty(),
                                onClick = {
                                    menuExpanded = false
                                    viewModel.clearCurrentSession()
                                },
                            )
                            if (loaded != null) {
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.chat_unload_model)) },
                                    onClick = {
                                        menuExpanded = false
                                        viewModel.unloadModel()
                                    },
                                )
                            }
                        }
                    }
                },
                scrollBehavior = scrollBehavior,
                windowInsets = WindowInsets(0, 0, 0, 0),
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface,
                    scrolledContainerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                ),
            )
        },
        bottomBar = {
            // Docked pill input (MD3 chat pattern): filled surfaceContainerHigh,
            // fully rounded, send/stop lives inside the pill at the trailing edge.
            Surface(color = MaterialTheme.colorScheme.surface) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .imePadding(),
                ) {
                    if (loaded == null && !isLoadingModel) {
                        Row(
                            modifier = Modifier.padding(start = 20.dp, end = 8.dp, bottom = 2.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = stringResource(R.string.chat_load_model_to_start),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            TextButton(onClick = { onOpenModels(ModelsSection.TEXT) }) {
                                Text(stringResource(R.string.common_go_to_models))
                            }
                        }
                    }
                    if (pendingAttachments.isNotEmpty() || importingAttachments) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState())
                                .padding(horizontal = 16.dp, vertical = 4.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            pendingAttachments.forEach { attachment ->
                                PendingAttachmentChip(
                                    attachment = attachment,
                                    onRemove = { viewModel.removePendingAttachment(attachment.id) },
                                )
                            }
                            if (importingAttachments) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    CircularProgressIndicator(modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(8.dp))
                                    Text(
                                        stringResource(R.string.chat_importing),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                        }
                    }
                    Surface(
                        shape = RoundedCornerShape(28.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        contentColor = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                    ) {
                        Row(
                            modifier = Modifier.padding(start = 6.dp, end = 6.dp, top = 6.dp, bottom = 6.dp),
                            verticalAlignment = Alignment.Bottom,
                        ) {
                            IconButton(
                                onClick = { attachLauncher.launch(arrayOf("*/*")) },
                                enabled = !isGenerating,
                                modifier = Modifier.size(44.dp),
                            ) {
                                Icon(
                                    Icons.Filled.AttachFile,
                                    contentDescription = stringResource(R.string.chat_attach_file_cd),
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            BasicTextField(
                                value = input,
                                onValueChange = viewModel::onDraftInputChange,
                                modifier = Modifier
                                    .weight(1f)
                                    .padding(vertical = 9.dp),
                                textStyle = MaterialTheme.typography.bodyLarge.copy(
                                    color = MaterialTheme.colorScheme.onSurface,
                                ),
                                cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                                keyboardActions = KeyboardActions(onSend = { sendInput() }),
                                minLines = 1,
                                maxLines = 6,
                                decorationBox = { innerTextField ->
                                    Box {
                                        if (input.isEmpty()) {
                                            Text(
                                                text = stringResource(R.string.chat_message_hint),
                                                style = MaterialTheme.typography.bodyLarge,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            )
                                        }
                                        innerTextField()
                                    }
                                },
                            )
                            Spacer(Modifier.width(8.dp))
                            if (isGenerating) {
                                FilledIconButton(
                                    onClick = { viewModel.stopGeneration() },
                                    colors = IconButtonDefaults.filledIconButtonColors(
                                        containerColor = MaterialTheme.colorScheme.errorContainer,
                                        contentColor = MaterialTheme.colorScheme.onErrorContainer,
                                    ),
                                    modifier = Modifier.size(40.dp),
                                ) {
                                    Icon(Icons.Filled.Stop, contentDescription = stringResource(R.string.chat_stop_generating_cd))
                                }
                            } else {
                                FilledIconButton(
                                    onClick = { sendInput() },
                                    enabled = canSend,
                                    colors = IconButtonDefaults.filledIconButtonColors(
                                        disabledContainerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                                        disabledContentColor = MaterialTheme.colorScheme.onSurfaceVariant
                                            .copy(alpha = 0.38f),
                                    ),
                                    modifier = Modifier.size(40.dp),
                                ) {
                                    Icon(Icons.Filled.ArrowUpward, contentDescription = stringResource(R.string.chat_send_cd))
                                }
                            }
                        }
                    }
                }
            }
        },
    ) { padding ->
        val messages = session?.messages.orEmpty()
        val hasStreaming = streamingText != null
        val itemCount = messages.size + if (hasStreaming) 1 else 0

        LaunchedEffect(itemCount, streamingText) {
            if (itemCount > 0 && stickToBottom) {
                scrollToBottom(itemCount - 1)
            }
        }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
        ) {
            if (messages.isEmpty() && !hasStreaming) {
                EmptyChatState(
                    modelLoaded = loaded != null,
                    onOpenModels = onOpenModels,
                    onSuggestion = { text ->
                        if (loaded != null && !isGenerating) {
                            stickToBottom = true
                            viewModel.send(text)
                        }
                    },
                    modifier = Modifier.fillMaxSize(),
                )
            } else {
                LazyColumn(
                    state = listState,
                    modifier = Modifier
                        .fillMaxSize()
                        .nestedScroll(scrollBehavior.nestedScrollConnection),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    items(messages, key = { "msg-${it.timestampMillis}-${it.content.hashCode()}" }) { message ->
                        MessageBubble(
                            message,
                            onTranscribeAudio = if (message.role == Role.USER) {
                                { attachment -> viewModel.transcribeAttachment(attachment) }
                            } else {
                                null
                            },
                            transcribingAttachmentId = transcribingAttachmentId,
                            onToggleSpeak = if (message.role == Role.ASSISTANT) {
                                { viewModel.speakMessage(message) }
                            } else {
                                null
                            },
                            isSpeaking = speakingKey == SpeechText.messageSpeechKey(message),
                        )
                    }
                    if (hasStreaming) {
                        item(key = "streaming") {
                            val partial = streamingText.orEmpty()
                            MessageBubble(
                                message = ChatMessage(
                                    role = Role.ASSISTANT,
                                    content = partial,
                                ),
                                isStreaming = true,
                            )
                        }
                    }
                    if (!isGenerating && messages.lastOrNull()?.role == Role.ASSISTANT) {
                        item(key = "actions") {
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                                TextButton(
                                    onClick = {
                                        stickToBottom = true
                                        viewModel.regenerate()
                                    },
                                ) {
                                    Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text(stringResource(R.string.chat_regenerate))
                                }
                            }
                        }
                    }
                }
            }

            if (isLoadingModel) {
                val loadingPath = (engineState as? EngineState.Loading)?.modelPath
                AlertDialog(
                    onDismissRequest = {},
                    title = { Text(stringResource(R.string.chat_loading_model_title)) },
                    text = {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            CircularProgressIndicator()
                            Spacer(Modifier.width(16.dp))
                            Text(loadingPath?.let { File(it).name } ?: stringResource(R.string.chat_please_wait))
                        }
                    },
                    confirmButton = {},
                )
            }
        }
    }

    if (showSessions) {
        AlertDialog(
            onDismissRequest = { showSessions = false },
            title = { Text(stringResource(R.string.chat_history)) },
            text = {
                if (sessions.isEmpty()) {
                    Text(stringResource(R.string.chat_no_saved_chats))
                } else {
                    LazyColumn(modifier = Modifier.height(360.dp)) {
                        items(sessions, key = { it.id }) { item ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(
                                    modifier = Modifier
                                        .weight(1f)
                                        .padding(end = 8.dp),
                                ) {
                                    TextButton(
                                        onClick = {
                                            viewModel.selectSession(item.id)
                                            showSessions = false
                                        },
                                    ) {
                                        Column {
                                            Text(
                                                item.title,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                style = MaterialTheme.typography.bodyLarge,
                                            )
                                            Text(
                                                DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT)
                                                    .format(Date(item.updatedAtMillis)),
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            )
                                        }
                                    }
                                }
                                IconButton(
                                    onClick = { viewModel.deleteSession(item.id) },
                                    enabled = !isGenerating,
                                ) {
                                    Icon(Icons.Filled.Delete, contentDescription = stringResource(R.string.chat_delete_cd))
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showSessions = false }) { Text(stringResource(R.string.common_close)) }
            },
        )
    }
}

/** Assistant reply rendered as Markdown, themed for the assistant bubble surface. */
@Composable
private fun bubbleMarkdownColors() = markdownColor(
    text = MaterialTheme.colorScheme.onSurfaceVariant,
    codeBackground = MaterialTheme.colorScheme.surface.copy(alpha = 0.6f),
    inlineCodeBackground = MaterialTheme.colorScheme.surface.copy(alpha = 0.55f),
    tableBackground = MaterialTheme.colorScheme.surface.copy(alpha = 0.35f),
)

@Composable
private fun bubbleMarkdownTypography() = markdownTypography(
    h1 = MaterialTheme.typography.headlineMedium,
    h2 = MaterialTheme.typography.headlineSmall,
    h3 = MaterialTheme.typography.titleLarge,
    h4 = MaterialTheme.typography.titleMedium,
    h5 = MaterialTheme.typography.titleSmall,
    h6 = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold),
    text = MaterialTheme.typography.bodyLarge,
    paragraph = MaterialTheme.typography.bodyLarge,
    ordered = MaterialTheme.typography.bodyLarge,
    bullet = MaterialTheme.typography.bodyLarge,
    list = MaterialTheme.typography.bodyLarge,
    code = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
    inlineCode = MaterialTheme.typography.bodyLarge.copy(fontFamily = FontFamily.Monospace),
)
@Composable
private fun MarkdownMessage(content: String) {
    Markdown(
        content = content,
        colors = bubbleMarkdownColors(),

        typography = bubbleMarkdownTypography(),

        modifier = Modifier.fillMaxWidth(),
    )
}

/**
 * Streaming variant: feeds only the newly arrived suffix of [text] into an
 * append-only streaming parser, so tokens render incrementally without
 * re-parsing the whole reply on every token.
 */
@Composable
private fun StreamingMarkdownMessage(text: String) {
    val state = rememberStreamingMarkdownState()
    var appendedLength by remember { mutableStateOf(0) }
    LaunchedEffect(text) {
        if (text.length > appendedLength) {
            val from = appendedLength
            // Advance the offset first and finish the append even if this effect
            // is cancelled by the next token, otherwise the chunk could be
            // appended twice (or lost) when tokens arrive faster than parsing.
            appendedLength = text.length
            withContext(NonCancellable) {
                state.append(text.substring(from))
            }
        }
    }
    Markdown(
        streamingMarkdownState = state,
        colors = bubbleMarkdownColors(),

        typography = bubbleMarkdownTypography(),

        modifier = Modifier.fillMaxWidth(),
    )
}

@Composable
private fun PendingAttachmentChip(attachment: AttachmentRef, onRemove: () -> Unit) {
    if (attachment.kind == AttachmentKind.IMAGE) {
        Box(modifier = Modifier.size(64.dp)) {
            AttachmentImage(
                attachment = attachment,
                maxDim = 256,
                modifier = Modifier
                    .fillMaxSize()
                    .clip(RoundedCornerShape(12.dp)),
                contentScale = ContentScale.Crop,
            )
            FilledIconButton(
                onClick = onRemove,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(2.dp)
                    .size(22.dp),
                colors = IconButtonDefaults.filledIconButtonColors(
                    containerColor = MaterialTheme.colorScheme.scrim.copy(alpha = 0.55f),
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                ),
            ) {
                Icon(Icons.Filled.Close, contentDescription = stringResource(R.string.chat_remove_attachment_cd), modifier = Modifier.size(14.dp))
            }
        }
    } else {
        Surface(
            shape = CircleShape,
            color = MaterialTheme.colorScheme.secondaryContainer,
            contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
        ) {
            Row(
                modifier = Modifier.padding(start = 12.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(attachmentKindIcon(attachment.kind), contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text(
                    text = attachment.fileName,
                    style = MaterialTheme.typography.labelLarge,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.widthIn(max = 160.dp),
                )
                IconButton(onClick = onRemove, modifier = Modifier.size(28.dp)) {
                    Icon(Icons.Filled.Close, contentDescription = stringResource(R.string.chat_remove_attachment_cd), modifier = Modifier.size(16.dp))
                }
            }
        }
    }
}

@Composable
private fun AttachmentImage(
    attachment: AttachmentRef,
    modifier: Modifier = Modifier,
    maxDim: Int = 1024,
    contentScale: ContentScale = ContentScale.Fit,
) {
    val bitmap by rememberDecodedBitmap(attachment.path, maxDim)
    Box(
        modifier = modifier.background(MaterialTheme.colorScheme.surfaceVariant),
        contentAlignment = Alignment.Center,
    ) {
        val decoded = bitmap
        if (decoded != null) {
            Image(
                bitmap = decoded,
                contentDescription = attachment.fileName,
                modifier = Modifier.fillMaxSize(),
                contentScale = contentScale,
            )
        } else {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Icon(
                    Icons.Filled.Image,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    text = attachment.fileName,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
private fun VideoThumbnail(attachment: AttachmentRef, modifier: Modifier = Modifier) {
    val bitmap by produceState<ImageBitmap?>(null, attachment.path) {
        value = withContext(Dispatchers.IO) {
            runCatching {
                val retriever = MediaMetadataRetriever()
                try {
                    retriever.setDataSource(attachment.path)
                    val frame = retriever.getFrameAtTime(
                        0,
                        MediaMetadataRetriever.OPTION_CLOSEST_SYNC,
                    ) ?: return@runCatching null
                    val largest = maxOf(frame.width, frame.height)
                    val scaled = if (largest > 1024) {
                        val scale = 1024f / largest
                        Bitmap.createScaledBitmap(
                            frame,
                            (frame.width * scale).toInt().coerceAtLeast(1),
                            (frame.height * scale).toInt().coerceAtLeast(1),
                            true,
                        )
                    } else {
                        frame
                    }
                    val result = scaled.asImageBitmap()
                    if (scaled !== frame) {
                        frame.recycle()
                    }
                    result
                } finally {
                    retriever.release()
                }
            }.getOrNull()
        }
    }
    Box(
        modifier = modifier.background(MaterialTheme.colorScheme.surfaceVariant),
        contentAlignment = Alignment.Center,
    ) {
        val decoded = bitmap
        if (decoded != null) {
            Image(
                bitmap = decoded,
                contentDescription = attachment.fileName,
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop,
            )
        } else {
            Icon(
                Icons.Filled.Movie,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(40.dp),
            )
        }
        Surface(
            shape = CircleShape,
            color = MaterialTheme.colorScheme.scrim.copy(alpha = 0.55f),
            contentColor = MaterialTheme.colorScheme.onPrimary,
            modifier = Modifier.size(44.dp),
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(Icons.Filled.PlayArrow, contentDescription = stringResource(R.string.chat_video_attachment_cd))
            }
        }
    }
}

private fun attachmentKindIcon(kind: AttachmentKind): ImageVector = when (kind) {
    AttachmentKind.AUDIO -> Icons.Filled.Audiotrack
    AttachmentKind.VIDEO -> Icons.Filled.Movie
    AttachmentKind.IMAGE -> Icons.Filled.Image
    else -> Icons.AutoMirrored.Filled.InsertDriveFile
}

private fun attachmentKindLabel(kind: AttachmentKind): Int = when (kind) {
    AttachmentKind.TEXT -> R.string.kind_text_file
    AttachmentKind.AUDIO -> R.string.kind_audio
    AttachmentKind.VIDEO -> R.string.kind_video
    AttachmentKind.IMAGE -> R.string.kind_image
    AttachmentKind.FILE -> R.string.kind_file
}

@Composable
private fun AttachmentFileRow(
    attachment: AttachmentRef,
    onClick: () -> Unit,
    trailing: (@Composable () -> Unit)? = null,
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.45f),
        contentColor = MaterialTheme.colorScheme.onSurface,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(attachmentKindIcon(attachment.kind), contentDescription = null, modifier = Modifier.size(28.dp))
            Spacer(Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = attachment.fileName,
                    style = MaterialTheme.typography.labelLarge,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = stringResource(
                        R.string.chat_attachment_meta,
                        stringResource(attachmentKindLabel(attachment.kind)),
                        formatBytes(attachment.sizeBytes),
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            trailing?.invoke()
        }
    }
}

@Composable
private fun rememberDecodedBitmap(path: String, maxDim: Int): State<ImageBitmap?> =
    produceState<ImageBitmap?>(null, path, maxDim) {
        value = withContext(Dispatchers.IO) {
            runCatching {
                val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                BitmapFactory.decodeFile(path, bounds)
                var sample = 1
                val largest = maxOf(bounds.outWidth, bounds.outHeight)
                while (largest > 0 && largest / (sample * 2) >= maxDim) {
                    sample *= 2
                }
                val options = BitmapFactory.Options().apply { inSampleSize = sample }
                BitmapFactory.decodeFile(path, options)?.asImageBitmap()
            }.getOrNull()
        }
    }

private fun openAttachment(context: Context, attachment: AttachmentRef) {
    runCatching {
        val file = File(attachment.path)
        if (!file.exists()) return
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, attachment.mimeType)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(intent, attachment.fileName))
    }
}

@Composable
private fun MessageBubble(
    message: ChatMessage,
    isStreaming: Boolean = false,
    onTranscribeAudio: ((AttachmentRef) -> Unit)? = null,
    transcribingAttachmentId: String? = null,
    onToggleSpeak: (() -> Unit)? = null,
    isSpeaking: Boolean = false,
) {
    val isUser = message.role == Role.USER
    val context = LocalContext.current
    val clipboardLabel = stringResource(R.string.chat_clipboard_label)
    val locale = LocalConfiguration.current.locales[0]
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = if (isUser) Arrangement.End else Arrangement.Start,
    ) {
        Surface(
            color = if (isUser) {
                MaterialTheme.colorScheme.primaryContainer
            } else {
                MaterialTheme.colorScheme.surfaceVariant
            },
            contentColor = if (isUser) {
                MaterialTheme.colorScheme.onPrimaryContainer
            } else {
                MaterialTheme.colorScheme.onSurfaceVariant
            },
            shape = MaterialTheme.shapes.large,
            modifier = Modifier.fillMaxWidth(if (isUser) 0.85f else 0.92f),
        ) {
            Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
                if (message.attachments.isNotEmpty()) {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.padding(bottom = if (message.content.isNotBlank()) 10.dp else 0.dp),
                    ) {
                        message.attachments.forEach { attachment ->
                            when (attachment.kind) {
                                AttachmentKind.IMAGE -> AttachmentImage(
                                    attachment = attachment,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(max = 260.dp)
                                        .clip(RoundedCornerShape(12.dp)),
                                    contentScale = ContentScale.Fit,
                                )
                                AttachmentKind.VIDEO -> VideoThumbnail(
                                    attachment = attachment,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(220.dp)
                                        .clip(RoundedCornerShape(12.dp)),
                                )
                                AttachmentKind.AUDIO -> AttachmentFileRow(
                                    attachment = attachment,
                                    onClick = { openAttachment(context, attachment) },
                                    trailing = onTranscribeAudio?.let { transcribe ->
                                        {
                                            if (transcribingAttachmentId == attachment.id) {
                                                CircularProgressIndicator(
                                                    modifier = Modifier
                                                        .padding(end = 8.dp)
                                                        .size(20.dp),
                                                )
                                            } else {
                                                IconButton(onClick = { transcribe(attachment) }) {
                                                    Icon(
                                                        Icons.Filled.RecordVoiceOver,
                                                        contentDescription = stringResource(R.string.chat_transcribe_audio_cd),
                                                        modifier = Modifier.size(20.dp),
                                                    )
                                                }
                                            }
                                        }
                                    },
                                )
                                else -> AttachmentFileRow(
                                    attachment = attachment,
                                    onClick = { openAttachment(context, attachment) },
                                )
                            }
                        }
                    }
                }
                SelectionContainer {
                    when {
                        isUser -> Text(
                            text = message.content,
                            style = MaterialTheme.typography.bodyLarge,
                        )
                        isStreaming && message.content.isEmpty() -> Text(
                            text = stringResource(R.string.chat_thinking),
                            style = MaterialTheme.typography.bodyLarge,
                        )
                        isStreaming -> StreamingMarkdownMessage(message.content)
                        else -> MarkdownMessage(message.content)
                    }
                }
                if (!isUser && !isStreaming) {
                    Row(
                        modifier = Modifier.padding(top = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        val tokensPerSecondText = message.tokensPerSecond?.let {
                            stringResource(
                                R.string.chat_tokens_per_second,
                                String.format(locale, "%.1f", it),
                            )
                        }
                        val generatedTokensText = message.generatedTokens?.let {
                            pluralStringResource(R.plurals.chat_generated_tokens, it, it)
                        }
                        val meta = listOfNotNull(tokensPerSecondText, generatedTokensText)
                            .joinToString(" · ")
                        if (meta.isNotEmpty()) {
                            Text(
                                text = meta,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Spacer(Modifier.width(8.dp))
                        }
                        IconButton(
                            onClick = {
                                val clipboardManager =
                                    context.getSystemService(android.content.ClipboardManager::class.java)
                                clipboardManager?.setPrimaryClip(
                                    android.content.ClipData.newPlainText(clipboardLabel, message.content)
                                )
                            },
                            modifier = Modifier.size(28.dp),
                        ) {
                            Icon(
                                Icons.Filled.ContentCopy,
                                contentDescription = stringResource(R.string.chat_copy_reply_cd),
                                modifier = Modifier.size(16.dp),
                            )
                        }
                        if (onToggleSpeak != null) {
                            IconButton(
                                onClick = onToggleSpeak,
                                modifier = Modifier.size(28.dp),
                            ) {
                                Icon(
                                    if (isSpeaking) Icons.Filled.Stop else Icons.AutoMirrored.Filled.VolumeUp,
                                    contentDescription = if (isSpeaking) {
                                        stringResource(R.string.chat_stop_reading_aloud_cd)
                                    } else {
                                        stringResource(R.string.chat_read_reply_aloud_cd)
                                    },
                                    modifier = Modifier.size(16.dp),
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun EmptyChatState(
    modelLoaded: Boolean,
    onOpenModels: (ModelsSection) -> Unit,
    onSuggestion: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier.padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        // Pure logo mark (no wordmark), reversed on dark backgrounds.
        Image(
            painter = painterResource(
                if (MaterialTheme.colorScheme.background.luminance() < 0.5f) {
                    R.drawable.logo_reversed
                } else {
                    R.drawable.logo_standard
                }
            ),
            contentDescription = stringResource(R.string.chat_edgemind_logo_cd),
            modifier = Modifier.size(96.dp),
        )
        Spacer(Modifier.height(16.dp))
        Text(
            text = if (modelLoaded) stringResource(R.string.chat_empty_ask_anything) else stringResource(R.string.chat_no_model_loaded),
            style = MaterialTheme.typography.headlineSmall,
        )
        Spacer(Modifier.height(8.dp))
        Text(
            text = if (modelLoaded) {
                stringResource(R.string.chat_empty_runs_on_device)
            } else {
                stringResource(R.string.chat_empty_download_model)
            },
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (!modelLoaded) {
            Spacer(Modifier.height(20.dp))
            OutlinedButton(onClick = { onOpenModels(ModelsSection.TEXT) }) {
                Text(stringResource(R.string.common_go_to_models))
            }
        } else {
            Spacer(Modifier.height(20.dp))
            stringArrayResource(R.array.chat_suggestions).forEach { suggestion ->
                OutlinedButton(
                    onClick = { onSuggestion(suggestion) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 4.dp),
                ) {
                    Text(suggestion, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}
