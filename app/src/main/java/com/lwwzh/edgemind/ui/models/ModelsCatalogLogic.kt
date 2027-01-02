package com.lwwzh.edgemind.ui.models

import com.lwwzh.edgemind.ui.ModelsSection
import java.util.Locale

/** Current search/filter/sort selection on the Models screen (session-only, not persisted). */
data class ModelsFilterState(
    val query: String = "",
    /** Family/task axis values (`category`): LLM/SD family names, audio `ASR`/`TTS`. */
    val categories: Set<String> = emptySet(),
    val statuses: Set<CatalogEntryStatus> = emptySet(),
    /** Entry must carry *all* selected capabilities. */
    val capabilities: Set<EntryCapability> = emptySet(),
    val sizeBucket: ModelsSizeBucket = ModelsSizeBucket.ALL,
    val sort: ModelsSort = ModelsSort.RECOMMENDED,
) {
    val hasActiveFilters: Boolean
        get() = query.isNotBlank() || categories.isNotEmpty() || statuses.isNotEmpty() ||
            capabilities.isNotEmpty() || sizeBucket != ModelsSizeBucket.ALL
}

/** Filtered, sorted, grouped entries plus counts for the “X of Y” label. */
data class ModelsVisibleResult(
    val groups: List<List<CatalogEntryUi>>,
    val shownCount: Int,
    /** Entries in this kind+segment before query/filters were applied. */
    val totalCount: Int,
)

private const val GIB: Long = 1L shl 30

fun ModelsSizeBucket.contains(sizeBytes: Long): Boolean = when (this) {
    ModelsSizeBucket.ALL -> true
    ModelsSizeBucket.UNDER_1_GIB -> sizeBytes < GIB
    ModelsSizeBucket.ONE_TO_3_GIB -> sizeBytes >= GIB && sizeBytes < 3 * GIB
    ModelsSizeBucket.OVER_3_GIB -> sizeBytes >= 3 * GIB
}

/**
 * Pure search/filter/sort/group over [entries]. All filter axes combine
 * (AND). Recommended order is the curated catalog order in Discover and
 * most-recently-used (`lastModified` descending, as the repository already
 * returns locals) in On device; ties break on lower-cased title.
 */
fun visibleModels(
    entries: List<CatalogEntryUi>,
    kind: ModelsSection,
    segment: ModelsSegment,
    filter: ModelsFilterState,
): ModelsVisibleResult {
    val inKindSegment = entries.filter { it.kind == kind && it.homeSegment == segment }
    val query = filter.query.trim().lowercase(Locale.ROOT)
    val filtered = inKindSegment.filter { entry ->
        (query.isEmpty() || entry.searchText.lowercase(Locale.ROOT).contains(query)) &&
            (filter.categories.isEmpty() || entry.category in filter.categories) &&
            (filter.statuses.isEmpty() || entry.status() in filter.statuses) &&
            entry.capabilities.containsAll(filter.capabilities) &&
            filter.sizeBucket.contains(entry.sizeBytes)
    }
    val sorted = when (filter.sort) {
        ModelsSort.RECOMMENDED ->
            if (segment == ModelsSegment.ON_DEVICE) {
                filtered.sortedWith(
                    compareByDescending<CatalogEntryUi> { it.lastModified }
                        .thenBy { it.title.lowercase(Locale.ROOT) },
                )
            } else {
                filtered.sortedWith(
                    compareBy<CatalogEntryUi> { it.catalogOrder }
                        .thenBy { it.title.lowercase(Locale.ROOT) },
                )
            }
        ModelsSort.SMALLEST -> filtered.sortedWith(
            compareBy<CatalogEntryUi> { it.sizeBytes }.thenBy { it.title.lowercase(Locale.ROOT) },
        )
        ModelsSort.LARGEST -> filtered.sortedWith(
            compareByDescending<CatalogEntryUi> { it.sizeBytes }
                .thenBy { it.title.lowercase(Locale.ROOT) },
        )
        ModelsSort.NAME_AZ -> filtered.sortedBy { it.title.lowercase(Locale.ROOT) }
    }
    return ModelsVisibleResult(
        groups = groupCatalogEntries(sorted),
        shownCount = sorted.size,
        totalCount = inKindSegment.size,
    )
}

/**
 * Groups variants of one model (shared explicit [CatalogEntryUi.groupKey])
 * into one card, wherever they fall in the sorted input. Group order is
 * first-appearance in that input.
 */
fun groupCatalogEntries(entries: List<CatalogEntryUi>): List<List<CatalogEntryUi>> =
    entries.groupBy { it.groupKey }.values.map { it.toList() }

/** Segment a studio CTA should land on for [kind]: On device when anything of that kind is local, else Discover. */
fun segmentForKind(entries: List<CatalogEntryUi>, kind: ModelsSection): ModelsSegment =
    if (entries.any { it.kind == kind && it.homeSegment == ModelsSegment.ON_DEVICE }) {
        ModelsSegment.ON_DEVICE
    } else {
        ModelsSegment.DISCOVER
    }

/** Distinct non-blank family/task values available as filter chips for [kind]. */
fun availableCategories(entries: List<CatalogEntryUi>, kind: ModelsSection): List<String> =
    entries.filter { it.kind == kind }.map { it.category }.filter { it.isNotBlank() }.distinct().sorted()
