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
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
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
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.lwwzh.edgemind.R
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
import com.lwwzh.edgemind.ui.ModelsSection
import com.lwwzh.edgemind.ui.formatBytes
import com.lwwzh.edgemind.ui.formatParamCount
import com.lwwzh.edgemind.ui.modelsSectionIndex
import java.io.File
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ModelsScreen(
    viewModel: ModelsViewModel,
    modifier: Modifier = Modifier,
    section: ModelsSection = ModelsSection.TEXT,
    sectionRequestId: Int = 0,
    onClose: (() -> Unit)? = null,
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

    // Section-aware entry (issue #4): scroll to the requested engine section
    // whenever a studio CTA re-requests it (requestId changes even for the
    // same section). Index math mirrors the LazyColumn order below and is
    // pinned by StudioNavTest.
    val listState = rememberLazyListState()
    LaunchedEffect(section, sectionRequestId) {
        val index = modelsSectionIndex(
            section = section,
            localTextCount = localModels.size,
            localAudioCount = localAudioModels.size,
            localSdCount = localSdModels.size,
            llmGroupSizes = viewModel.catalog.groupBy { it.family }.values.map { it.size },
            audioGroupSizes = viewModel.audioCatalog.groupBy { it.task }.values.map { it.size },
        )
        try {
            listState.scrollToItem(index)
        } catch (e: IllegalArgumentException) {
            // Anchor outside the current item count (lists still refreshing);
            // the section header remains reachable by scrolling.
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
            TopAppBar(
                title = { Text(stringResource(R.string.nav_models)) },
                windowInsets = WindowInsets(0, 0, 0, 0),
                navigationIcon = {
                    if (onClose != null) {
                        IconButton(onClick = onClose) {
                            Icon(
                                Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = stringResource(R.string.common_close),
                            )
                        }
                    }
                },
            )
        },
    ) { padding ->
        LazyColumn(
            state = listState,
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
                            Text(stringResource(R.string.models_intro_title), style = MaterialTheme.typography.titleMedium)
                        }
                        Spacer(Modifier.height(8.dp))
                        Text(
                            text = stringResource(R.string.models_intro_body),
                            style = MaterialTheme.typography.bodyMedium,
                        )
                        if (isLoading) {
                            Spacer(Modifier.height(10.dp))
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                CircularProgressIndicator(modifier = Modifier.size(18.dp))
                                Spacer(Modifier.size(8.dp))
                                Text(
                                    text = stringResource(R.string.models_loading_file, File((engineState as EngineState.Loading).modelPath).name),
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
                                    text = stringResource(R.string.models_loading_file, File((audioEngineState as AudioEngineState.Loading).modelPath).name),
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
                                    text = stringResource(R.string.models_loading_file, File((sdEngineState as SdEngineState.Loading).modelPath).name),
                                    style = MaterialTheme.typography.bodyMedium,
                                )
                            }
                        }
                    }
                }
            }

            item(key = "downloaded-header") {
                Text(stringResource(R.string.models_downloaded_header), style = MaterialTheme.typography.titleMedium)
            }

            if (localModels.isEmpty()) {
                item(key = "downloaded-empty") {
                    Text(
                        text = stringResource(R.string.models_empty_downloaded),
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
                                        label = { Text(stringResource(R.string.common_loaded)) },
                                        leadingIcon = {
                                            Icon(Icons.Filled.CheckCircle, contentDescription = null, modifier = Modifier.size(16.dp))
                                        },
                                    )
                                }
                                IconButton(onClick = { confirmDelete = model }) {
                                    Icon(Icons.Filled.Delete, contentDescription = stringResource(R.string.models_delete_model_cd))
                                }
                            }
                            if (loaded?.info != null && isLoaded) {
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    text = stringResource(
                                        R.string.models_loaded_info,
                                        loaded.info.description,
                                        formatParamCount(loaded.info.paramCount),
                                        loaded.info.contextSize,
                                    ),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            Spacer(Modifier.height(10.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                if (isLoaded) {
                                    OutlinedButton(onClick = { viewModel.unloadModel() }) {
                                        Text(stringResource(R.string.common_unload))
                                    }
                                } else {
                                    Button(
                                        onClick = { viewModel.loadModel(model) },
                                        enabled = !isLoading,
                                    ) {
                                        Text(if (isLoading) stringResource(R.string.common_loading) else stringResource(R.string.common_load))
                                    }
                                }
                            }
                        }
                    }
                }
            }

            if (localAudioModels.isNotEmpty()) {
                item(key = "audio-downloaded-header") {
                    Text(stringResource(R.string.models_speech_on_device_header), style = MaterialTheme.typography.titleMedium)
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
                                        text = stringResource(
                                            R.string.models_local_speech_meta,
                                            model.task?.name ?: stringResource(R.string.models_speech_fallback_task),
                                            model.family ?: "audio.cpp",
                                            formatBytes(model.sizeBytes),
                                        ),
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
                                        label = { Text(stringResource(R.string.common_loaded)) },
                                        leadingIcon = {
                                            Icon(Icons.Filled.CheckCircle, contentDescription = null, modifier = Modifier.size(16.dp))
                                        },
                                    )
                                }
                                IconButton(onClick = { confirmDeleteAudio = model }) {
                                    Icon(Icons.Filled.Delete, contentDescription = stringResource(R.string.models_delete_speech_model_cd))
                                }
                            }
                            Spacer(Modifier.height(10.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                if (isAudioLoaded) {
                                    OutlinedButton(onClick = { viewModel.unloadAudioModel(model) }) {
                                        Text(stringResource(R.string.common_unload))
                                    }
                                } else {
                                    Button(
                                        onClick = { viewModel.loadAudioModel(model) },
                                        enabled = !isLoadingAudio,
                                    ) {
                                        Text(if (isLoadingAudio) stringResource(R.string.common_loading) else stringResource(R.string.common_load))
                                    }
                                }
                            }
                            if (isAudioLoaded) {
                                Spacer(Modifier.height(6.dp))
                                Text(
                                    text = stringResource(R.string.models_audio_loaded_note),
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
                    Text(stringResource(R.string.models_image_on_device_header), style = MaterialTheme.typography.titleMedium)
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
                                        text = stringResource(
                                            R.string.models_local_sd_meta,
                                            model.catalog?.family ?: "stable-diffusion.cpp",
                                            formatBytes(model.sizeBytes),
                                        ),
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
                                        label = { Text(stringResource(R.string.common_loaded)) },
                                        leadingIcon = {
                                            Icon(Icons.Filled.CheckCircle, contentDescription = null, modifier = Modifier.size(16.dp))
                                        },
                                    )
                                }
                                IconButton(onClick = { confirmDeleteSd = model }) {
                                    Icon(Icons.Filled.Delete, contentDescription = stringResource(R.string.models_delete_image_model_cd))
                                }
                            }
                            Spacer(Modifier.height(10.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                if (isSdLoaded) {
                                    OutlinedButton(onClick = { viewModel.unloadSdModel(model) }) {
                                        Text(stringResource(R.string.common_unload))
                                    }
                                } else {
                                    Button(
                                        onClick = { viewModel.loadSdModel(model) },
                                        enabled = !isLoadingSd,
                                    ) {
                                        Text(if (isLoadingSd) stringResource(R.string.common_loading) else stringResource(R.string.common_load))
                                    }
                                }
                            }
                            if (isSdLoaded) {
                                Spacer(Modifier.height(6.dp))
                                Text(
                                    text = stringResource(R.string.models_sd_loaded_note),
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
                    Text(if (importing) stringResource(R.string.models_importing) else stringResource(R.string.models_import_button))
                }
                if (importing) {
                    Spacer(Modifier.height(8.dp))
                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                }
            }

            item(key = "catalog-header") {
                Spacer(Modifier.height(4.dp))
                Text(stringResource(R.string.models_available_header), style = MaterialTheme.typography.titleMedium)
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
                Text(stringResource(R.string.models_speech_download_header), style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(4.dp))
                Text(
                    text = stringResource(R.string.models_speech_download_body),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            viewModel.audioCatalog.groupBy { it.task }.forEach { (task, models) ->
                item(key = "audio-family-$task") {
                    Text(
                        text = if (task == AudioTask.ASR) stringResource(R.string.models_task_asr_header) else stringResource(R.string.models_task_tts_header),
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
                Text(stringResource(R.string.models_image_download_header), style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(4.dp))
                Text(
                    text = stringResource(R.string.models_image_download_body),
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
                    text = stringResource(R.string.models_footer),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }

    confirmDelete?.let { model ->
        AlertDialog(
            onDismissRequest = { confirmDelete = null },
            title = { Text(stringResource(R.string.models_delete_title)) },
            text = {
                Text(stringResource(R.string.models_delete_body, model.name, formatBytes(model.sizeBytes)))
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        viewModel.deleteModel(model)
                        confirmDelete = null
                    },
                ) { Text(stringResource(R.string.common_delete)) }
            },
            dismissButton = {
                TextButton(onClick = { confirmDelete = null }) { Text(stringResource(R.string.common_cancel)) }
            },
        )
    }

    confirmDeleteSd?.let { model ->
        AlertDialog(
            onDismissRequest = { confirmDeleteSd = null },
            title = { Text(stringResource(R.string.models_delete_image_title)) },
            text = {
                Text(stringResource(R.string.models_delete_body, model.name, formatBytes(model.sizeBytes)))
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        viewModel.deleteSdModel(model)
                        confirmDeleteSd = null
                    },
                ) { Text(stringResource(R.string.common_delete)) }
            },
            dismissButton = {
                TextButton(onClick = { confirmDeleteSd = null }) { Text(stringResource(R.string.common_cancel)) }
            },
        )
    }

    confirmDeleteAudio?.let { model ->
        AlertDialog(
            onDismissRequest = { confirmDeleteAudio = null },
            title = { Text(stringResource(R.string.models_delete_speech_title)) },
            text = {
                Text(stringResource(R.string.models_delete_body, model.name, formatBytes(model.sizeBytes)))
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        viewModel.deleteAudioModel(model)
                        confirmDeleteAudio = null
                    },
                ) { Text(stringResource(R.string.common_delete)) }
            },
            dismissButton = {
                TextButton(onClick = { confirmDeleteAudio = null }) { Text(stringResource(R.string.common_cancel)) }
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
                        label = { Text(stringResource(R.string.models_on_device_chip)) },
                        leadingIcon = {
                            Icon(Icons.Filled.CheckCircle, contentDescription = null, modifier = Modifier.size(16.dp))
                        },
                    )
                }
            }
            Spacer(Modifier.height(6.dp))
            Text(stringResource(catalog.descriptionRes), style = MaterialTheme.typography.bodyMedium)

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
                            text = stringResource(
                                R.string.models_download_progress,
                                formatBytes(state.downloadedBytes),
                                formatBytes(state.totalBytes),
                                (state.fraction * 100).toInt(),
                            ),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.weight(1f),
                        )
                        IconButton(onClick = onCancel, modifier = Modifier.size(36.dp)) {
                            Icon(Icons.Filled.Stop, contentDescription = stringResource(R.string.models_cancel_download_cd))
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
                        Text(stringResource(R.string.models_retry_download))
                    }
                }
                DownloadState.Idle -> {
                    if (!downloaded) {
                        Spacer(Modifier.height(10.dp))
                        OutlinedButton(onClick = onDownload) {
                            Icon(Icons.Filled.CloudDownload, contentDescription = null)
                            Spacer(Modifier.size(8.dp))
                            Text(stringResource(R.string.common_download))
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
                            stringResource(R.string.models_projector_on_device),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                } else when (val pState = projectorState) {
                    is DownloadState.Running -> {
                        Text(
                            stringResource(R.string.models_projector_downloading, formatBytes(catalog.mmprojSizeBytes)),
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
                                text = stringResource(
                                R.string.models_download_progress,
                                formatBytes(pState.downloadedBytes),
                                formatBytes(pState.totalBytes),
                                (pState.fraction * 100).toInt(),
                            ),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.weight(1f),
                            )
                            IconButton(onClick = onCancelProjector, modifier = Modifier.size(36.dp)) {
                                Icon(Icons.Filled.Stop, contentDescription = stringResource(R.string.models_cancel_projector_download_cd))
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
                            Text(stringResource(R.string.models_retry_projector_download))
                        }
                    }
                    DownloadState.Idle -> {
                        OutlinedButton(onClick = onDownloadProjector) {
                            Icon(Icons.Filled.CloudDownload, contentDescription = null)
                            Spacer(Modifier.size(8.dp))
                            Text(
                                stringResource(
                                    R.string.models_projector_download_button,
                                    formatBytes(catalog.mmprojSizeBytes),
                                ),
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
                        label = { Text(stringResource(R.string.models_on_device_chip)) },
                        leadingIcon = {
                            Icon(Icons.Filled.CheckCircle, contentDescription = null, modifier = Modifier.size(16.dp))
                        },
                    )
                }
            }
            Spacer(Modifier.height(6.dp))
            Text(stringResource(catalog.descriptionRes), style = MaterialTheme.typography.bodyMedium)
            Spacer(Modifier.height(4.dp))
            Text(
                text = stringResource(R.string.models_license, catalog.license),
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
                            text = stringResource(
                                R.string.models_download_progress,
                                formatBytes(state.downloadedBytes),
                                formatBytes(state.totalBytes),
                                (state.fraction * 100).toInt(),
                            ),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.weight(1f),
                        )
                        IconButton(onClick = onCancel, modifier = Modifier.size(36.dp)) {
                            Icon(Icons.Filled.Stop, contentDescription = stringResource(R.string.models_cancel_download_cd))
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
                        Text(stringResource(R.string.models_retry_download))
                    }
                }
                DownloadState.Idle -> {
                    if (!downloaded) {
                        Spacer(Modifier.height(10.dp))
                        OutlinedButton(onClick = onDownload) {
                            Icon(Icons.Filled.CloudDownload, contentDescription = null)
                            Spacer(Modifier.size(8.dp))
                            Text(stringResource(R.string.common_download))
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
                        label = { Text(stringResource(R.string.models_on_device_chip)) },
                        leadingIcon = {
                            Icon(Icons.Filled.CheckCircle, contentDescription = null, modifier = Modifier.size(16.dp))
                        },
                    )
                }
            }
            Spacer(Modifier.height(6.dp))
            Text(stringResource(catalog.descriptionRes), style = MaterialTheme.typography.bodyMedium)
            Spacer(Modifier.height(4.dp))
            Text(
                text = stringResource(R.string.models_license, catalog.license),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                text = stringResource(
                    R.string.models_recommended_defaults,
                    pluralStringResource(R.plurals.create_steps, catalog.defaultSteps, catalog.defaultSteps),
                    catalog.defaultCfg,
                    catalog.defaultSamplerWire,
                ),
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
                            text = stringResource(
                                R.string.models_download_progress,
                                formatBytes(state.downloadedBytes),
                                formatBytes(state.totalBytes),
                                (state.fraction * 100).toInt(),
                            ),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.weight(1f),
                        )
                        IconButton(onClick = onCancel, modifier = Modifier.size(36.dp)) {
                            Icon(Icons.Filled.Stop, contentDescription = stringResource(R.string.models_cancel_download_cd))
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
                        Text(stringResource(R.string.models_retry_download))
                    }
                }
                DownloadState.Idle -> {
                    if (!downloaded) {
                        Spacer(Modifier.height(10.dp))
                        OutlinedButton(onClick = onDownload) {
                            Icon(Icons.Filled.CloudDownload, contentDescription = null)
                            Spacer(Modifier.size(8.dp))
                            Text(stringResource(R.string.common_download))
                        }
                    }
                }
            }
        }
    }
}
