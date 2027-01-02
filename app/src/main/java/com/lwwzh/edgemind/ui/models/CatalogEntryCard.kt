package com.lwwzh.edgemind.ui.models

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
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
import com.lwwzh.edgemind.R
import com.lwwzh.edgemind.core.models.DownloadState
import com.lwwzh.edgemind.ui.ModelsSection
import com.lwwzh.edgemind.ui.formatBytes

/** Actions a card can trigger, routed by the screen to the ViewModel entry helpers. */
class CatalogEntryActions(
    val onDownload: (CatalogEntryUi) -> Unit,
    val onCancel: (CatalogEntryUi, Boolean) -> Unit,
    val onDownloadProjector: (CatalogEntryUi) -> Unit,
    val onToggleLoad: (CatalogEntryUi) -> Unit,
    val onDelete: (CatalogEntryUi) -> Unit,
)

/**
 * One model, possibly with several quant variants ([group] shares an explicit
 * group key). Collapsed shows only what is needed to compare and choose
 * (title, family/task, size, quant/params, capability + status chips, one
 * primary action); tapping Details expands the full specification, package
 * breakdown and — for multimodal LLMs — the vision-projector section.
 */
@Composable
fun CatalogEntryGroupCard(
    group: List<CatalogEntryUi>,
    expanded: Boolean,
    onToggleExpanded: () -> Unit,
    isLoadingKind: Boolean,
    actions: CatalogEntryActions,
    modifier: Modifier = Modifier,
) {
    val defaultEntry = remember(group.map { it.key }) {
        // On device prefer the most recently used downloaded variant; in
        // Discover the first in curated catalog order.
        group.filter { it.isDownloaded }.maxByOrNull { it.lastModified } ?: group.first()
    }
    var selectedKey by remember(group.first().groupKey) { mutableStateOf(defaultEntry.key) }
    val entry = group.firstOrNull { it.key == selectedKey } ?: defaultEntry
    val projector = entry.projector

    Card(modifier = modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = entry.title,
                        style = MaterialTheme.typography.titleSmall,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    val subtitleParts = listOfNotNull(
                        entry.category.ifBlank { null },
                        formatBytes(entry.sizeBytes),
                    )
                    Text(
                        text = subtitleParts.joinToString(" · "),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    entry.paramsLabel?.let { params ->
                        Text(
                            text = params,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                when {
                    entry.isLoaded -> AssistChip(
                        onClick = {},
                        label = { Text(stringResource(R.string.common_loaded)) },
                        leadingIcon = {
                            Icon(Icons.Filled.CheckCircle, contentDescription = null, modifier = Modifier.size(16.dp))
                        },
                    )
                    entry.status() == CatalogEntryStatus.DOWNLOADING -> AssistChip(
                        onClick = {},
                        label = { Text(stringResource(R.string.models_status_downloading)) },
                    )
                    entry.status() == CatalogEntryStatus.FAILED -> AssistChip(
                        onClick = {},
                        label = { Text(stringResource(R.string.models_status_failed)) },
                    )
                    entry.isDownloaded -> AssistChip(
                        onClick = {},
                        label = { Text(stringResource(R.string.models_on_device_chip)) },
                        leadingIcon = {
                            Icon(Icons.Filled.CheckCircle, contentDescription = null, modifier = Modifier.size(16.dp))
                        },
                    )
                }
            }

            if (entry.capabilities.isNotEmpty()) {
                Spacer(Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    entry.capabilities.forEach { capability ->
                        AssistChip(
                            onClick = {},
                            label = {
                                Text(
                                    stringResource(
                                        when (capability) {
                                            EntryCapability.VISION_PROJECTOR -> R.string.models_capability_vision
                                            EntryCapability.ASR -> R.string.models_capability_asr
                                            EntryCapability.TTS -> R.string.models_capability_tts
                                        },
                                    ),
                                )
                            },
                        )
                    }
                }
            }

            if (projector != null && !projector.downloaded) {
                Spacer(Modifier.height(6.dp))
                Text(
                    text = stringResource(
                        R.string.models_size_with_projector,
                        formatBytes(entry.sizeBytes),
                        formatBytes(projector.sizeBytes),
                        formatBytes(entry.combinedSizeBytes),
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            if (entry.isLoaded) {
                entry.loadedInfoText?.let { info ->
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = info,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                val loadedNoteRes = when (entry.kind) {
                    ModelsSection.SPEECH -> R.string.models_audio_loaded_note
                    ModelsSection.IMAGE -> R.string.models_sd_loaded_note
                    ModelsSection.TEXT -> null
                }
                loadedNoteRes?.let { res ->
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = stringResource(res),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            if (group.size > 1) {
                Spacer(Modifier.height(10.dp))
                Text(
                    text = stringResource(R.string.models_variant_label),
                    style = MaterialTheme.typography.labelLarge,
                )
                group.forEach { variant ->
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .selectable(selected = variant.key == entry.key) { selectedKey = variant.key }
                            .padding(vertical = 4.dp),
                    ) {
                        RadioButton(
                            selected = variant.key == entry.key,
                            onClick = { selectedKey = variant.key },
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(variant.variantLabel, style = MaterialTheme.typography.bodyMedium)
                            Text(
                                text = formatBytes(variant.sizeBytes),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        if (variant.isDownloaded) {
                            Icon(
                                Icons.Filled.CheckCircle,
                                contentDescription = stringResource(R.string.models_on_device_chip),
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }
                }
            }

            // Live download state (progress/retry) for the main file; Idle falls through to the primary action.
            DownloadStatusUi(
                state = entry.downloadState,
                retryLabel = stringResource(R.string.models_retry_download),
                cancelContentDescription = stringResource(R.string.models_cancel_download_for_cd, entry.title),
                onRetry = { actions.onDownload(entry) },
                onCancel = { actions.onCancel(entry, false) },
            )

            Spacer(Modifier.height(10.dp))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                // One primary action, by home/status.
                when {
                    entry.isDownloaded && entry.hasLocal -> {
                        if (entry.isLoaded) {
                            OutlinedButton(onClick = { actions.onToggleLoad(entry) }) {
                                Text(stringResource(R.string.common_unload))
                            }
                        } else {
                            Button(
                                onClick = { actions.onToggleLoad(entry) },
                                enabled = !isLoadingKind,
                            ) {
                                Text(
                                    if (isLoadingKind) stringResource(R.string.common_loading)
                                    else stringResource(R.string.common_load),
                                )
                            }
                        }
                    }
                    !entry.isDownloaded && entry.downloadState == DownloadState.Idle -> {
                        OutlinedButton(onClick = { actions.onDownload(entry) }) {
                            Icon(Icons.Filled.CloudDownload, contentDescription = null)
                            Spacer(Modifier.size(8.dp))
                            Text(stringResource(R.string.common_download))
                        }
                    }
                }
                Spacer(Modifier.weight(1f))
                TextButton(onClick = onToggleExpanded) {
                    Icon(
                        if (expanded) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                        contentDescription = stringResource(
                            if (expanded) R.string.models_collapse_cd else R.string.models_expand_cd,
                            entry.title,
                        ),
                    )
                    Text(
                        if (expanded) stringResource(R.string.models_details_hide)
                        else stringResource(R.string.models_details_show),
                    )
                }
                // Delete only for complete locals — never for a package still downloading into its directory.
                if (entry.hasLocal && entry.isDownloaded) {
                    IconButton(onClick = { actions.onDelete(entry) }) {
                        Icon(
                            Icons.Filled.Delete,
                            contentDescription = stringResource(
                                when (entry.kind) {
                                    ModelsSection.TEXT -> R.string.models_delete_model_cd
                                    ModelsSection.SPEECH -> R.string.models_delete_speech_model_cd
                                    ModelsSection.IMAGE -> R.string.models_delete_image_model_cd
                                },
                            ),
                        )
                    }
                }
            }

            if (expanded) {
                ExpandedDetails(entry = entry, actions = actions)
            }
        }
    }
}

@Composable
private fun ExpandedDetails(entry: CatalogEntryUi, actions: CatalogEntryActions) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        HorizontalDivider()
        if (entry.descriptionRes != 0) {
            Text(stringResource(entry.descriptionRes), style = MaterialTheme.typography.bodyMedium)
        }
        entry.quantLabel?.let { quant ->
            Text(
                text = stringResource(R.string.models_variant_label) + ": " + quant,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (entry.files.isNotEmpty()) {
            Text(
                stringResource(R.string.models_files_header),
                style = MaterialTheme.typography.titleSmall,
            )
            entry.files.forEach { file ->
                Row(modifier = Modifier.fillMaxWidth()) {
                    Text(
                        text = file.name,
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.weight(1f),
                    )
                    Text(
                        text = formatBytes(file.sizeBytes),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
        entry.license?.let { license ->
            Text(
                text = stringResource(R.string.models_license, license),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        entry.publisher?.let { publisher ->
            Text(
                text = stringResource(R.string.models_source_label, publisher),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        entry.sdDefaults?.let { defaults ->
            Text(
                text = stringResource(
                    R.string.models_recommended_defaults,
                    pluralStringResource(R.plurals.create_steps, defaults.steps, defaults.steps),
                    defaults.cfg,
                    defaults.sampler,
                ),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        val projector = entry.projector
        if (projector != null) {
            Spacer(Modifier.height(6.dp))
            HorizontalDivider()
            Text(
                stringResource(R.string.models_projector_section_title),
                style = MaterialTheme.typography.titleSmall,
            )
            Text(
                stringResource(R.string.models_projector_body),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                text = stringResource(
                    R.string.models_size_with_projector,
                    formatBytes(entry.sizeBytes),
                    formatBytes(projector.sizeBytes),
                    formatBytes(entry.combinedSizeBytes),
                ),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (projector.downloaded) {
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
            } else {
                DownloadStatusUi(
                    state = projector.state,
                    retryLabel = stringResource(R.string.models_retry_projector_download),
                    cancelContentDescription = stringResource(
                        R.string.models_cancel_projector_for_cd,
                        entry.title,
                    ),
                    onRetry = { actions.onDownloadProjector(entry) },
                    onCancel = { actions.onCancel(entry, true) },
                )
                if (projector.state == DownloadState.Idle) {
                    OutlinedButton(onClick = { actions.onDownloadProjector(entry) }) {
                        Icon(Icons.Filled.CloudDownload, contentDescription = null)
                        Spacer(Modifier.size(8.dp))
                        Text(
                            stringResource(
                                R.string.models_projector_download_button,
                                formatBytes(projector.sizeBytes),
                            ),
                        )
                    }
                }
            }
        }
    }
}
