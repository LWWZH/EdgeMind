package com.lwwzh.edgemind.ui.models

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AssistChip
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.lwwzh.edgemind.R
import com.lwwzh.edgemind.ui.ModelsSection

@StringRes
private fun kindLabelRes(kind: ModelsSection): Int = when (kind) {
    ModelsSection.TEXT -> R.string.models_kind_text
    ModelsSection.SPEECH -> R.string.models_kind_speech
    ModelsSection.IMAGE -> R.string.models_kind_image
}

@StringRes
private fun capabilityLabelRes(capability: EntryCapability): Int = when (capability) {
    EntryCapability.VISION_PROJECTOR -> R.string.models_capability_vision
    EntryCapability.ASR -> R.string.models_capability_asr
    EntryCapability.TTS -> R.string.models_capability_tts
}

@StringRes
private fun statusLabelRes(status: CatalogEntryStatus): Int = when (status) {
    CatalogEntryStatus.NOT_DOWNLOADED -> R.string.models_status_not_downloaded
    CatalogEntryStatus.ON_DEVICE -> R.string.models_status_on_device
    CatalogEntryStatus.DOWNLOADING -> R.string.models_status_downloading
    CatalogEntryStatus.FAILED -> R.string.models_status_failed
}

@StringRes
private fun sizeLabelRes(bucket: ModelsSizeBucket): Int = when (bucket) {
    ModelsSizeBucket.ALL -> R.string.models_size_all
    ModelsSizeBucket.UNDER_1_GIB -> R.string.models_size_under_1gb
    ModelsSizeBucket.ONE_TO_3_GIB -> R.string.models_size_1_to_3gb
    ModelsSizeBucket.OVER_3_GIB -> R.string.models_size_over_3gb
}

@StringRes
private fun sortLabelRes(sort: ModelsSort): Int = when (sort) {
    ModelsSort.RECOMMENDED -> R.string.models_sort_recommended
    ModelsSort.SMALLEST -> R.string.models_sort_smallest
    ModelsSort.LARGEST -> R.string.models_sort_largest
    ModelsSort.NAME_AZ -> R.string.models_sort_name
}

/** Display label for a family/task category value (audio tasks use their localized headers). */
@Composable
fun categoryDisplayLabel(kind: ModelsSection, category: String): String = when {
    kind == ModelsSection.SPEECH && category == "ASR" ->
        stringResource(R.string.models_task_asr_header)
    kind == ModelsSection.SPEECH && category == "TTS" ->
        stringResource(R.string.models_task_tts_header)
    else -> category
}

/**
 * Pinned search + kind/segment segmented controls + filter chips + sort +
 * result count. Lives in the screen's non-scrolling column under the top
 * bar, so it adds no window insets (the root scaffold owns those).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ModelsFilterControls(
    kind: ModelsSection,
    segment: ModelsSegment,
    filter: ModelsFilterState,
    categories: List<String>,
    shownCount: Int,
    totalCount: Int,
    onSelectKind: (ModelsSection) -> Unit,
    onSelectSegment: (ModelsSegment) -> Unit,
    onQueryChange: (String) -> Unit,
    onToggleCategory: (String) -> Unit,
    onToggleStatus: (CatalogEntryStatus) -> Unit,
    onToggleCapability: (EntryCapability) -> Unit,
    onSelectSizeBucket: (ModelsSizeBucket) -> Unit,
    onSelectSort: (ModelsSort) -> Unit,
    onClearFilters: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        OutlinedTextField(
            value = filter.query,
            onValueChange = onQueryChange,
            singleLine = true,
            placeholder = { Text(stringResource(R.string.models_search_hint)) },
            leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
            trailingIcon = {
                if (filter.query.isNotEmpty()) {
                    IconButton(onClick = { onQueryChange("") }) {
                        Icon(
                            Icons.Filled.Close,
                            contentDescription = stringResource(R.string.models_clear_filters),
                        )
                    }
                }
            },
            modifier = Modifier.fillMaxWidth(),
        )

        SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
            ModelsSection.entries.forEachIndexed { index, option ->
                SegmentedButton(
                    selected = kind == option,
                    onClick = { onSelectKind(option) },
                    shape = SegmentedButtonDefaults.itemShape(index, ModelsSection.entries.size),
                ) {
                    Text(stringResource(kindLabelRes(option)))
                }
            }
        }

        SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
            ModelsSegment.entries.forEachIndexed { index, option ->
                SegmentedButton(
                    selected = segment == option,
                    onClick = { onSelectSegment(option) },
                    shape = SegmentedButtonDefaults.itemShape(index, ModelsSegment.entries.size),
                ) {
                    Text(
                        stringResource(
                            if (option == ModelsSegment.ON_DEVICE) R.string.models_segment_on_device
                            else R.string.models_segment_discover,
                        ),
                    )
                }
            }
        }

        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            item(key = "sort") {
                var sortMenuExpanded by remember { mutableStateOf(false) }
                Box {
                    AssistChip(
                        onClick = { sortMenuExpanded = true },
                        label = {
                            Text(
                                stringResource(R.string.models_sort_label) + ": " +
                                    stringResource(sortLabelRes(filter.sort)),
                            )
                        },
                        trailingIcon = {
                            Icon(Icons.Filled.ArrowDropDown, contentDescription = null)
                        },
                    )
                    DropdownMenu(
                        expanded = sortMenuExpanded,
                        onDismissRequest = { sortMenuExpanded = false },
                    ) {
                        ModelsSort.entries.forEach { sort ->
                            DropdownMenuItem(
                                text = { Text(stringResource(sortLabelRes(sort))) },
                                onClick = {
                                    onSelectSort(sort)
                                    sortMenuExpanded = false
                                },
                            )
                        }
                    }
                }
            }
            items(categories, key = { "category-$it" }) { category ->
                FilterChip(
                    selected = category in filter.categories,
                    onClick = { onToggleCategory(category) },
                    label = { Text(categoryDisplayLabel(kind, category)) },
                )
            }
            items(CatalogEntryStatus.entries, key = { "status-$it" }) { status ->
                FilterChip(
                    selected = status in filter.statuses,
                    onClick = { onToggleStatus(status) },
                    label = { Text(stringResource(statusLabelRes(status))) },
                )
            }
            items(EntryCapability.entries, key = { "capability-$it" }) { capability ->
                FilterChip(
                    selected = capability in filter.capabilities,
                    onClick = { onToggleCapability(capability) },
                    label = { Text(stringResource(capabilityLabelRes(capability))) },
                )
            }
            // Size is single-select: "All sizes" chip plus the three buckets.
            items(ModelsSizeBucket.entries, key = { "size-$it" }) { bucket ->
                FilterChip(
                    selected = filter.sizeBucket == bucket,
                    onClick = { onSelectSizeBucket(bucket) },
                    label = { Text(stringResource(sizeLabelRes(bucket))) },
                )
            }
        }

        Column {
            Text(
                text = pluralStringResource(R.plurals.models_result_count, shownCount, shownCount, totalCount),
            )
            if (filter.hasActiveFilters) {
                TextButton(onClick = onClearFilters) {
                    Text(stringResource(R.string.models_clear_filters))
                }
            }
        }
    }
}
