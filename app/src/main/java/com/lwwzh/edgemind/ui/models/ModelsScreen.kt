package com.lwwzh.edgemind.ui.models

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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.lwwzh.edgemind.core.inference.AudioEngineState
import com.lwwzh.edgemind.core.inference.EngineState
import com.lwwzh.edgemind.core.inference.SdEngineState
import com.lwwzh.edgemind.core.models.AudioCatalogModel
import com.lwwzh.edgemind.core.models.AudioTask
import com.lwwzh.edgemind.core.models.CatalogModel
import com.lwwzh.edgemind.core.models.DownloadState
import com.lwwzh.edgemind.core.models.LocalAudioModel
import com.lwwzh.edgemind.core.models.LocalModel
import com.lwwzh.edgemind.core.models.LocalSdModel
import com.lwwzh.edgemind.core.models.SdCatalogModel
import com.lwwzh.edgemind.ui.formatBytes
import com.lwwzh.edgemind.ui.formatParamCount
import java.io.File
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ModelsScreen(
    viewModel: ModelsViewModel,
    modifier: Modifier = Modifier,
) {
    val localModels by viewModel.localModels.collectAsStateWithLifecycle()
    val localAudioModels by viewModel.localAudioModels.collectAsStateWithLifecycle()
    val localSdModels by viewModel.localSdModels.collectAsStateWithLifecycle()
    val downloads by viewModel.downloads.collectAsStateWithLifecycle()
    val engineState by viewModel.engineState.collectAsStateWithLifecycle()
    val audioEngineState by viewModel.audioEngineState.collectAsStateWithLifecycle()
    val sdEngineState by viewModel.sdEngineState.collectAsStateWithLifecycle()
    val importing by viewModel.importing.collectAsStateWithLifecycle()
    val errorMessage by viewModel.errorMessage.collectAsStateWithLifecycle()

    val snackbarHostState = remember { SnackbarHostState() }
    LaunchedEffect(errorMessage) {
        errorMessage?.let { message ->
            snackbarHostState.showSnackbar(message)
            viewModel.consumeError()
        }
    }

    val importLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri != null) viewModel.importFromUri(uri)
    }

    val loaded = engineState as? EngineState.Loaded
    val isLoading = engineState is EngineState.Loading
    val audioLoaded = audioEngineState as? AudioEngineState.Loaded
    val isLoadingAudio = audioEngineState is AudioEngineState.Loading
    val sdLoaded = sdEngineState as? SdEngineState.Loaded
    val isLoadingSd = sdEngineState is SdEngineState.Loading
    var confirmDelete by remember { mutableStateOf<LocalModel?>(null) }
    var confirmDeleteAudio by remember { mutableStateOf<LocalAudioModel?>(null) }
    var confirmDeleteSd by remember { mutableStateOf<LocalSdModel?>(null) }

    Scaffold(
        modifier = modifier,
        // Root Scaffold in EdgeMindNav already applies window insets once.
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(title = { Text("Models") }, windowInsets = WindowInsets(0, 0, 0, 0))
        },
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item(key = "intro") {
                Card(
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.secondaryContainer,
                        contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                    ),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Filled.Memory, contentDescription = null)
                            Spacer(Modifier.size(8.dp))
                            Text("On-device GGUF models", style = MaterialTheme.typography.titleMedium)
                        }
                        Spacer(Modifier.height(8.dp))
                        Text(
                            text = "Models are stored in app storage on this device and run locally " +
                                "with llama.cpp (CPU). Multimodal models can also download a vision " +
                                "projector to see images, video frames, and audio you attach. " +
                                "A 3B model needs roughly 4 GB of free RAM.",
                            style = MaterialTheme.typography.bodyMedium,
                        )
                        if (isLoading) {
                            Spacer(Modifier.height(10.dp))
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                CircularProgressIndicator(modifier = Modifier.size(18.dp))
                                Spacer(Modifier.size(8.dp))
                                Text(
                                    text = "Loading ${File((engineState as EngineState.Loading).modelPath).name}...",
                                    style = MaterialTheme.typography.bodyMedium,
                                )
                            }
                        }
                        if (isLoadingAudio) {
                            Spacer(Modifier.height(10.dp))
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                CircularProgressIndicator(modifier = Modifier.size(18.dp))
                                Spacer(Modifier.size(8.dp))
                                Text(
                                    text = "Loading ${File((audioEngineState as AudioEngineState.Loading).modelPath).name}...",
                                    style = MaterialTheme.typography.bodyMedium,
                                )
                            }
                        }
                        if (isLoadingSd) {
                            Spacer(Modifier.height(10.dp))
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                CircularProgressIndicator(modifier = Modifier.size(18.dp))
                                Spacer(Modifier.size(8.dp))
                                Text(
                                    text = "Loading ${File((sdEngineState as SdEngineState.Loading).modelPath).name}...",
                                    style = MaterialTheme.typography.bodyMedium,
                                )
                            }
                        }
                    }
                }
            }

            item(key = "downloaded-header") {
                Text("Downloaded", style = MaterialTheme.typography.titleMedium)
            }

            if (localModels.isEmpty()) {
                item(key = "downloaded-empty") {
                    Text(
                        text = "No models on this device yet. Download one below or import a .gguf file.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            } else {
                items(localModels, key = { it.path }) { model ->
                    val isLoaded = loaded?.modelPath == model.path
                    Card(modifier = Modifier.fillMaxWidth()) {
                        Column(modifier = Modifier.padding(16.dp)) {
                            Row(verticalAlignment = Alignment.Top) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = model.name,
                                        style = MaterialTheme.typography.titleSmall,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Text(
                                        text = formatBytes(model.sizeBytes),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                if (isLoaded) {
                                    AssistChip(
                                        onClick = {},
                                        label = { Text("Loaded") },
                                        leadingIcon = {
                                            Icon(Icons.Filled.CheckCircle, contentDescription = null, modifier = Modifier.size(16.dp))
                                        },
                                    )
                                }
                                IconButton(onClick = { confirmDelete = model }) {
                                    Icon(Icons.Filled.Delete, contentDescription = "Delete model")
                                }
                            }
                            if (loaded?.info != null && isLoaded) {
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    text = "${loaded.info.description} · ${formatParamCount(loaded.info.paramCount)} · " +
                                        "ctx ${loaded.info.contextSize}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            Spacer(Modifier.height(10.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                if (isLoaded) {
                                    OutlinedButton(onClick = { viewModel.unloadModel() }) {
                                        Text("Unload")
                                    }
                                } else {
                                    Button(
                                        onClick = { viewModel.loadModel(model) },
                                        enabled = !isLoading,
                                    ) {
                                        Text(if (isLoading) "Loading..." else "Load")
                                    }
                                }
                            }
                        }
                    }
                }
            }

            if (localAudioModels.isNotEmpty()) {
                item(key = "audio-downloaded-header") {
                    Text("Speech models on device", style = MaterialTheme.typography.titleMedium)
                }

                items(localAudioModels, key = { "audio-${it.path}" }) { model ->
                    val isAudioLoaded = audioLoaded?.modelPath == model.path
                    Card(modifier = Modifier.fillMaxWidth()) {
                        Column(modifier = Modifier.padding(16.dp)) {
                            Row(verticalAlignment = Alignment.Top) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = model.name,
                                        style = MaterialTheme.typography.titleSmall,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Text(
                                        text = "${model.task?.name ?: "Speech"} · " +
                                            "${model.family ?: "audio.cpp"} · " +
                                            formatBytes(model.sizeBytes),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                    model.catalog?.license?.let { license ->
                                        Text(
                                            text = license,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                }
                                if (isAudioLoaded) {
                                    AssistChip(
                                        onClick = {},
                                        label = { Text("Loaded") },
                                        leadingIcon = {
                                            Icon(Icons.Filled.CheckCircle, contentDescription = null, modifier = Modifier.size(16.dp))
                                        },
                                    )
                                }
                                IconButton(onClick = { confirmDeleteAudio = model }) {
                                    Icon(Icons.Filled.Delete, contentDescription = "Delete speech model")
                                }
                            }
                            Spacer(Modifier.height(10.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                if (isAudioLoaded) {
                                    OutlinedButton(onClick = { viewModel.unloadAudioModel(model) }) {
                                        Text("Unload")
                                    }
                                } else {
                                    Button(
                                        onClick = { viewModel.loadAudioModel(model) },
                                        enabled = !isLoadingAudio,
                                    ) {
                                        Text(if (isLoadingAudio) "Loading..." else "Load")
                                    }
                                }
                            }
                            if (isAudioLoaded) {
                                Spacer(Modifier.height(6.dp))
                                Text(
                                    text = "The chat model was unloaded to free memory. " +
                                        "Reload it from above when you want to chat again.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }
            }

            if (localSdModels.isNotEmpty()) {
                item(key = "sd-downloaded-header") {
                    Text("Image models on device", style = MaterialTheme.typography.titleMedium)
                }

                items(localSdModels, key = { "sd-${it.primaryPath}" }) { model ->
                    val isSdLoaded = sdLoaded?.modelPath == model.primaryPath
                    Card(modifier = Modifier.fillMaxWidth()) {
                        Column(modifier = Modifier.padding(16.dp)) {
                            Row(verticalAlignment = Alignment.Top) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = model.name,
                                        style = MaterialTheme.typography.titleSmall,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Text(
                                        text = "${model.catalog?.family ?: "stable-diffusion.cpp"} · " +
                                            formatBytes(model.sizeBytes),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                    model.catalog?.license?.let { license ->
                                        Text(
                                            text = license,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                }
                                if (isSdLoaded) {
                                    AssistChip(
                                        onClick = {},
                                        label = { Text("Loaded") },
                                        leadingIcon = {
                                            Icon(Icons.Filled.CheckCircle, contentDescription = null, modifier = Modifier.size(16.dp))
                                        },
                                    )
                                }
                                IconButton(onClick = { confirmDeleteSd = model }) {
                                    Icon(Icons.Filled.Delete, contentDescription = "Delete image model")
                                }
                            }
                            Spacer(Modifier.height(10.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                if (isSdLoaded) {
                                    OutlinedButton(onClick = { viewModel.unloadSdModel(model) }) {
                                        Text("Unload")
                                    }
                                } else {
                                    Button(
                                        onClick = { viewModel.loadSdModel(model) },
                                        enabled = !isLoadingSd,
                                    ) {
                                        Text(if (isLoadingSd) "Loading..." else "Load")
                                    }
                                }
                            }
                            if (isSdLoaded) {
                                Spacer(Modifier.height(6.dp))
                                Text(
                                    text = "The chat model was unloaded to free memory. " +
                                        "Generate images from the Create tab.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }
            }

            item(key = "import") {
                OutlinedButton(
                    onClick = { importLauncher.launch(arrayOf("*/*")) },
                    enabled = !importing,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Icon(Icons.Filled.FolderOpen, contentDescription = null)
                    Spacer(Modifier.size(8.dp))
                    Text(if (importing) "Importing..." else "Import .gguf from device")
                }
                if (importing) {
                    Spacer(Modifier.height(8.dp))
                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                }
            }

            item(key = "catalog-header") {
                Spacer(Modifier.height(4.dp))
                Text("Available to download", style = MaterialTheme.typography.titleMedium)
            }

            viewModel.catalog.groupBy { it.family }.forEach { (family, models) ->
                item(key = "catalog-family-$family") {
                    Text(
                        text = family,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(top = 8.dp),
                    )
                }
                items(models, key = { it.id }) { catalog ->
                    CatalogCard(
                        catalog = catalog,
                        state = downloads[catalog.id] ?: DownloadState.Idle,
                        downloaded = viewModel.isDownloaded(catalog),
                        onDownload = { viewModel.download(catalog) },
                        onCancel = { viewModel.cancelDownload(catalog.id) },
                        projectorState = downloads[viewModel.projectorKey(catalog.id)]
                            ?: DownloadState.Idle,
                        projectorDownloaded = viewModel.isProjectorDownloaded(catalog),
                        onDownloadProjector = { viewModel.downloadProjector(catalog) },
                        onCancelProjector = { viewModel.cancelProjector(catalog) },
                    )
                }
            }

            item(key = "audio-catalog-header") {
                Spacer(Modifier.height(4.dp))
                Text("Speech models to download", style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(4.dp))
                Text(
                    text = "On-device speech via audio.cpp. Only one heavy engine " +
                        "(chat or speech) stays loaded at a time; loading one unloads the other.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            viewModel.audioCatalog.groupBy { it.task }.forEach { (task, models) ->
                item(key = "audio-family-$task") {
                    Text(
                        text = if (task == AudioTask.ASR) "Transcription (ASR)" else "Speech (TTS)",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(top = 8.dp),
                    )
                }
                items(models, key = { "audio-catalog-${it.id}" }) { catalog ->
                    AudioCatalogCard(
                        catalog = catalog,
                        state = downloads[catalog.id] ?: DownloadState.Idle,
                        downloaded = viewModel.isAudioDownloaded(catalog),
                        onDownload = { viewModel.downloadAudio(catalog) },
                        onCancel = { viewModel.cancelAudioDownload(catalog.id) },
                    )
                }
            }

            item(key = "sd-catalog-header") {
                Spacer(Modifier.height(4.dp))
                Text("Image models to download", style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(4.dp))
                Text(
                    text = "On-device image generation via stable-diffusion.cpp. " +
                        "Only one heavy engine (chat, speech or images) stays loaded " +
                        "at a time; loading one unloads the others.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            items(viewModel.sdCatalog, key = { "sd-catalog-${it.id}" }) { catalog ->
                SdCatalogCard(
                    catalog = catalog,
                    state = downloads[catalog.id] ?: DownloadState.Idle,
                    downloaded = viewModel.isSdDownloaded(catalog),
                    onDownload = { viewModel.downloadSd(catalog) },
                    onCancel = { viewModel.cancelSdDownload(catalog.id) },
                )
            }

            item(key = "footer") {
                Text(
                    text = "Downloads are resumable. Imported files are copied into app storage; " +
                        "the original file on your device is left untouched.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }

    confirmDelete?.let { model ->
        AlertDialog(
            onDismissRequest = { confirmDelete = null },
            title = { Text("Delete model?") },
            text = {
                Text("${model.name} (${formatBytes(model.sizeBytes)}) will be removed from this device.")
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        viewModel.deleteModel(model)
                        confirmDelete = null
                    },
                ) { Text("Delete") }
            },
            dismissButton = {
                TextButton(onClick = { confirmDelete = null }) { Text("Cancel") }
            },
        )
    }

    confirmDeleteSd?.let { model ->
        AlertDialog(
            onDismissRequest = { confirmDeleteSd = null },
            title = { Text("Delete image model?") },
            text = {
                Text("${model.name} (${formatBytes(model.sizeBytes)}) will be removed from this device.")
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        viewModel.deleteSdModel(model)
                        confirmDeleteSd = null
                    },
                ) { Text("Delete") }
            },
            dismissButton = {
                TextButton(onClick = { confirmDeleteSd = null }) { Text("Cancel") }
            },
        )
    }

    confirmDeleteAudio?.let { model ->
        AlertDialog(
            onDismissRequest = { confirmDeleteAudio = null },
            title = { Text("Delete speech model?") },
            text = {
                Text("${model.name} (${formatBytes(model.sizeBytes)}) will be removed from this device.")
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        viewModel.deleteAudioModel(model)
                        confirmDeleteAudio = null
                    },
                ) { Text("Delete") }
            },
            dismissButton = {
                TextButton(onClick = { confirmDeleteAudio = null }) { Text("Cancel") }
            },
        )
    }
}

@Composable
private fun CatalogCard(
    catalog: CatalogModel,
    state: DownloadState,
    downloaded: Boolean,
    onDownload: () -> Unit,
    onCancel: () -> Unit,
    projectorState: DownloadState = DownloadState.Idle,
    projectorDownloaded: Boolean = false,
    onDownloadProjector: () -> Unit = {},
    onCancelProjector: () -> Unit = {},
) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(catalog.title, style = MaterialTheme.typography.titleSmall)
                    Text(
                        text = "${catalog.paramsLabel} · ${formatBytes(catalog.sizeBytes)}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                if (downloaded) {
                    AssistChip(
                        onClick = {},
                        label = { Text("On device") },
                        leadingIcon = {
                            Icon(Icons.Filled.CheckCircle, contentDescription = null, modifier = Modifier.size(16.dp))
                        },
                    )
                }
            }
            Spacer(Modifier.height(6.dp))
            Text(catalog.description, style = MaterialTheme.typography.bodyMedium)

            when (state) {
                is DownloadState.Running -> {
                    Spacer(Modifier.height(10.dp))
                    LinearProgressIndicator(
                        progress = { state.fraction },
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Spacer(Modifier.height(6.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = String.format(
                                Locale.US,
                                "%s / %s (%d%%)",
                                formatBytes(state.downloadedBytes),
                                formatBytes(state.totalBytes),
                                (state.fraction * 100).toInt(),
                            ),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.weight(1f),
                        )
                        IconButton(onClick = onCancel, modifier = Modifier.size(36.dp)) {
                            Icon(Icons.Filled.Stop, contentDescription = "Cancel download")
                        }
                    }
                }
                is DownloadState.Failed -> {
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = state.message,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                    Spacer(Modifier.height(8.dp))
                    OutlinedButton(onClick = onDownload) {
                        Icon(Icons.Filled.CloudDownload, contentDescription = null)
                        Spacer(Modifier.size(8.dp))
                        Text("Retry download")
                    }
                }
                DownloadState.Idle -> {
                    if (!downloaded) {
                        Spacer(Modifier.height(10.dp))
                        OutlinedButton(onClick = onDownload) {
                            Icon(Icons.Filled.CloudDownload, contentDescription = null)
                            Spacer(Modifier.size(8.dp))
                            Text("Download")
                        }
                    }
                }
            }

            if (catalog.mmprojFileName != null) {
                Spacer(Modifier.height(12.dp))
                if (projectorDownloaded) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            Icons.Filled.CheckCircle,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                            tint = MaterialTheme.colorScheme.primary,
                        )
                        Spacer(Modifier.size(6.dp))
                        Text(
                            "Vision/audio projector on device",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                } else when (val pState = projectorState) {
                    is DownloadState.Running -> {
                        Text(
                            "Vision projector (${formatBytes(catalog.mmprojSizeBytes)})",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Spacer(Modifier.height(6.dp))
                        LinearProgressIndicator(
                            progress = { pState.fraction },
                            modifier = Modifier.fillMaxWidth(),
                        )
                        Spacer(Modifier.height(6.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = String.format(
                                    Locale.US,
                                    "%s / %s (%d%%)",
                                    formatBytes(pState.downloadedBytes),
                                    formatBytes(pState.totalBytes),
                                    (pState.fraction * 100).toInt(),
                                ),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.weight(1f),
                            )
                            IconButton(onClick = onCancelProjector, modifier = Modifier.size(36.dp)) {
                                Icon(Icons.Filled.Stop, contentDescription = "Cancel projector download")
                            }
                        }
                    }
                    is DownloadState.Failed -> {
                        Text(
                            text = pState.message,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error,
                        )
                        Spacer(Modifier.height(8.dp))
                        OutlinedButton(onClick = onDownloadProjector) {
                            Icon(Icons.Filled.CloudDownload, contentDescription = null)
                            Spacer(Modifier.size(8.dp))
                            Text("Retry projector download")
                        }
                    }
                    DownloadState.Idle -> {
                        OutlinedButton(onClick = onDownloadProjector) {
                            Icon(Icons.Filled.CloudDownload, contentDescription = null)
                            Spacer(Modifier.size(8.dp))
                            Text(
                                "Vision projector (~${formatBytes(catalog.mmprojSizeBytes)}), " +
                                    "enables image/video/audio input"
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AudioCatalogCard(
    catalog: AudioCatalogModel,
    state: DownloadState,
    downloaded: Boolean,
    onDownload: () -> Unit,
    onCancel: () -> Unit,
) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(catalog.title, style = MaterialTheme.typography.titleSmall)
                    Text(
                        text = "${catalog.task.name} · ${formatBytes(catalog.totalSizeBytes)}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                if (downloaded) {
                    AssistChip(
                        onClick = {},
                        label = { Text("On device") },
                        leadingIcon = {
                            Icon(Icons.Filled.CheckCircle, contentDescription = null, modifier = Modifier.size(16.dp))
                        },
                    )
                }
            }
            Spacer(Modifier.height(6.dp))
            Text(catalog.description, style = MaterialTheme.typography.bodyMedium)
            Spacer(Modifier.height(4.dp))
            Text(
                text = "License: ${catalog.license}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            when (state) {
                is DownloadState.Running -> {
                    Spacer(Modifier.height(10.dp))
                    LinearProgressIndicator(
                        progress = { state.fraction },
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Spacer(Modifier.height(6.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = String.format(
                                Locale.US,
                                "%s / %s (%d%%)",
                                formatBytes(state.downloadedBytes),
                                formatBytes(state.totalBytes),
                                (state.fraction * 100).toInt(),
                            ),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.weight(1f),
                        )
                        IconButton(onClick = onCancel, modifier = Modifier.size(36.dp)) {
                            Icon(Icons.Filled.Stop, contentDescription = "Cancel download")
                        }
                    }
                }
                is DownloadState.Failed -> {
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = state.message,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                    Spacer(Modifier.height(8.dp))
                    OutlinedButton(onClick = onDownload) {
                        Icon(Icons.Filled.CloudDownload, contentDescription = null)
                        Spacer(Modifier.size(8.dp))
                        Text("Retry download")
                    }
                }
                DownloadState.Idle -> {
                    if (!downloaded) {
                        Spacer(Modifier.height(10.dp))
                        OutlinedButton(onClick = onDownload) {
                            Icon(Icons.Filled.CloudDownload, contentDescription = null)
                            Spacer(Modifier.size(8.dp))
                            Text("Download")
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SdCatalogCard(
    catalog: SdCatalogModel,
    state: DownloadState,
    downloaded: Boolean,
    onDownload: () -> Unit,
    onCancel: () -> Unit,
) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(catalog.title, style = MaterialTheme.typography.titleSmall)
                    Text(
                        text = "${catalog.family} · ${formatBytes(catalog.totalSizeBytes)}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                if (downloaded) {
                    AssistChip(
                        onClick = {},
                        label = { Text("On device") },
                        leadingIcon = {
                            Icon(Icons.Filled.CheckCircle, contentDescription = null, modifier = Modifier.size(16.dp))
                        },
                    )
                }
            }
            Spacer(Modifier.height(6.dp))
            Text(catalog.description, style = MaterialTheme.typography.bodyMedium)
            Spacer(Modifier.height(4.dp))
            Text(
                text = "License: ${catalog.license}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                text = "Recommended: ${catalog.defaultSteps} steps · CFG ${catalog.defaultCfg} · " +
                    catalog.defaultSamplerWire,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            when (state) {
                is DownloadState.Running -> {
                    Spacer(Modifier.height(10.dp))
                    LinearProgressIndicator(
                        progress = { state.fraction },
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Spacer(Modifier.height(6.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = String.format(
                                Locale.US,
                                "%s / %s (%d%%)",
                                formatBytes(state.downloadedBytes),
                                formatBytes(state.totalBytes),
                                (state.fraction * 100).toInt(),
                            ),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.weight(1f),
                        )
                        IconButton(onClick = onCancel, modifier = Modifier.size(36.dp)) {
                            Icon(Icons.Filled.Stop, contentDescription = "Cancel download")
                        }
                    }
                }
                is DownloadState.Failed -> {
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = state.message,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                    Spacer(Modifier.height(8.dp))
                    OutlinedButton(onClick = onDownload) {
                        Icon(Icons.Filled.CloudDownload, contentDescription = null)
                        Spacer(Modifier.size(8.dp))
                        Text("Retry download")
                    }
                }
                DownloadState.Idle -> {
                    if (!downloaded) {
                        Spacer(Modifier.height(10.dp))
                        OutlinedButton(onClick = onDownload) {
                            Icon(Icons.Filled.CloudDownload, contentDescription = null)
                            Spacer(Modifier.size(8.dp))
                            Text("Download")
                        }
                    }
                }
            }
        }
    }
}
