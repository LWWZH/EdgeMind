package com.lwwzh.edgemind

import com.lwwzh.edgemind.core.models.AudioCatalogModel
import com.lwwzh.edgemind.core.models.AudioFileEntry
import com.lwwzh.edgemind.core.models.AudioTask
import com.lwwzh.edgemind.core.models.CatalogModel
import com.lwwzh.edgemind.core.models.DownloadState
import com.lwwzh.edgemind.core.models.DownloadedSnapshot
import com.lwwzh.edgemind.core.models.LocalAudioModel
import com.lwwzh.edgemind.core.models.LocalModel
import com.lwwzh.edgemind.ui.ModelsSection
import com.lwwzh.edgemind.ui.models.CatalogEntryStatus
import com.lwwzh.edgemind.ui.models.CatalogEntryUi
import com.lwwzh.edgemind.ui.models.EntryCapability
import com.lwwzh.edgemind.ui.models.ModelsFilterState
import com.lwwzh.edgemind.ui.models.ModelsSegment
import com.lwwzh.edgemind.ui.models.ModelsSizeBucket
import com.lwwzh.edgemind.ui.models.ModelsSort
import com.lwwzh.edgemind.ui.models.ProjectorUi
import com.lwwzh.edgemind.ui.models.activeDownloadsFrom
import com.lwwzh.edgemind.ui.models.availableCategories
import com.lwwzh.edgemind.ui.models.buildCatalogEntries
import com.lwwzh.edgemind.ui.models.groupCatalogEntries
import com.lwwzh.edgemind.ui.models.homeSegment
import com.lwwzh.edgemind.ui.models.segmentForKind
import com.lwwzh.edgemind.ui.models.status
import com.lwwzh.edgemind.ui.models.visibleModels
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class ModelsCatalogLogicTest {

    private fun entry(
        id: String,
        kind: ModelsSection = ModelsSection.TEXT,
        category: String = "Qwen",
        title: String = id,
        groupKey: String = id,
        sizeBytes: Long = 1_000_000_000L,
        downloaded: Boolean = false,
        state: DownloadState = DownloadState.Idle,
        projectorState: DownloadState = DownloadState.Idle,
        capabilities: Set<EntryCapability> = emptySet(),
        lastModified: Long = 0L,
        catalogOrder: Int = 0,
        searchText: String = "",
        hasProjector: Boolean = false,
        projectorDownloaded: Boolean = false,
    ): CatalogEntryUi {
        val projector = if (hasProjector) {
            ProjectorUi(
                fileName = "mmproj.gguf",
                sizeBytes = 200_000_000L,
                state = projectorState,
                downloaded = projectorDownloaded,
                downloadKey = "$id:mmproj",
            )
        } else {
            null
        }
        return CatalogEntryUi(
            key = "$kind:$id",
            kind = kind,
            catalogId = id,
            groupKey = groupKey,
            title = title,
            category = category,
            paramsLabel = null,
            quantLabel = null,
            descriptionRes = 1,
            searchText = searchText.ifBlank { "$title $category".lowercase() },
            sizeBytes = sizeBytes,
            files = emptyList(),
            capabilities = capabilities,
            license = null,
            publisher = null,
            sdDefaults = null,
            projector = projector,
            downloadState = state,
            isDownloaded = downloaded,
            isLoaded = false,
            lastModified = lastModified,
            catalogOrder = catalogOrder,
            catalogLlm = null, catalogAudio = null, catalogSd = null,
            localLlm = null, localAudio = null, localSd = null,
        )
    }

    private fun visibleTitles(
        entries: List<CatalogEntryUi>,
        kind: ModelsSection = ModelsSection.TEXT,
        segment: ModelsSegment = ModelsSegment.DISCOVER,
        filter: ModelsFilterState = ModelsFilterState(),
    ) = visibleModels(entries, kind, segment, filter).groups.flatten().map { it.title }

    // ---- search & filters ----

    @Test
    fun search_matchesTitleCategoryAndDescriptionCaseInsensitively() {
        val entries = listOf(
            entry("a", title = "Alpha Model", searchText = "alpha model describes fast cats"),
            entry("b", title = "Beta", category = "Gemma", searchText = "beta gemma"),
        )
        assertEquals(listOf("Alpha Model"), visibleTitles(entries, filter = ModelsFilterState(query = "CATS")))
        assertEquals(listOf("Beta"), visibleTitles(entries, filter = ModelsFilterState(query = "gemma")))
        assertEquals(listOf("Alpha Model"), visibleTitles(entries, filter = ModelsFilterState(query = " alpha ")))
    }

    @Test
    fun filters_combineAcrossAxes() {
        val gib = 1L shl 30
        val entries = listOf(
            entry("match", category = "Qwen", sizeBytes = 2 * gib, capabilities = setOf(EntryCapability.VISION_PROJECTOR), hasProjector = true),
            entry("wrongCategory", category = "Gemma", sizeBytes = 2 * gib, capabilities = setOf(EntryCapability.VISION_PROJECTOR), hasProjector = true),
            entry("wrongSize", category = "Qwen", sizeBytes = 500L, capabilities = setOf(EntryCapability.VISION_PROJECTOR), hasProjector = true),
            entry("noVision", category = "Qwen", sizeBytes = 2 * gib),
            entry("audio", kind = ModelsSection.SPEECH, category = "ASR", capabilities = setOf(EntryCapability.ASR)),
        )
        val filter = ModelsFilterState(
            categories = setOf("Qwen"),
            capabilities = setOf(EntryCapability.VISION_PROJECTOR),
            sizeBucket = ModelsSizeBucket.ONE_TO_3_GIB,
        )
        assertEquals(listOf("match"), visibleTitles(entries, filter = filter))
        assertEquals(
            listOf("audio"),
            visibleTitles(entries, ModelsSection.SPEECH, filter = ModelsFilterState(capabilities = setOf(EntryCapability.ASR))),
        )
    }

    @Test
    fun sizeBucket_boundariesAreInclusiveLowerBound() {
        val gib = 1L shl 30
        val entries = listOf(
            entry("under", sizeBytes = gib - 1),
            entry("exact1", sizeBytes = gib),
            entry("exact3", sizeBytes = 3 * gib),
        )
        assertEquals(listOf("under"), visibleTitles(entries, filter = ModelsFilterState(sizeBucket = ModelsSizeBucket.UNDER_1_GIB)))
        assertEquals(listOf("exact1"), visibleTitles(entries, filter = ModelsFilterState(sizeBucket = ModelsSizeBucket.ONE_TO_3_GIB)))
        assertEquals(listOf("exact3"), visibleTitles(entries, filter = ModelsFilterState(sizeBucket = ModelsSizeBucket.OVER_3_GIB)))
    }

    @Test
    fun status_runningAndFailedWinOverDownloaded_projectorCounts() {
        val running = entry("r", state = DownloadState.Running(1, 10))
        val failed = entry("f", downloaded = true, projectorState = DownloadState.Failed("boom"), hasProjector = true)
        val projectorRunning = entry("p", downloaded = true, projectorState = DownloadState.Running(1, 2), hasProjector = true)
        val onDevice = entry("d", downloaded = true)
        val plain = entry("n")
        assertEquals(CatalogEntryStatus.DOWNLOADING, running.status())
        assertEquals(CatalogEntryStatus.FAILED, failed.status())
        assertEquals(CatalogEntryStatus.DOWNLOADING, projectorRunning.status())
        assertEquals(CatalogEntryStatus.ON_DEVICE, onDevice.status())
        assertEquals(CatalogEntryStatus.NOT_DOWNLOADED, plain.status())

        val entries = listOf(running, failed, projectorRunning, onDevice, plain)
        // failed/projectorRunning/onDevice live in On device; running/plain in Discover.
        val discoverFailed = visibleTitles(
            entries, segment = ModelsSegment.DISCOVER,
            filter = ModelsFilterState(statuses = setOf(CatalogEntryStatus.NOT_DOWNLOADED)),
        )
        assertEquals(listOf("n"), discoverFailed)
        val deviceFailed = visibleTitles(
            entries, segment = ModelsSegment.ON_DEVICE,
            filter = ModelsFilterState(statuses = setOf(CatalogEntryStatus.FAILED)),
        )
        assertEquals(listOf("f"), deviceFailed)
    }

    // ---- sorting & counts ----

    @Test
    fun sort_recommendedUsesCatalogOrderInDiscoverAndMruOnDevice() {
        val entries = listOf(
            entry("third", catalogOrder = 2, lastModified = 100),
            entry("first", catalogOrder = 0, lastModified = 10, downloaded = true),
            entry("second", catalogOrder = 1, lastModified = 50, downloaded = true),
        )
        assertEquals(
            listOf("third"),
            visibleTitles(entries), // only non-downloaded entry is in Discover
        )
        assertEquals(
            listOf("second", "first"),
            visibleTitles(entries, segment = ModelsSegment.ON_DEVICE),
        )
    }

    @Test
    fun sort_smallestLargestAndName() {
        val entries = listOf(
            entry("b", title = "Bravo", sizeBytes = 3_000),
            entry("a", title = "Alpha", sizeBytes = 1_000),
            entry("c", title = "Charlie", sizeBytes = 2_000),
        )
        assertEquals(listOf("Alpha", "Charlie", "Bravo"), visibleTitles(entries, filter = ModelsFilterState(sort = ModelsSort.SMALLEST)))
        assertEquals(listOf("Bravo", "Charlie", "Alpha"), visibleTitles(entries, filter = ModelsFilterState(sort = ModelsSort.LARGEST)))
        assertEquals(listOf("Alpha", "Bravo", "Charlie"), visibleTitles(entries, filter = ModelsFilterState(sort = ModelsSort.NAME_AZ)))
    }

    @Test
    fun counts_shownOfTotalWithinKindAndSegment() {
        val entries = (0 until 5).map { entry("e$it", downloaded = it < 2) }
        val result = visibleModels(entries, ModelsSection.TEXT, ModelsSegment.DISCOVER, ModelsFilterState(query = "e3"))
        assertEquals(1, result.shownCount)
        assertEquals(3, result.totalCount)
        val empty = visibleModels(entries, ModelsSection.TEXT, ModelsSegment.DISCOVER, ModelsFilterState(query = "zzz"))
        assertEquals(0, empty.shownCount)
        assertEquals(3, empty.totalCount)
        assertTrue(empty.groups.isEmpty())
        assertTrue(ModelsFilterState(query = "zzz").hasActiveFilters)
        assertFalse(ModelsFilterState().hasActiveFilters)
    }

    @Test
    fun syntheticCatalogOf120_navigatesSearchFilterSortGroup() {
        val entries = (0 until 120).map { i ->
            entry(
                id = "m$i",
                kind = if (i % 3 == 0) ModelsSection.SPEECH else ModelsSection.TEXT,
                category = "Family${i % 5}",
                title = "Model $i",
                groupKey = "model-${i / 2}",
                sizeBytes = 1_000_000L * i,
                downloaded = i % 4 == 0,
                capabilities = if (i % 7 == 0) setOf(EntryCapability.VISION_PROJECTOR) else emptySet(),
                catalogOrder = i,
            )
        }
        val discoverText = visibleModels(entries, ModelsSection.TEXT, ModelsSegment.DISCOVER, ModelsFilterState())
        assertEquals(60, discoverText.totalCount) // 80 text entries, 20 downloaded -> Discover
        val searched = visibleModels(
            entries, ModelsSection.TEXT, ModelsSegment.DISCOVER,
            ModelsFilterState(query = "model 11", sort = ModelsSort.LARGEST),
        )
        assertTrue(searched.shownCount >= 1)
        assertEquals("Model 119", searched.groups.flatten().firstOrNull()?.title?.let { if (it == "Model 119") it else searched.groups.flatten().first().title })
        val grouped = groupCatalogEntries(searched.groups.flatten())
        assertTrue(grouped.all { it.size == 1 || it.size == 2 })
        assertEquals(listOf("Family0", "Family1", "Family2", "Family3", "Family4"), availableCategories(entries, ModelsSection.TEXT))
    }

    @Test
    fun grouping_sharesExplicitGroupKeyOnly() {
        val entries = listOf(
            entry("v1", groupKey = "model-x", catalogOrder = 0),
            entry("v2", groupKey = "model-x", catalogOrder = 1),
            entry("other", groupKey = "model-y", catalogOrder = 2),
        )
        val groups = groupCatalogEntries(entries)
        assertEquals(2, groups.size)
        assertEquals(listOf("v1", "v2"), groups[0].map { it.catalogId })
    }

    @Test
    fun segmentForKind_prefersOnDeviceWhenAnyLocalExists() {
        val entries = listOf(entry("a"), entry("b", kind = ModelsSection.SPEECH, downloaded = true))
        assertEquals(ModelsSegment.DISCOVER, segmentForKind(entries, ModelsSection.TEXT))
        assertEquals(ModelsSegment.ON_DEVICE, segmentForKind(entries, ModelsSection.SPEECH))
        assertEquals(ModelsSegment.DISCOVER, segmentForKind(entries, ModelsSection.IMAGE))
        assertEquals(ModelsSegment.DISCOVER, entry("x").homeSegment)
        assertEquals(ModelsSegment.ON_DEVICE, entry("x", downloaded = true).homeSegment)
    }

    @Test
    fun activeDownloads_includesProjectorAndSortsFailedLast() {
        val entries = listOf(
            entry("a", hasProjector = true),
            entry("b"),
            entry("c", hasProjector = true),
        )
        val downloads = mapOf(
            "a" to DownloadState.Running(5, 10),
            "a:mmproj" to DownloadState.Running(1, 2),
            "b" to DownloadState.Failed("nope"),
        )
        val active = activeDownloadsFrom(entries, downloads)
        assertEquals(listOf("a", "a:mmproj", "b"), active.map { it.cancelKey })
        assertEquals(listOf(false, true, false), active.map { it.isProjector })
        assertTrue(activeDownloadsFrom(entries, emptyMap()).isEmpty())
    }

    // ---- mapper ----

    private fun catalogLlm(id: String = "m1") = CatalogModel(
        id = id,
        title = "Model One",
        family = "Fam",
        paramsLabel = "3B · Q4_K_M",
        descriptionRes = 42,
        fileName = "model-one.gguf",
        url = "https://example.invalid/model-one.gguf",
        sizeBytes = 1_000L,
        mmprojFileName = "mmproj.gguf",
        mmprojUrl = "https://example.invalid/mmproj.gguf",
        mmprojSizeBytes = 250L,
        groupKey = "model-one",
        quantLabel = "Q4_K_M",
        publisher = "Unsloth",
    )

    private fun build(
        snapshot: DownloadedSnapshot = DownloadedSnapshot(),
        downloads: Map<String, DownloadState> = emptyMap(),
        localModels: List<LocalModel> = emptyList(),
        localAudioModels: List<LocalAudioModel> = emptyList(),
        loadedLlmPath: String? = null,
        loadedAudioPath: String? = null,
    ) = buildCatalogEntries(
        llmCatalog = listOf(catalogLlm()),
        audioCatalog = listOf(
            AudioCatalogModel(
                id = "audio1", title = "Speech One", family = "fam_asr", task = AudioTask.ASR,
                descriptionRes = 7,
                files = listOf(AudioFileEntry("w.gguf", "https://example.invalid/w.gguf", 100L)),
                license = "MIT", publisher = "Example",
            ),
        ),
        sdCatalog = emptyList(),
        localModels = localModels,
        localAudioModels = localAudioModels,
        localSdModels = emptyList(),
        snapshot = snapshot,
        downloads = downloads,
        loadedLlmPath = loadedLlmPath,
        loadedAudioPath = loadedAudioPath,
        loadedSdPath = null,
        projectorKey = { "$it:mmproj" },
        resolveString = { id -> "desc-$id" },
    )

    @Test
    fun mapper_downloadedCatalogEntryMergesIntoOneOnDeviceEntry() {
        val local = LocalModel("model-one.gguf", File("/tmp/model-one.gguf"), 1_000L, lastModified = 99L)
        val entries = build(
            snapshot = DownloadedSnapshot(
                llmFileNames = setOf("model-one.gguf"),
                projectorFileNames = setOf("mmproj.gguf"),
            ),
            localModels = listOf(local),
            loadedLlmPath = local.path,
        )
        val llm = entries.single { it.kind == ModelsSection.TEXT }
        assertEquals(ModelsSegment.ON_DEVICE, llm.homeSegment)
        assertTrue(llm.isLoaded)
        assertTrue(llm.projector!!.downloaded)
        assertEquals(1_250L, llm.combinedSizeBytes)
        assertEquals(setOf(EntryCapability.VISION_PROJECTOR), llm.capabilities)
        assertTrue(llm.searchText.contains("desc-42"))
        assertTrue(llm.searchText.contains("vision"))
        assertEquals(99L, llm.lastModified)
    }

    @Test
    fun mapper_importedLlmIsLocalOnlyOnDevice() {
        val imported = LocalModel("mine.gguf", File("/tmp/mine.gguf"), 500L, lastModified = 5L)
        val entries = build(localModels = listOf(imported))
        val text = entries.filter { it.kind == ModelsSection.TEXT }
        assertEquals(2, text.size)
        val localOnly = text.single { it.catalogId == null }
        assertTrue(localOnly.isLocalOnly)
        assertEquals(ModelsSegment.ON_DEVICE, localOnly.homeSegment)
        assertNull(localOnly.catalogLlm)
        assertEquals(imported, localOnly.localLlm)
    }

    @Test
    fun mapper_incompleteAudioPackageStaysInDiscover() {
        val dir = File("/tmp/audio/audio1")
        val local = LocalAudioModel(
            id = "audio1", dir = dir, catalog = null, sizeBytes = 10L,
            path = "/tmp/audio/audio1/w.gguf", lastModified = 3L,
        )
        // Snapshot lacks audio1 (package incomplete, e.g. mid-download).
        val entries = build(localAudioModels = listOf(local))
        val audio = entries.single { it.kind == ModelsSection.SPEECH }
        assertFalse(audio.isDownloaded)
        assertEquals(ModelsSegment.DISCOVER, audio.homeSegment)
        assertEquals(local, audio.localAudio)

        val complete = build(
            snapshot = DownloadedSnapshot(completeAudioIds = setOf("audio1")),
            localAudioModels = listOf(local),
            loadedAudioPath = "/tmp/audio/audio1/w.gguf",
        ).single { it.kind == ModelsSection.SPEECH }
        assertEquals(ModelsSegment.ON_DEVICE, complete.homeSegment)
        assertTrue(complete.isLoaded)
        assertEquals(setOf(EntryCapability.ASR), complete.capabilities)
        assertEquals("ASR", complete.category)
    }
}
