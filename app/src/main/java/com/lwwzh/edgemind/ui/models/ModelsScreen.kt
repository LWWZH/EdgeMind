package com.lwwzh.edgemind.ui.models

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.lwwzh.edgemind.R
import com.lwwzh.edgemind.core.inference.AudioEngineState
import com.lwwzh.edgemind.core.inference.EngineState
import com.lwwzh.edgemind.core.inference.SdEngineState
import com.lwwzh.edgemind.ui.ModelsSection
import com.lwwzh.edgemind.ui.formatBytes

/** Flat list model rendered by the Models LazyColumn; built from the grouped visible entries. */
private sealed interface ModelsListItem {
    val key: String

    data class Intro(override val key: String = "intro") : ModelsListItem
    data class Header(override val key: String, val category: String) : ModelsListItem
    data class EntryGroup(override val key: String, val group: List<CatalogEntryUi>) : ModelsListItem
    data class EmptyOnDevice(override val key: String = "empty-on-device") : ModelsListItem
    data class EmptyFiltered(override val key: String = "empty-filtered") : ModelsListItem
    data class Footer(override val key: String = "footer") : ModelsListItem
}

/**
 * Models screen (issue #8): kind + On device/Discover segments, pinned
 * search/filter/sort, one shared entry card, and a pinned active-downloads
 * summary. Studio CTAs preselect kind/segment through the ViewModel
 * ([ModelsViewModel.onOpenRequest]) instead of scrolling a fixed list.
 * Window insets stay owned by the root scaffold in EdgeMindNav: the inner
 * Scaffold/TopAppBar keep `WindowInsets(0, 0, 0, 0)`.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ModelsScreen(
    viewModel: ModelsViewModel,
    modifier: Modifier = Modifier,
    section: ModelsSection = ModelsSection.TEXT,
    sectionRequestId: Int = 0,
    onClose: (() -> Unit)? = null,
) {
    val entries by viewModel.entries.collectAsStateWithLifecycle()
    val visible by viewModel.visibleEntries.collectAsStateWithLifecycle()
    val kind by viewModel.kind.collectAsStateWithLifecycle()
    val segment by viewModel.segment.collectAsStateWithLifecycle()
    val filter by viewModel.filter.collectAsStateWithLifecycle()
    val activeDownloads by viewModel.activeDownloads.collectAsStateWithLifecycle()
    val importing by viewModel.importing.collectAsStateWithLifecycle()
    val errorMessage by viewModel.errorMessage.collectAsStateWithLifecycle()
    val revealRequest by viewModel.revealRequest.collectAsStateWithLifecycle()
    val engineState by viewModel.engineState.collectAsStateWithLifecycle()
    val audioEngineState by viewModel.audioEngineState.collectAsStateWithLifecycle()
    val sdEngineState by viewModel.sdEngineState.collectAsStateWithLifecycle()

    val snackbarHostState = remember { SnackbarHostState() }
    LaunchedEffect(errorMessage) {
        errorMessage?.let { message ->
            snackbarHostState.showSnackbar(message)
            viewModel.consumeError()
        }
    }

    // Studio CTA: preselect kind (+ derived segment) directly; the request id
    // re-applies even when the same kind is requested twice in a row.
    LaunchedEffect(section, sectionRequestId) {
        viewModel.onOpenRequest(section, sectionRequestId)
    }

    // Entry search text embeds resolved (localized) descriptions; rebuild it
    // when the effective configuration/locale changes under a live screen.
    val configuration = LocalConfiguration.current
    LaunchedEffect(configuration) {
        viewModel.refreshLocalizedEntries()
    }

    val importLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri != null) {
            viewModel.importFromUri(uri)
            viewModel.selectKind(ModelsSection.TEXT)
            viewModel.selectSegment(ModelsSegment.ON_DEVICE)
        }
    }

    val isLoadingLlm = engineState is EngineState.Loading
    val isLoadingAudio = audioEngineState is AudioEngineState.Loading
    val isLoadingSd = sdEngineState is SdEngineState.Loading
    val loadingFileNames = listOfNotNull(
        (engineState as? EngineState.Loading)?.modelPath?.substringAfterLast('/'),
        (audioEngineState as? AudioEngineState.Loading)?.modelPath?.substringAfterLast('/'),
        (sdEngineState as? SdEngineState.Loading)?.modelPath?.substringAfterLast('/'),
    )

    var confirmDeleteEntry by remember { mutableStateOf<CatalogEntryUi?>(null) }
    var expandedGroupKeys by remember { mutableStateOf<Set<String>>(emptySet()) }

    val categories = remember(entries, kind) { availableCategories(entries, kind) }

    val cardActions = remember {
        CatalogEntryActions(
            onDownload = { viewModel.entryDownload(it) },
            onCancel = { entry, projector -> viewModel.entryCancel(entry, projector) },
            onDownloadProjector = { viewModel.entryDownloadProjector(it) },
            onToggleLoad = { viewModel.entryToggleLoad(it) },
            onDelete = { confirmDeleteEntry = it },
        )
    }

    // Build the flat item list the LazyColumn renders. Headers appear when
    // the category changes; reveal scrolling looks keys up in this exact
    // list, so no index arithmetic mirrors the layout any more.
    val listItems = remember(visible.groups, kind, segment, filter) {
        val items = mutableListOf<ModelsListItem>()
        if (visible.groups.isEmpty()) {
            if (visible.totalCount == 0 && segment == ModelsSegment.ON_DEVICE) {
                items += ModelsListItem.EmptyOnDevice()
            } else {
                items += ModelsListItem.EmptyFiltered()
            }
            return@remember items
        }
        if (segment == ModelsSegment.DISCOVER && !filter.hasActiveFilters) {
            items += ModelsListItem.Intro()
        }
        var lastCategory: String? = null
        val headerOccurrences = mutableMapOf<String, Int>()
        visible.groups.forEach { group ->
            val category = group.first().category
            // Imported/unknown locals have no family; they render without a header.
            // MRU order can revisit a family, so header keys carry an occurrence
            // counter to stay unique in the LazyColumn.
            if (category.isNotBlank() && category != lastCategory) {
                lastCategory = category
                val occurrence = (headerOccurrences[category] ?: 0) + 1
                headerOccurrences[category] = occurrence
                items += ModelsListItem.Header(
                    key = "header-${kind.name}-$segment-$category-$occurrence",
                    category = category,
                )
            }
            items += ModelsListItem.EntryGroup(
                key = "group-${group.first().groupKey}",
                group = group,
            )
        }
        items += ModelsListItem.Footer()
        items
    }

    val listState = rememberLazyListState()
    // Scroll at most once per reveal request, retrying while the cleared-filter
    // list settles; download-progress ticks rebuild listItems but must not
    // keep yanking the scroll position back.
    var handledRevealNonce by remember { mutableStateOf<Int?>(null) }
    LaunchedEffect(listItems, revealRequest) {
        val request = revealRequest ?: return@LaunchedEffect
        if (request.nonce == handledRevealNonce) return@LaunchedEffect
        val targetEntry = entries.firstOrNull { it.key == request.entryKey }
        if (targetEntry == null || targetEntry.kind != kind || targetEntry.homeSegment != segment) {
            // Gone, or moved to another kind/segment since the tap (e.g. its
            // download just completed): stop retrying instead of scrolling
            // whenever the user later happens to land on that segment.
            handledRevealNonce = request.nonce
            return@LaunchedEffect
        }
        val index = listItems.indexOfFirst { item ->
            item is ModelsListItem.EntryGroup && item.group.any { it.key == request.entryKey }
        }
        if (index >= 0) {
            handledRevealNonce = request.nonce
            val item = listItems[index] as ModelsListItem.EntryGroup
            expandedGroupKeys = expandedGroupKeys + item.group.first().groupKey
            try {
                listState.scrollToItem(index)
            } catch (e: IllegalArgumentException) {
                // Anchor outside the current item count (lists still refreshing).
            }
        }
    }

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
                actions = {
                    TextButton(
                        onClick = { importLauncher.launch(arrayOf("*/*")) },
                        enabled = !importing,
                    ) {
                        Icon(Icons.Filled.FolderOpen, contentDescription = null)
                        Spacer(Modifier.size(6.dp))
                        Text(
                            if (importing) stringResource(R.string.models_importing)
                            else stringResource(R.string.models_import_action),
                        )
                    }
                },
            )
        },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
        ) {
            if (importing) {
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            }

            if (activeDownloads.isNotEmpty() || loadingFileNames.isNotEmpty()) {
                Column(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    if (activeDownloads.isNotEmpty()) {
                        ActiveDownloadsBar(
                            items = activeDownloads,
                            onCancel = { cancelKey -> viewModel.cancelDownload(cancelKey) },
                            onReveal = { entryKey -> viewModel.revealEntry(entryKey) },
                        )
                    }
                    loadingFileNames.forEach { fileName ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            CircularProgressIndicator(modifier = Modifier.size(18.dp))
                            Spacer(Modifier.size(8.dp))
                            Text(
                                text = stringResource(R.string.models_loading_file, fileName),
                                style = MaterialTheme.typography.bodyMedium,
                            )
                        }
                    }
                }
            }

            ModelsFilterControls(
                kind = kind,
                segment = segment,
                filter = filter,
                categories = categories,
                shownCount = visible.shownCount,
                totalCount = visible.totalCount,
                onSelectKind = { viewModel.selectKind(it) },
                onSelectSegment = { viewModel.selectSegment(it) },
                onQueryChange = { viewModel.setQuery(it) },
                onToggleCategory = { viewModel.toggleCategory(it) },
                onToggleStatus = { viewModel.toggleStatus(it) },
                onToggleCapability = { viewModel.toggleCapability(it) },
                onSelectSizeBucket = { viewModel.setSizeBucket(it) },
                onSelectSort = { viewModel.setSort(it) },
                onClearFilters = { viewModel.clearFilters() },
            )

            LazyColumn(
                state = listState,
                modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                items(listItems, key = { it.key }) { item ->
                    when (item) {
                        is ModelsListItem.Intro -> IntroCard(kind = kind)
                        is ModelsListItem.Header -> Text(
                            text = categoryDisplayLabel(kind, item.category),
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(top = 8.dp),
                        )
                        is ModelsListItem.EntryGroup -> {
                            val groupKey = item.group.first().groupKey
                            val entryKind = item.group.first().kind
                            CatalogEntryGroupCard(
                                group = item.group,
                                expanded = groupKey in expandedGroupKeys,
                                onToggleExpanded = {
                                    expandedGroupKeys = if (groupKey in expandedGroupKeys) {
                                        expandedGroupKeys - groupKey
                                    } else {
                                        expandedGroupKeys + groupKey
                                    }
                                },
                                isLoadingKind = when (entryKind) {
                                    ModelsSection.TEXT -> isLoadingLlm
                                    ModelsSection.SPEECH -> isLoadingAudio
                                    ModelsSection.IMAGE -> isLoadingSd
                                },
                                actions = cardActions,
                            )
                        }
                        is ModelsListItem.EmptyOnDevice -> Column(
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Text(
                                text = stringResource(R.string.models_empty_on_device),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Button(onClick = { viewModel.selectSegment(ModelsSegment.DISCOVER) }) {
                                Text(stringResource(R.string.models_browse_models))
                            }
                        }
                        is ModelsListItem.EmptyFiltered -> Column(
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Text(
                                text = stringResource(R.string.models_no_results),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Button(onClick = { viewModel.clearFilters() }) {
                                Text(stringResource(R.string.models_clear_filters))
                            }
                        }
                        is ModelsListItem.Footer -> Text(
                            text = stringResource(R.string.models_footer),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
    }

    confirmDeleteEntry?.let { entry ->
        AlertDialog(
            onDismissRequest = { confirmDeleteEntry = null },
            title = {
                Text(
                    stringResource(
                        when (entry.kind) {
                            ModelsSection.TEXT -> R.string.models_delete_title
                            ModelsSection.SPEECH -> R.string.models_delete_speech_title
                            ModelsSection.IMAGE -> R.string.models_delete_image_title
                        },
                    ),
                )
            },
            text = {
                Text(stringResource(R.string.models_delete_body, entry.title, formatBytes(entry.sizeBytes)))
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        viewModel.entryDelete(entry)
                        confirmDeleteEntry = null
                    },
                ) { Text(stringResource(R.string.common_delete)) }
            },
            dismissButton = {
                TextButton(onClick = { confirmDeleteEntry = null }) {
                    Text(stringResource(R.string.common_cancel))
                }
            },
        )
    }
}

@Composable
private fun IntroCard(kind: ModelsSection) {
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
                Text(
                    stringResource(R.string.models_intro_title),
                    style = MaterialTheme.typography.titleMedium,
                )
            }
            Spacer(Modifier.height(8.dp))
            Text(
                text = stringResource(
                    when (kind) {
                        ModelsSection.TEXT -> R.string.models_intro_body
                        ModelsSection.SPEECH -> R.string.models_speech_download_body
                        ModelsSection.IMAGE -> R.string.models_image_download_body
                    },
                ),
                style = MaterialTheme.typography.bodyMedium,
            )
            if (kind == ModelsSection.TEXT) {
                Spacer(Modifier.height(8.dp))
                Text(
                    text = stringResource(R.string.models_empty_downloaded_hint),
                    style = MaterialTheme.typography.bodySmall,
                )
            }
        }
    }
}
