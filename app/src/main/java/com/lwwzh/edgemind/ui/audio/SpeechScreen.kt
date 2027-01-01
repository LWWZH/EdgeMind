package com.lwwzh.edgemind.ui.audio

import android.content.ClipData
import android.content.ClipboardManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.RecordVoiceOver
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.lwwzh.edgemind.R
import com.lwwzh.edgemind.core.inference.AudioEngineState
import java.io.File

/**
 * Audio Studio → Speech mode (issue #4): standalone file transcription and
 * typed read-aloud on top of the shared [SpeechViewModel]. The studio header
 * (mode dropdown + Models/Settings actions) is owned by EdgeMindNav, so this
 * screen has no TopAppBar of its own. Live microphone recording is out of
 * scope; file pick + typed text is the v1 surface.
 */
@Composable
fun SpeechScreen(
    viewModel: SpeechViewModel,
    onOpenModels: () -> Unit,
    onSendTranscriptToChat: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val audioState by viewModel.audioEngineState.collectAsStateWithLifecycle()
    val selectedAsrModel by viewModel.selectedAsrModel.collectAsStateWithLifecycle()
    val selectedTtsModel by viewModel.selectedTtsModel.collectAsStateWithLifecycle()
    val isTranscribing by viewModel.isTranscribing.collectAsStateWithLifecycle()
    val isImporting by viewModel.isImporting.collectAsStateWithLifecycle()
    val transcribingFileName by viewModel.transcribingFileName.collectAsStateWithLifecycle()
    val transcript by viewModel.transcript.collectAsStateWithLifecycle()
    val transcriptFileName by viewModel.transcriptFileName.collectAsStateWithLifecycle()
    val transcriptSentToChat by viewModel.transcriptSentToChat.collectAsStateWithLifecycle()
    val ttsDraft by viewModel.ttsDraft.collectAsStateWithLifecycle()
    val isSpeaking by viewModel.isSpeakingStandalone.collectAsStateWithLifecycle()
    val errorMessage by viewModel.errorMessage.collectAsStateWithLifecycle()

    val snackbarHostState = remember { SnackbarHostState() }
    LaunchedEffect(errorMessage) {
        errorMessage?.let { message ->
            snackbarHostState.showSnackbar(message)
            viewModel.consumeError()
        }
    }

    val pickLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri != null) viewModel.importAndTranscribe(uri)
    }

    val loaded = audioState as? AudioEngineState.Loaded
    val isLoadingAudio = audioState is AudioEngineState.Loading
    val audioError = (audioState as? AudioEngineState.Error)?.message
    val asrPath = settings.activeAsrModelPath
    val ttsPath = settings.activeTtsModelPath
    val asrIsLoaded = loaded != null && loaded.modelPath == asrPath
    val ttsIsLoaded = loaded != null && loaded.modelPath == ttsPath
    val isWorking = isTranscribing || isImporting

    val context = LocalContext.current
    val clipboardLabel = stringResource(R.string.speech_clipboard_label)

    Scaffold(
        modifier = modifier,
        // Root Scaffold in EdgeMindNav already applies window insets once.
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        snackbarHost = { SnackbarHost(snackbarHostState) },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(16.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            // Engine-level status, shown once (it is neither ASR- nor TTS-specific).
            if (isLoadingAudio) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    CircularProgressIndicator(modifier = Modifier.size(18.dp))
                    Spacer(Modifier.size(8.dp))
                    Text(
                        text = stringResource(
                            R.string.models_loading_file,
                            File((audioState as AudioEngineState.Loading).modelPath).name,
                        ),
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
            }
            if (audioError != null) {
                Text(
                    text = audioError,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                )
            }

            // ---- ASR status + transcribe ----
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Filled.RecordVoiceOver, contentDescription = null)
                        Spacer(Modifier.size(8.dp))
                        Text(
                            text = stringResource(R.string.speech_transcribe_title),
                            style = MaterialTheme.typography.titleMedium,
                        )
                    }
                    Spacer(Modifier.height(10.dp))
                    SpeechModelStatus(
                        modelName = selectedAsrModel?.name
                            ?: asrPath?.let { File(it).name }
                            ?: stringResource(R.string.speech_no_asr_model),
                        isLoaded = asrIsLoaded,
                    )
                    if (asrPath.isNullOrBlank()) {
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = stringResource(R.string.speech_asr_help),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Spacer(Modifier.height(8.dp))
                        OutlinedButton(onClick = onOpenModels) {
                            Text(stringResource(R.string.common_open_models))
                        }
                    }
                    Spacer(Modifier.height(12.dp))
                    Button(
                        onClick = { pickLauncher.launch(arrayOf("audio/*")) },
                        enabled = !isWorking,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Icon(Icons.Filled.FolderOpen, contentDescription = null)
                        Spacer(Modifier.size(8.dp))
                        Text(stringResource(R.string.speech_pick_audio_button))
                    }
                    if (isWorking) {
                        Spacer(Modifier.height(10.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            CircularProgressIndicator(modifier = Modifier.size(18.dp))
                            Spacer(Modifier.size(8.dp))
                            Text(
                                text = if (isTranscribing) {
                                    stringResource(R.string.speech_transcribing)
                                } else {
                                    stringResource(R.string.speech_importing)
                                } + (transcribingFileName?.let { " $it" } ?: ""),
                                style = MaterialTheme.typography.bodyMedium,
                            )
                        }
                    }
                }
            }

            // ---- Transcript result ----
            if (transcript.isNotEmpty()) {
                Card(
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.secondaryContainer,
                        contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                    ),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Text(
                            text = stringResource(R.string.speech_transcript_title),
                            style = MaterialTheme.typography.titleSmall,
                        )
                        transcriptFileName?.let { fileName ->
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = fileName,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                            )
                        }
                        Spacer(Modifier.height(8.dp))
                        SelectionContainer {
                            Text(text = transcript, style = MaterialTheme.typography.bodyLarge)
                        }
                        Spacer(Modifier.height(12.dp))
                        OutlinedButton(
                            onClick = {
                                val clipboardManager =
                                    context.getSystemService(ClipboardManager::class.java)
                                clipboardManager?.setPrimaryClip(
                                    ClipData.newPlainText(clipboardLabel, transcript),
                                )
                            },
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Icon(Icons.Filled.ContentCopy, contentDescription = null)
                            Spacer(Modifier.size(8.dp))
                            Text(stringResource(R.string.speech_copy_transcript))
                        }
                        Spacer(Modifier.height(8.dp))
                        Button(
                            onClick = onSendTranscriptToChat,
                            enabled = !transcriptSentToChat,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Icon(Icons.AutoMirrored.Filled.Send, contentDescription = null)
                            Spacer(Modifier.size(8.dp))
                            Text(
                                stringResource(
                                    if (transcriptSentToChat) {
                                        R.string.speech_sent_to_chat
                                    } else {
                                        R.string.speech_send_to_chat
                                    },
                                ),
                            )
                        }
                    }
                }
            }

            // ---- TTS status + speak ----
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.AutoMirrored.Filled.VolumeUp, contentDescription = null)
                        Spacer(Modifier.size(8.dp))
                        Text(
                            text = stringResource(R.string.speech_speak_title),
                            style = MaterialTheme.typography.titleMedium,
                        )
                    }
                    Spacer(Modifier.height(10.dp))
                    SpeechModelStatus(
                        modelName = selectedTtsModel?.name
                            ?: ttsPath?.let { File(it).name }
                            ?: stringResource(R.string.speech_no_tts_model),
                        isLoaded = ttsIsLoaded,
                    )
                    if (ttsPath.isNullOrBlank()) {
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = stringResource(R.string.speech_tts_help),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Spacer(Modifier.height(8.dp))
                        OutlinedButton(onClick = onOpenModels) {
                            Text(stringResource(R.string.common_open_models))
                        }
                    }
                    Spacer(Modifier.height(12.dp))
                    OutlinedTextField(
                        value = ttsDraft,
                        onValueChange = viewModel::onTtsDraftChange,
                        label = { Text(stringResource(R.string.speech_text_to_speak_label)) },
                        placeholder = { Text(stringResource(R.string.speech_text_to_speak_placeholder)) },
                        minLines = 3,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Spacer(Modifier.height(12.dp))
                    if (isSpeaking) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(
                                text = stringResource(R.string.speech_speaking),
                                style = MaterialTheme.typography.bodyMedium,
                                modifier = Modifier.weight(1f),
                            )
                            OutlinedButton(onClick = viewModel::stopSpeaking) {
                                Icon(Icons.Filled.Stop, contentDescription = null)
                                Spacer(Modifier.size(8.dp))
                                Text(stringResource(R.string.speech_stop_speaking_button))
                            }
                        }
                    } else {
                        Button(
                            onClick = viewModel::speakDraft,
                            enabled = ttsDraft.isNotBlank(),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Icon(Icons.AutoMirrored.Filled.VolumeUp, contentDescription = null)
                            Spacer(Modifier.size(8.dp))
                            Text(stringResource(R.string.speech_speak_button))
                        }
                    }
                }
            }

            Text(
                text = stringResource(R.string.speech_engine_note),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun SpeechModelStatus(
    modelName: String,
    isLoaded: Boolean,
) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(
            text = modelName,
            style = MaterialTheme.typography.titleSmall,
            modifier = Modifier.weight(1f),
        )
        if (isLoaded) {
            Icon(
                Icons.Filled.CheckCircle,
                contentDescription = stringResource(R.string.common_loaded),
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(18.dp),
            )
            Spacer(Modifier.size(6.dp))
            Text(
                text = stringResource(R.string.common_loaded),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
