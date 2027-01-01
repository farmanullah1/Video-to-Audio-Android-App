package com.example.ui.library

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items as gridItems
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.PlaylistPlay
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Text
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.data.AudioEntity
import com.example.data.BookmarkEntity
import com.example.data.PlaylistEntity
import com.example.data.PlaylistWithTracks
import com.example.data.AudioRepository
import com.example.domain.AudioQualityScorer
import com.example.domain.LibraryDefaultSort
import com.example.domain.LibraryDensity
import com.example.domain.LibraryDoubleTapAction
import com.example.domain.LibraryHealthBadgeMath
import com.example.domain.LibraryHealthChecker
import com.example.domain.LibrarySwipeAction
import com.example.domain.LibraryViewMode
import com.example.domain.NearDuplicateDetector
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.border
import com.example.search.SearchScope
import com.example.search.TranscriptSearchEngine
import com.example.search.TranscriptSearchMatch
import com.example.ui.components.Hairline
import com.example.ui.theme.LocalReduceMotion
import com.example.ui.theme.LocalReduceTransparency
import com.example.ui.theme.LocalStudioCustomization
import com.example.ui.theme.Studio
import com.example.ui.theme.StudioType
import com.example.ui.theme.rememberStudioHaptics
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

@Composable
fun LibraryScreen(
    records: List<AudioEntity>,
    currentlyPlayingId: Long?,
    isPlaying: Boolean,
    playbackProgress: Float,
    bottomClearance: Dp,
    onSelectRecord: (AudioEntity) -> Unit,
    onTogglePlay: (AudioEntity) -> Unit,
    onToggleFavorite: (AudioEntity, Boolean) -> Unit,
    onShare: (AudioEntity) -> Unit,
    onExportToMusic: (AudioEntity) -> Unit,
    onDelete: (AudioEntity) -> Unit,
    onBatchFavorite: (Set<Long>, Boolean) -> Unit,
    onBatchExportToMusic: (Set<Long>) -> Unit,
    onBatchDelete: (Set<Long>) -> Unit,
    onNavigateToConvert: () -> Unit,
    selectedRecordId: Long? = null,
    bookmarks: List<BookmarkEntity> = emptyList(),
    onOpenSearchMatch: (AudioEntity, Long?) -> Unit = { rec, _ -> onSelectRecord(rec) },
    playlists: List<PlaylistWithTracks> = emptyList(),
    onCreatePlaylist: (name: String, description: String, initialTrackIds: List<Long>) -> Unit = { _, _, _ -> },
    onRenamePlaylist: (PlaylistEntity, String, String) -> Unit = { _, _, _ -> },
    onDeletePlaylist: (Long) -> Unit = {},
    onAddTracksToPlaylist: (playlistId: Long, trackIds: List<Long>) -> Unit = { _, _ -> },
    onRemoveTrackFromPlaylist: (playlistId: Long, trackId: Long) -> Unit = { _, _ -> },
    onMoveTrackInPlaylist: (playlistId: Long, fromIndex: Int, toIndex: Int) -> Unit = { _, _, _ -> },
    onPlayPlaylist: (PlaylistWithTracks) -> Unit = {},
    onPlayTracks: (List<AudioEntity>, Boolean) -> Unit = { _, _ -> },
    onBatchCleanPodcast: (Set<Long>) -> Unit = {},
    onBatchSplit: (Set<Long>) -> Unit = {},
    onBatchAudiograms: (Set<Long>) -> Unit = {},
    onBatchTranscode: (Set<Long>) -> Unit = {},
    onBatchCompare: (Set<Long>) -> Unit = {},
    onExportRss: (title: String, tracks: List<AudioEntity>) -> Unit = { _, _ -> },
    customSmartRules: List<com.example.data.CustomSmartRule> = emptyList(),
    onAddCustomSmartRule: (com.example.data.CustomSmartRule) -> Unit = {},
    onDeleteCustomSmartRule: (String) -> Unit = {},
    onPlayNext: (AudioEntity) -> Unit = {},
    onAddToQueue: (AudioEntity) -> Unit = {},
    onCleanDuplicates: () -> Unit = {},
    onBatchShareZip: (Set<Long>) -> Unit = {},
    onBatchMerge: (Set<Long>) -> Unit = {},
    onBatchTagAndCollection: (ids: Set<Long>, collectionName: String, artist: String, album: String, genre: String) -> Unit = { _, _, _, _, _ -> },
    onBatchSetVersionTag: (ids: Set<Long>, versionTag: String) -> Unit = { _, _ -> },
    onBatchApplyMetadataCleanup: (List<com.example.domain.BatchCleanupPreviewItem>) -> Unit = {},
    aiBusyTrackId: Long? = null,
    aiQueuedTrackIds: Set<Long> = emptySet(),
    aiStatusMessage: String? = null,
    onCancelAi: () -> Unit = {},
    libraryStats: LibraryComputedStats? = null,
    searchFocusSignal: Int = 0,
    trackNotes: Map<Long, String> = emptyMap(),
    trackVersionTags: Map<Long, String> = emptyMap(),
    onBatchExportRss: (Set<Long>) -> Unit = {},
    onOpenComparePair: (AudioEntity, AudioEntity) -> Unit = { _, _ -> },
    onSetLibraryViewMode: (LibraryViewMode) -> Unit = {},
    onOpenZenPlayerForRecord: (AudioEntity) -> Unit = { onSelectRecord(it) },
    modifier: Modifier = Modifier
) {
    val c = Studio.colors
    val initialCustom = LocalStudioCustomization.current
    var searchQuery by remember { mutableStateOf("") }
    var searchScope by remember { mutableStateOf(SearchScope.TITLES) }
    var globalMatches by remember { mutableStateOf<List<TranscriptSearchMatch>>(emptyList()) }
    var selectedFilter by remember { mutableStateOf(LibraryFilter.ALL) }
    var selectedFormatFilter by remember { mutableStateOf<String?>(null) }
    var selectedCollectionFilter by remember { mutableStateOf<String?>(null) }
    var selectedVersionFilter by remember { mutableStateOf<String?>(null) }
    var selectedSmartPlaylist by remember { mutableStateOf<SmartAutoPlaylist?>(null) }
    var nearDuplicatesDismissed by remember { mutableStateOf(false) }
    var missingFilesDismissed by remember { mutableStateOf(false) }
    val defaultSortOrder = remember(initialCustom.defaultLibrarySort) {
        when (initialCustom.defaultLibrarySort) {
            LibraryDefaultSort.NEWEST -> LibrarySortOrder.NEWEST
            LibraryDefaultSort.OLDEST -> LibrarySortOrder.OLDEST
            LibraryDefaultSort.TITLE_AZ -> LibrarySortOrder.TITLE_ASC
            LibraryDefaultSort.LONGEST -> LibrarySortOrder.DURATION_DESC
            LibraryDefaultSort.LARGEST -> LibrarySortOrder.SIZE_DESC
        }
    }
    var sortOrder by remember { mutableStateOf(defaultSortOrder) }
    LaunchedEffect(defaultSortOrder) {
        sortOrder = defaultSortOrder
    }
    var showSortMenu by remember { mutableStateOf(false) }

    var isSelectionMode by remember { mutableStateOf(false) }
    var selectedIds by remember { mutableStateOf(setOf<Long>()) }
    var showBatchTagDialog by remember { mutableStateOf(false) }
    var showBatchCleanupWizard by remember { mutableStateOf(false) }
    var showBatchPlaylistDialog by remember { mutableStateOf(false) }
    var showNewPlaylistDialog by remember { mutableStateOf(false) }
    var showNewSmartRuleDialog by remember { mutableStateOf(false) }
    var activePlaylistId by remember { mutableStateOf<Long?>(null) }

    val searchFocusRequester = remember { FocusRequester() }
    LaunchedEffect(searchFocusSignal) {
        if (searchFocusSignal > 0) {
            runCatching { searchFocusRequester.requestFocus() }
        }
    }

    LaunchedEffect(searchQuery, searchScope, records, bookmarks, trackNotes) {
        if (searchScope != SearchScope.ALL_TEXT || searchQuery.isBlank()) {
            globalMatches = emptyList()
            return@LaunchedEffect
        }
        delay(180)
        globalMatches = withContext(Dispatchers.Default) {
            TranscriptSearchEngine.search(
                records = records,
                bookmarks = bookmarks,
                query = searchQuery,
                maxPerTrack = 4,
                trackNotes = trackNotes
            )
        }
    }

    BackHandler(enabled = isSelectionMode || selectedSmartPlaylist != null) {
        when {
            isSelectionMode -> {
                isSelectionMode = false
                selectedIds = emptySet()
            }
            selectedSmartPlaylist != null -> selectedSmartPlaylist = null
        }
    }

    val stats = libraryStats ?: remember(records, playlists) {
        LibraryComputedStats.compute(records, playlists)
    }
    val smartBuckets = remember(records) { computeSmartPlaylistBuckets(records) }
    val versionTagCounts = remember(records, trackVersionTags) {
        records.mapNotNull { trackVersionTags[it.id]?.trim()?.takeIf(String::isNotBlank) }
            .groupingBy { it }
            .eachCount()
    }
    val availableVersionTags = remember(versionTagCounts) {
        versionTagCounts.keys.sorted()
    }
    val nearDuplicates = remember(records) {
        NearDuplicateDetector.findNearDuplicates(records)
    }
    var healthReport by remember { mutableStateOf(LibraryHealthChecker.inspect(emptyList())) }
    LaunchedEffect(records) {
        healthReport = withContext(Dispatchers.IO) {
            LibraryHealthChecker.inspect(records)
        }
    }

    val filteredRecords = remember(
        records,
        searchQuery,
        selectedFilter,
        selectedFormatFilter,
        selectedCollectionFilter,
        selectedVersionFilter,
        selectedSmartPlaylist,
        sortOrder,
        stats.duplicateIds,
        stats.recentCutoffMs,
        trackVersionTags
    ) {
        val base = filterAndSortLibraryRecords(
            records = records,
            searchQuery = searchQuery,
            selectedFilter = selectedFilter,
            selectedFormatFilter = selectedFormatFilter,
            selectedCollectionFilter = selectedCollectionFilter,
            selectedSmartPlaylist = selectedSmartPlaylist,
            sortOrder = sortOrder,
            duplicateIds = stats.duplicateIds,
            recentCutoffMs = stats.recentCutoffMs
        )
        val verFilter = selectedVersionFilter
        if (verFilter.isNullOrBlank()) base
        else base.filter { trackVersionTags[it.id]?.trim().equals(verFilter, ignoreCase = true) }
    }

    val filteredIds = remember(filteredRecords) { filteredRecords.map { it.id }.toSet() }
    val resetFilters = {
        searchQuery = ""
        selectedFilter = LibraryFilter.ALL
        selectedFormatFilter = null
        selectedCollectionFilter = null
        selectedVersionFilter = null
        selectedSmartPlaylist = null
    }

    val listState = rememberLazyListState()
    val reduceMotion = LocalReduceMotion.current
    val reduceTransparency = LocalReduceTransparency.current
    val isHeaderScrolled by remember {
        derivedStateOf {
            listState.firstVisibleItemIndex > 0 || listState.firstVisibleItemScrollOffset > 10
        }
    }
    val headerBackdrop by animateColorAsState(
        targetValue = when {
            !isHeaderScrolled -> Color.Transparent
            reduceTransparency -> c.surface
            else -> c.glass.copy(alpha = if (c.isDark) 0.76f else 0.88f)
        },
        animationSpec = tween(if (reduceMotion) 0 else 180),
        label = "library_header_bg"
    )

    Column(modifier = modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(headerBackdrop)
                .padding(horizontal = Studio.screenPadding)
        ) {
            val activeViewMode = LocalStudioCustomization.current.libraryViewMode
            val headerHaptics = rememberStudioHaptics()
            LibraryHeaderControls(
                recordCount = records.size,
                sortOrder = sortOrder,
                showSortMenu = showSortMenu,
                isSelectionMode = isSelectionMode,
                searchQuery = searchQuery,
                searchScope = searchScope,
                searchFocusRequester = searchFocusRequester,
                onToggleSortMenu = { showSortMenu = it },
                onSelectSortOrder = { sortOrder = it },
                onToggleSelectionMode = {
                    isSelectionMode = !isSelectionMode
                    if (!isSelectionMode) selectedIds = emptySet()
                },
                onSearchQueryChange = { searchQuery = it },
                onSelectSearchScope = { searchScope = it },
                viewMode = activeViewMode,
                onToggleViewMode = {
                    headerHaptics.tick()
                    val next = if (activeViewMode == LibraryViewMode.GRID) LibraryViewMode.LIST else LibraryViewMode.GRID
                    onSetLibraryViewMode(next)
                }
            )

            val customForTelemetry = LocalStudioCustomization.current
            val showTelemetry = records.isNotEmpty() && !customForTelemetry.simpleMode
            val healthSummary = remember(records) { LibraryHealthBadgeMath.summarize(records) }
            val showHealthPill = records.isNotEmpty() && !isSelectionMode && healthSummary.needsAttention
            if (showTelemetry || showHealthPill) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (showTelemetry) {
                        val insights = remember(records) { AudioQualityScorer.summarizeLibrary(records) }
                        val summaryParts = remember(insights) {
                            buildList {
                                add(insights.formattedDuration)
                                if (insights.losslessCount > 0) {
                                    add("${insights.losslessCount} lossless")
                                }
                                if (insights.peakWarningCount > 0) {
                                    add("${insights.peakWarningCount} peak hot")
                                }
                                if (insights.totalBytes > 0L) {
                                    add(AudioRepository.formatFileSize(insights.totalBytes))
                                }
                                if (insights.averageBitrateKbps > 0) {
                                    add("avg ${insights.averageBitrateKbps} kbps")
                                }
                            }.joinToString(" · ")
                        }
                        Text(
                            text = summaryParts,
                            style = StudioType.mono,
                            color = if (insights.peakWarningCount > 0) c.warning else c.labelTertiary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("library_telemetry_strip")
                        )
                    } else {
                        Spacer(modifier = Modifier.weight(1f))
                    }

                    if (showHealthPill) {
                        val badgeText = buildList {
                            if (healthSummary.duplicateGroups > 0) {
                                add("${healthSummary.duplicateGroups} dup${if (healthSummary.duplicateGroups == 1) "" else "s"}")
                            }
                            if (healthSummary.estimatedReclaimableBytes > 0L) {
                                add(AudioRepository.formatFileSize(healthSummary.estimatedReclaimableBytes))
                            }
                            if (healthSummary.missingMetadataCount > 0 && healthSummary.duplicateGroups == 0) {
                                add("${healthSummary.missingMetadataCount} no artist")
                            }
                        }.joinToString(" · ")
                        Box(
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .clickable {
                                    when {
                                        healthSummary.duplicateGroups > 0 && stats.duplicateIds.isNotEmpty() -> {
                                            onCleanDuplicates()
                                        }
                                        healthSummary.duplicateGroups > 0 && nearDuplicates.isNotEmpty() -> {
                                            val pair = nearDuplicates.first()
                                            onOpenComparePair(pair.trackA, pair.trackB)
                                        }
                                        healthSummary.missingMetadataCount > 0 -> {
                                            selectedIds = records
                                                .filter { it.artist.isBlank() || it.artist.equals("Unknown Artist", ignoreCase = true) }
                                                .map { it.id }
                                                .toSet()
                                            showBatchCleanupWizard = true
                                        }
                                        else -> {
                                            selectedFilter = LibraryFilter.ALL
                                            isSelectionMode = true
                                        }
                                    }
                                }
                                .testTag("library_health_pill"),
                            contentAlignment = Alignment.Center
                        ) {
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(c.warning.copy(alpha = 0.14f))
                                    .border(0.75.dp, c.warning.copy(alpha = 0.45f), RoundedCornerShape(10.dp))
                                    .padding(horizontal = 10.dp, vertical = 5.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = badgeText,
                                    style = StudioType.mono,
                                    fontWeight = FontWeight.SemiBold,
                                    color = c.warning,
                                    maxLines = 1
                                )
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(if (showHealthPill) 4.dp else 10.dp))

            LibraryFilterChipsRow(
                filterCounts = stats.filterCounts,
                selectedFilter = selectedFilter,
                selectedFormatFilter = selectedFormatFilter,
                selectedCollectionFilter = selectedCollectionFilter,
                availableCollections = stats.availableCollections,
                collectionCounts = stats.collectionCounts,
                availableFormats = stats.availableFormats,
                formatCounts = stats.formatCounts,
                onSelectFilter = { filter ->
                    selectedFilter = filter
                    selectedFormatFilter = null
                    selectedCollectionFilter = null
                    selectedSmartPlaylist = null
                },
                onToggleCollection = { colName ->
                    selectedCollectionFilter = if (selectedCollectionFilter == colName) null else colName
                },
                onToggleFormat = { fmt ->
                    selectedFormatFilter = if (selectedFormatFilter == fmt) null else fmt
                },
                availableVersionTags = availableVersionTags,
                versionTagCounts = versionTagCounts,
                selectedVersionFilter = selectedVersionFilter,
                onToggleVersionFilter = { tag ->
                    selectedVersionFilter = if (selectedVersionFilter == tag) null else tag
                }
            )

            LibrarySelectionToolbar(
                visible = isSelectionMode,
                selectedIds = selectedIds,
                filteredIds = filteredIds,
                onToggleSelectAll = {
                    selectedIds = if (selectedIds.size == filteredIds.size) emptySet() else filteredIds
                },
                onBatchFavorite = {
                    onBatchFavorite(selectedIds, true)
                    isSelectionMode = false
                    selectedIds = emptySet()
                },
                onBatchMerge = {
                    onBatchMerge(selectedIds)
                    isSelectionMode = false
                    selectedIds = emptySet()
                },
                onBatchSplit = {
                    onBatchSplit(selectedIds)
                    isSelectionMode = false
                    selectedIds = emptySet()
                },
                onBatchAudiograms = {
                    onBatchAudiograms(selectedIds)
                    isSelectionMode = false
                    selectedIds = emptySet()
                },
                onBatchTranscode = {
                    onBatchTranscode(selectedIds)
                    isSelectionMode = false
                    selectedIds = emptySet()
                },
                onBatchCompare = {
                    onBatchCompare(selectedIds)
                    isSelectionMode = false
                    selectedIds = emptySet()
                },
                onBatchExportRss = {
                    onBatchExportRss(selectedIds)
                    isSelectionMode = false
                    selectedIds = emptySet()
                },
                onOpenBatchPlaylist = { showBatchPlaylistDialog = true },
                onOpenBatchTag = { showBatchTagDialog = true },
                onOpenBatchCleanup = { showBatchCleanupWizard = true },
                onBatchShareZip = {
                    onBatchShareZip(selectedIds)
                    isSelectionMode = false
                    selectedIds = emptySet()
                },
                onBatchExportToMusic = {
                    onBatchExportToMusic(selectedIds)
                    isSelectionMode = false
                    selectedIds = emptySet()
                },
                onBatchDelete = {
                    onBatchDelete(selectedIds)
                    isSelectionMode = false
                    selectedIds = emptySet()
                }
            )

            LibraryDuplicateBanner(
                visible = stats.duplicateIds.isNotEmpty() && !isSelectionMode,
                duplicateCount = stats.duplicateIds.size,
                reclaimableBytes = stats.duplicateReclaimableBytes,
                onCleanDuplicates = onCleanDuplicates
            )

            LibraryNearDuplicateBanner(
                visible = nearDuplicates.isNotEmpty() && !nearDuplicatesDismissed && !isSelectionMode && stats.duplicateIds.isEmpty(),
                pairCount = nearDuplicates.size,
                similarityPct = ((nearDuplicates.firstOrNull()?.similarity ?: 0f) * 100f).toInt(),
                onCompareTopPair = {
                    nearDuplicates.firstOrNull()?.let { pair ->
                        onOpenComparePair(pair.trackA, pair.trackB)
                    }
                },
                onDismiss = { nearDuplicatesDismissed = true }
            )

            LibraryMissingFilesBanner(
                visible = healthReport.hasIssues &&
                    !missingFilesDismissed &&
                    !isSelectionMode &&
                    stats.duplicateIds.isEmpty() &&
                    aiBusyTrackId == null &&
                    aiQueuedTrackIds.isEmpty(),
                missingCount = healthReport.missingCount,
                onRemoveMissing = {
                    onBatchDelete(healthReport.missingRecords.map { it.id }.toSet())
                    missingFilesDismissed = true
                },
                onDismiss = { missingFilesDismissed = true }
            )

            LibraryAiBanner(
                visible = aiBusyTrackId != null || aiQueuedTrackIds.isNotEmpty(),
                aiStatusMessage = aiStatusMessage,
                queuedCount = aiQueuedTrackIds.size,
                onCancelAi = onCancelAi
            )

            Spacer(modifier = Modifier.height(10.dp))
        }
        if (isHeaderScrolled) {
            Hairline()
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = Studio.screenPadding)
        ) {
            val showGlobalSearch = searchScope == SearchScope.ALL_TEXT && searchQuery.isNotBlank()
            val showPlaylistsView = !showGlobalSearch &&
                selectedFilter == LibraryFilter.PLAYLISTS &&
                selectedSmartPlaylist == null &&
                selectedFormatFilter == null &&
                selectedCollectionFilter == null

            val hasActiveFilter = searchQuery.isNotBlank() ||
                selectedFilter != LibraryFilter.ALL ||
                selectedFormatFilter != null ||
                selectedCollectionFilter != null ||
                selectedVersionFilter != null ||
                selectedSmartPlaylist != null

            if (showGlobalSearch) {
                LibraryGlobalSearchResultsList(
                    matches = globalMatches,
                    query = searchQuery,
                    bottomClearance = bottomClearance,
                    onSelectMatch = { match ->
                        records.firstOrNull { it.id == match.recordId }?.let { rec ->
                            onOpenSearchMatch(rec, match.timestampMs)
                        }
                    }
                )
            } else {
                selectedSmartPlaylist?.let { activeSmart ->
                    Spacer(modifier = Modifier.height(8.dp))
                    SmartPlaylistHeaderBanner(
                        rule = activeSmart,
                        tracks = filteredRecords,
                        onPlayAll = { onPlayTracks(filteredRecords, false) },
                        onShuffleAll = { onPlayTracks(filteredRecords, true) },
                        onCleanPodcastFirst = { onBatchCleanPodcast(filteredIds) },
                        onExportZip = { onBatchShareZip(filteredIds) },
                        onExportRss = { onExportRss(activeSmart.title, filteredRecords) },
                        onClose = { selectedSmartPlaylist = null }
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                }

                if (hasActiveFilter && !showPlaylistsView && selectedSmartPlaylist == null && records.isNotEmpty() && filteredRecords.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(4.dp))
                    LibraryActiveFilterStatusRow(
                        filteredCount = filteredRecords.size,
                        totalCount = records.size,
                        onResetFilters = resetFilters
                    )
                }

                if (showPlaylistsView) {
                    LibraryPlaylistsContent(
                        playlists = playlists,
                        smartBuckets = smartBuckets,
                        bottomClearance = bottomClearance,
                        onCreatePlaylistClick = { showNewPlaylistDialog = true },
                        onSelectPlaylist = { activePlaylistId = it },
                        onPlayPlaylist = onPlayPlaylist,
                        onSelectSmartPlaylist = { rule ->
                            selectedSmartPlaylist = rule
                            selectedFilter = LibraryFilter.ALL
                        },
                        onPlaySmartTracks = onPlayTracks,
                        onBatchCleanPodcast = onBatchCleanPodcast,
                        onBatchShareZip = onBatchShareZip,
                        allRecords = records,
                        customSmartRules = customSmartRules,
                        onAddCustomSmartRuleClick = { showNewSmartRuleDialog = true },
                        onDeleteCustomSmartRule = onDeleteCustomSmartRule,
                        onExportRss = onExportRss
                    )
                } else if (filteredRecords.isEmpty()) {
                    LibraryEmptyState(
                        hasAnyRecords = records.isNotEmpty(),
                        bottomClearance = bottomClearance,
                        onNavigateToConvert = onNavigateToConvert,
                        onResetAllFilters = resetFilters
                    )
                } else {
                    val customCfg = LocalStudioCustomization.current
                    val studioHaptics = rememberStudioHaptics()
                    val pinnedFavorites = remember(records) {
                        records.filter { it.favorite }.take(12)
                    }
                    if (customCfg.showLibraryFavoritesStrip && !hasActiveFilter && !isSelectionMode && pinnedFavorites.isNotEmpty()) {
                        LibraryPinnedFavoritesStrip(
                            favorites = pinnedFavorites,
                            currentlyPlayingId = currentlyPlayingId,
                            isPlaying = isPlaying,
                            onSelectRecord = onSelectRecord,
                            onTogglePlay = onTogglePlay
                        )
                    }
                    val cardSpacing = if (customCfg.libraryDensity == LibraryDensity.COMPACT) 8.dp else 12.dp
                    val rightAction = customCfg.swipeRightAction
                    val leftAction = customCfg.swipeLeftAction
                    val allowSwipe = !isSelectionMode && (rightAction != LibrarySwipeAction.OFF || leftAction != LibrarySwipeAction.OFF)

                    AnimatedContent(
                        targetState = customCfg.libraryViewMode,
                        transitionSpec = {
                            if (reduceMotion) fadeIn(tween(0)) togetherWith fadeOut(tween(0))
                            else fadeIn(tween(180)) togetherWith fadeOut(tween(120))
                        },
                        label = "library_view_mode"
                    ) { mode ->
                        if (mode == LibraryViewMode.GRID) {
                            val gridCols = when (customCfg.clampedLibraryGridColumns) {
                                2, 3, 4 -> GridCells.Fixed(customCfg.clampedLibraryGridColumns)
                                else -> GridCells.Adaptive(minSize = 156.dp)
                            }
                            LazyVerticalGrid(
                                columns = gridCols,
                                modifier = Modifier
                                    .fillMaxSize()
                                    .testTag("library_grid_view"),
                                verticalArrangement = Arrangement.spacedBy(12.dp),
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                                contentPadding = PaddingValues(top = 8.dp, bottom = bottomClearance + 20.dp)
                            ) {
                                gridItems(
                                    items = filteredRecords,
                                    key = { it.id }
                                ) { record ->
                                    val isThisCurrent = record.id == currentlyPlayingId
                                    val isThisPlaying = isThisCurrent && isPlaying
                                    val isSelected = record.id in selectedIds
                                    LibraryCoverGridTile(
                                        record = record,
                                        isThisCurrent = isThisCurrent,
                                        isThisPlaying = isThisPlaying,
                                        playbackProgress = playbackProgress,
                                        isSelectionMode = isSelectionMode,
                                        isSelected = isSelected,
                                        isDetailFocused = record.id == selectedRecordId,
                                        onCardClick = {
                                            if (isSelectionMode) {
                                                selectedIds = if (isSelected) selectedIds - record.id else selectedIds + record.id
                                            } else {
                                                onSelectRecord(record)
                                            }
                                        },
                                        onTogglePlay = { onTogglePlay(record) }
                                    )
                                }
                            }
                        } else {
                            LazyColumn(
                                state = listState,
                                modifier = Modifier
                                    .fillMaxSize()
                                    .testTag("library_list_view"),
                                verticalArrangement = Arrangement.spacedBy(cardSpacing),
                                contentPadding = PaddingValues(top = 8.dp, bottom = bottomClearance + 20.dp)
                            ) {
                                items(
                                    items = filteredRecords,
                                    key = { it.id },
                                    contentType = { "track_card" }
                                ) { record ->
                            val isThisCurrent = record.id == currentlyPlayingId
                            val isThisPlaying = isThisCurrent && isPlaying
                            val isSelected = record.id in selectedIds
                            val cardContent: @Composable () -> Unit = {
                                LibraryTrackCard(
                                    record = record,
                                    isThisCurrent = isThisCurrent,
                                    isThisPlaying = isThisPlaying,
                                    playbackProgress = playbackProgress,
                                    isSelectionMode = isSelectionMode,
                                    isSelected = isSelected,
                                    isDetailFocused = record.id == selectedRecordId,
                                    aiBusyTrackId = aiBusyTrackId,
                                    aiQueuedTrackIds = aiQueuedTrackIds,
                                    onCardClick = {
                                        if (isSelectionMode) {
                                            selectedIds = if (isSelected) selectedIds - record.id else selectedIds + record.id
                                        } else {
                                            onSelectRecord(record)
                                        }
                                    },
                                    onCardDoubleClick = if (!isSelectionMode && customCfg.libraryDoubleTapAction != LibraryDoubleTapAction.OFF) {
                                        {
                                            studioHaptics.tick()
                                            when (customCfg.libraryDoubleTapAction) {
                                                LibraryDoubleTapAction.PLAY_PAUSE -> onTogglePlay(record)
                                                LibraryDoubleTapAction.FAVORITE -> onToggleFavorite(record, !record.favorite)
                                                LibraryDoubleTapAction.OPEN_DETAIL -> onSelectRecord(record)
                                                LibraryDoubleTapAction.ADD_TO_QUEUE -> onAddToQueue(record)
                                                LibraryDoubleTapAction.ZEN_PLAYER -> onOpenZenPlayerForRecord(record)
                                                LibraryDoubleTapAction.OFF -> Unit
                                            }
                                        }
                                    } else null,
                                    onCardLongClick = if (!isSelectionMode) {
                                        {
                                            studioHaptics.confirm()
                                            when (customCfg.libraryLongPressAction) {
                                                com.example.domain.LibraryLongPressAction.MULTI_SELECT -> {
                                                    isSelectionMode = true
                                                    selectedIds = selectedIds + record.id
                                                }
                                                com.example.domain.LibraryLongPressAction.PLAY_PAUSE -> onTogglePlay(record)
                                                com.example.domain.LibraryLongPressAction.FAVORITE -> onToggleFavorite(record, !record.favorite)
                                                com.example.domain.LibraryLongPressAction.ADD_TO_QUEUE -> onAddToQueue(record)
                                                com.example.domain.LibraryLongPressAction.OPEN_DETAIL -> onSelectRecord(record)
                                                com.example.domain.LibraryLongPressAction.ZEN_PLAYER -> onOpenZenPlayerForRecord(record)
                                            }
                                        }
                                    } else null,
                                    onSelectionToggle = { checked ->
                                        selectedIds = if (checked) selectedIds + record.id else selectedIds - record.id
                                    },
                                    onTogglePlay = { onTogglePlay(record) },
                                    onToggleFavorite = { fav -> onToggleFavorite(record, fav) },
                                    onPlayNext = { onPlayNext(record) },
                                    onAddToQueue = { onAddToQueue(record) },
                                    onShare = { onShare(record) },
                                    onExportToMusic = { onExportToMusic(record) },
                                    onDelete = { onDelete(record) },
                                    versionTag = trackVersionTags[record.id].orEmpty()
                                )
                            }
                            if (!allowSwipe) {
                                cardContent()
                            } else {
                                @OptIn(ExperimentalMaterial3Api::class)
                                val dismissState = rememberSwipeToDismissBoxState(
                                    confirmValueChange = { value ->
                                        val action = when (value) {
                                            SwipeToDismissBoxValue.StartToEnd -> rightAction
                                            SwipeToDismissBoxValue.EndToStart -> leftAction
                                            SwipeToDismissBoxValue.Settled -> LibrarySwipeAction.OFF
                                        }
                                        if (action != LibrarySwipeAction.OFF) {
                                            studioHaptics.confirm()
                                            when (action) {
                                                LibrarySwipeAction.FAVORITE -> onToggleFavorite(record, !record.favorite)
                                                LibrarySwipeAction.PLAY_NEXT -> onPlayNext(record)
                                                LibrarySwipeAction.SHARE -> onShare(record)
                                                LibrarySwipeAction.DELETE -> onDelete(record)
                                                LibrarySwipeAction.OFF -> Unit
                                            }
                                        }
                                        false // Always snap back cleanly for non-destructive and undo-backed actions
                                    }
                                )
                                @OptIn(ExperimentalMaterial3Api::class)
                                SwipeToDismissBox(
                                    state = dismissState,
                                    enableDismissFromStartToEnd = rightAction != LibrarySwipeAction.OFF,
                                    enableDismissFromEndToStart = leftAction != LibrarySwipeAction.OFF,
                                    backgroundContent = {
                                        val dir = dismissState.dismissDirection
                                        val activeAction = when (dir) {
                                            SwipeToDismissBoxValue.StartToEnd -> rightAction
                                            SwipeToDismissBoxValue.EndToStart -> leftAction
                                            SwipeToDismissBoxValue.Settled -> LibrarySwipeAction.OFF
                                        }
                                        val bgColor = when (activeAction) {
                                            LibrarySwipeAction.DELETE -> c.danger.copy(alpha = 0.20f)
                                            LibrarySwipeAction.FAVORITE -> c.danger.copy(alpha = 0.16f)
                                            LibrarySwipeAction.PLAY_NEXT -> c.accentSoft
                                            LibrarySwipeAction.SHARE -> c.success.copy(alpha = 0.18f)
                                            LibrarySwipeAction.OFF -> Color.Transparent
                                        }
                                        val fgColor = when (activeAction) {
                                            LibrarySwipeAction.DELETE, LibrarySwipeAction.FAVORITE -> c.danger
                                            LibrarySwipeAction.PLAY_NEXT -> c.accent
                                            LibrarySwipeAction.SHARE -> c.success
                                            LibrarySwipeAction.OFF -> Color.Transparent
                                        }
                                        val icon = when (activeAction) {
                                            LibrarySwipeAction.FAVORITE -> Icons.Default.Favorite
                                            LibrarySwipeAction.PLAY_NEXT -> Icons.AutoMirrored.Filled.PlaylistPlay
                                            LibrarySwipeAction.SHARE -> Icons.Default.Share
                                            LibrarySwipeAction.DELETE -> Icons.Default.DeleteOutline
                                            LibrarySwipeAction.OFF -> Icons.Default.Favorite
                                        }
                                        val align = if (dir == SwipeToDismissBoxValue.StartToEnd) Alignment.CenterStart else Alignment.CenterEnd
                                        Box(
                                            modifier = Modifier
                                                .fillMaxSize()
                                                .clip(Studio.cardShape)
                                                .background(bgColor)
                                                .padding(horizontal = 20.dp),
                                            contentAlignment = align
                                        ) {
                                            if (activeAction != LibrarySwipeAction.OFF) {
                                                Row(
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                                ) {
                                                    Icon(icon, contentDescription = null, tint = fgColor, modifier = Modifier.size(20.dp))
                                                    Text(
                                                        text = activeAction.label,
                                                        style = StudioType.caption,
                                                        fontWeight = FontWeight.SemiBold,
                                                        color = fgColor
                                                    )
                                                }
                                            }
                                        }
                                    },
                                    content = { cardContent() }
                                )
                            }
                        }
                    }
                        }
                    }
                }
            }
        }
    }

    LibraryDialogsHost(
        showBatchTagDialog = showBatchTagDialog,
        showBatchCleanupWizard = showBatchCleanupWizard,
        showBatchPlaylistDialog = showBatchPlaylistDialog,
        showNewPlaylistDialog = showNewPlaylistDialog,
        activePlaylistId = activePlaylistId,
        selectedIds = selectedIds,
        availableCollections = stats.availableCollections,
        playlists = playlists,
        records = records,
        onBatchTagAndCollection = onBatchTagAndCollection,
        onBatchSetVersionTag = onBatchSetVersionTag,
        onApplyBatchCleanup = onBatchApplyMetadataCleanup,
        onAddTracksToPlaylist = onAddTracksToPlaylist,
        onCreatePlaylist = onCreatePlaylist,
        onRenamePlaylist = onRenamePlaylist,
        onDeletePlaylist = onDeletePlaylist,
        onPlayPlaylist = onPlayPlaylist,
        onTogglePlay = onTogglePlay,
        onMoveTrackInPlaylist = onMoveTrackInPlaylist,
        onRemoveTrackFromPlaylist = onRemoveTrackFromPlaylist,
        onFinishSelection = {
            isSelectionMode = false
            selectedIds = emptySet()
        },
        onDismissBatchTag = { showBatchTagDialog = false },
        onDismissBatchCleanup = { showBatchCleanupWizard = false },
        onDismissBatchPlaylist = { showBatchPlaylistDialog = false },
        onDismissNewPlaylist = { showNewPlaylistDialog = false },
        onDismissActivePlaylist = { activePlaylistId = null }
    )

    if (showNewSmartRuleDialog) {
        CustomSmartRuleDialog(
            onSave = { rule ->
                onAddCustomSmartRule(rule)
                showNewSmartRuleDialog = false
            },
            onDismiss = { showNewSmartRuleDialog = false }
        )
    }
}
