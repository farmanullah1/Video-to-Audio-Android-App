package com.example.ui.library

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.CallMerge
import androidx.compose.material.icons.automirrored.filled.DriveFileMove
import androidx.compose.material.icons.automirrored.filled.PlaylistAdd
import androidx.compose.material.icons.automirrored.filled.PlaylistPlay
import androidx.compose.material.icons.automirrored.filled.QueueMusic
import androidx.compose.material.icons.automirrored.filled.Sort
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Archive
import androidx.compose.material.icons.filled.Audiotrack
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CleaningServices
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.CreateNewFolder
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Queue
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.AudioEntity
import com.example.data.AudioRepository
import com.example.data.DuplicateDetector
import com.example.data.PlaylistEntity
import com.example.data.PlaylistWithTracks
import com.example.ui.components.AlbumCoverArt
import com.example.ui.components.GroupedCard
import com.example.ui.components.Hairline
import com.example.ui.components.PrimaryButton
import com.example.ui.components.SecondaryButton
import com.example.ui.components.StudioFilterChip
import com.example.ui.components.StudioProgress
import com.example.ui.components.StudioScreenHeader
import com.example.ui.components.TextAction
import com.example.ui.components.studioTextFieldColors
import com.example.ui.theme.Studio
import com.example.ui.theme.StudioType

enum class LibraryFilter(val label: String) {
    ALL("All"),
    PLAYLISTS("Playlists"),
    VOICE_MEMOS("Voice Memos"),
    LONG_FORM("Long 10m+"),
    RECENT("Recent 7d"),
    FAVORITES("Favorites"),
    WITH_TEXT("Lyrics & Text"),
    DUPLICATES("Duplicates")
}

enum class LibrarySortOrder(val label: String) {
    NEWEST("Newest First"),
    OLDEST("Oldest First"),
    TITLE_ASC("Title A–Z"),
    DURATION_DESC("Longest First"),
    SIZE_DESC("Largest First")
}

@OptIn(ExperimentalLayoutApi::class)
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
    playlists: List<PlaylistWithTracks> = emptyList(),
    onCreatePlaylist: (name: String, description: String, initialTrackIds: List<Long>) -> Unit = { _, _, _ -> },
    onRenamePlaylist: (PlaylistEntity, String, String) -> Unit = { _, _, _ -> },
    onDeletePlaylist: (Long) -> Unit = {},
    onAddTracksToPlaylist: (playlistId: Long, trackIds: List<Long>) -> Unit = { _, _ -> },
    onRemoveTrackFromPlaylist: (playlistId: Long, trackId: Long) -> Unit = { _, _ -> },
    onMoveTrackInPlaylist: (playlistId: Long, fromIndex: Int, toIndex: Int) -> Unit = { _, _, _ -> },
    onPlayPlaylist: (PlaylistWithTracks) -> Unit = {},
    onPlayNext: (AudioEntity) -> Unit = {},
    onAddToQueue: (AudioEntity) -> Unit = {},
    onCleanDuplicates: () -> Unit = {},
    onBatchShareZip: (Set<Long>) -> Unit = {},
    onBatchMerge: (Set<Long>) -> Unit = {},
    onBatchTagAndCollection: (ids: Set<Long>, collectionName: String, artist: String, album: String, genre: String) -> Unit = { _, _, _, _, _ -> },
    aiBusyTrackId: Long? = null,
    aiQueuedTrackIds: Set<Long> = emptySet(),
    aiStatusMessage: String? = null,
    onCancelAi: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val c = Studio.colors
    var searchQuery by remember { mutableStateOf("") }
    var selectedFilter by remember { mutableStateOf(LibraryFilter.ALL) }
    var selectedFormatFilter by remember { mutableStateOf<String?>(null) }
    var selectedCollectionFilter by remember { mutableStateOf<String?>(null) }
    var sortOrder by remember { mutableStateOf(LibrarySortOrder.NEWEST) }
    var showSortMenu by remember { mutableStateOf(false) }

    var isSelectionMode by remember { mutableStateOf(false) }
    var selectedIds by remember { mutableStateOf(setOf<Long>()) }
    var showBatchTagDialog by remember { mutableStateOf(false) }
    var showBatchPlaylistDialog by remember { mutableStateOf(false) }
    var showNewPlaylistDialog by remember { mutableStateOf(false) }
    var activePlaylistId by remember { mutableStateOf<Long?>(null) }

    BackHandler(enabled = isSelectionMode) {
        isSelectionMode = false
        selectedIds = emptySet()
    }

    val duplicateGroups = remember(records) {
        DuplicateDetector.findDuplicates(records)
    }
    val duplicateIds = remember(duplicateGroups) {
        duplicateGroups.flatMap { it.duplicates }.map { it.id }.toSet()
    }
    val duplicateReclaimableBytes = remember(duplicateGroups) {
        DuplicateDetector.reclaimableBytes(duplicateGroups)
    }

    val availableFormats = remember(records) {
        records.map { it.format.uppercase() }.distinct().sorted()
    }
    val availableCollections = remember(records) {
        records.map { it.collectionName.trim() }
            .filter { it.isNotEmpty() && !it.equals("Voice Memos", ignoreCase = true) }
            .distinct()
            .sorted()
    }

    val recentCutoffMs = remember(records.size) {
        System.currentTimeMillis() - (7L * 24L * 60L * 60L * 1000L)
    }

    val filterCounts = remember(records, playlists, duplicateIds, recentCutoffMs) {
        mapOf(
            LibraryFilter.ALL to records.size,
            LibraryFilter.PLAYLISTS to playlists.size,
            LibraryFilter.VOICE_MEMOS to records.count {
                it.collectionName.equals("Voice Memos", ignoreCase = true) ||
                    it.artist.equals("Voice Memo", ignoreCase = true)
            },
            LibraryFilter.LONG_FORM to records.count { it.durationMs >= 600_000L },
            LibraryFilter.RECENT to records.count { it.timestamp >= recentCutoffMs },
            LibraryFilter.FAVORITES to records.count { it.favorite },
            LibraryFilter.WITH_TEXT to records.count { it.transcriptText.isNotBlank() || it.lyricsText.isNotBlank() },
            LibraryFilter.DUPLICATES to duplicateIds.size
        )
    }

    val filteredRecords = remember(
        records,
        searchQuery,
        selectedFilter,
        selectedFormatFilter,
        selectedCollectionFilter,
        sortOrder,
        duplicateIds,
        recentCutoffMs
    ) {
        val filtered = records.filter { record ->
            val matchesQuery = searchQuery.isBlank() ||
                record.title.contains(searchQuery, ignoreCase = true) ||
                record.artist.contains(searchQuery, ignoreCase = true) ||
                record.collectionName.contains(searchQuery, ignoreCase = true) ||
                record.smartTags.contains(searchQuery, ignoreCase = true) ||
                record.outputFileName.contains(searchQuery, ignoreCase = true)

            val matchesFilter = when (selectedFilter) {
                LibraryFilter.ALL, LibraryFilter.PLAYLISTS -> true
                LibraryFilter.VOICE_MEMOS ->
                    record.collectionName.equals("Voice Memos", ignoreCase = true) ||
                        record.artist.equals("Voice Memo", ignoreCase = true)
                LibraryFilter.LONG_FORM -> record.durationMs >= 600_000L
                LibraryFilter.RECENT -> record.timestamp >= recentCutoffMs
                LibraryFilter.FAVORITES -> record.favorite
                LibraryFilter.WITH_TEXT -> record.transcriptText.isNotBlank() || record.lyricsText.isNotBlank()
                LibraryFilter.DUPLICATES -> record.id in duplicateIds
            }

            val matchesFormat = selectedFormatFilter == null ||
                record.format.equals(selectedFormatFilter, ignoreCase = true)

            val matchesCollection = selectedCollectionFilter == null ||
                record.collectionName.equals(selectedCollectionFilter, ignoreCase = true)

            matchesQuery && matchesFilter && matchesFormat && matchesCollection
        }

        when (sortOrder) {
            LibrarySortOrder.NEWEST -> filtered.sortedByDescending { it.timestamp }
            LibrarySortOrder.OLDEST -> filtered.sortedBy { it.timestamp }
            LibrarySortOrder.TITLE_ASC -> filtered.sortedBy { it.title.lowercase() }
            LibrarySortOrder.DURATION_DESC -> filtered.sortedByDescending { it.durationMs }
            LibrarySortOrder.SIZE_DESC -> filtered.sortedByDescending { it.fileSizeBytes }
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = Studio.screenPadding)
    ) {
        StudioScreenHeader(
            title = "Library",
            subtitle = "${records.size} audio track${if (records.size == 1) "" else "s"} • ${sortOrder.label}",
            actions = {
                if (records.isNotEmpty()) {
                    Box {
                        IconButton(
                            onClick = { showSortMenu = true },
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("library_sort_button")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.Sort,
                                contentDescription = "Sort tracks",
                                tint = c.label
                            )
                        }
                        DropdownMenu(
                            expanded = showSortMenu,
                            onDismissRequest = { showSortMenu = false },
                            containerColor = c.surfaceElevated
                        ) {
                            LibrarySortOrder.entries.forEach { order ->
                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            text = order.label,
                                            style = StudioType.subhead,
                                            color = if (order == sortOrder) c.accent else c.label
                                        )
                                    },
                                    trailingIcon = {
                                        if (order == sortOrder) {
                                            Icon(
                                                imageVector = Icons.Default.Check,
                                                contentDescription = null,
                                                tint = c.accent,
                                                modifier = Modifier.size(16.dp)
                                            )
                                        }
                                    },
                                    onClick = {
                                        sortOrder = order
                                        showSortMenu = false
                                    }
                                )
                            }
                        }
                    }

                    TextAction(
                        text = if (isSelectionMode) "Done" else "Select",
                        onClick = {
                            isSelectionMode = !isSelectionMode
                            if (!isSelectionMode) selectedIds = emptySet()
                        },
                        modifier = Modifier.testTag("library_select_toggle")
                    )
                }
            }
        )

        Spacer(modifier = Modifier.height(8.dp))

        // Full-Pill Search Bar
        OutlinedTextField(
            value = searchQuery,
            onValueChange = { searchQuery = it },
            placeholder = {
                Text(
                    text = "Search title, artist, or file",
                    style = StudioType.subhead,
                    color = c.labelSecondary
                )
            },
            leadingIcon = {
                Icon(
                    imageVector = Icons.Default.Search,
                    contentDescription = "Search",
                    tint = c.labelSecondary
                )
            },
            trailingIcon = {
                if (searchQuery.isNotEmpty()) {
                    IconButton(
                        onClick = { searchQuery = "" },
                        modifier = Modifier.size(48.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Clear,
                            contentDescription = "Clear search",
                            tint = c.labelSecondary
                        )
                    }
                }
            },
            singleLine = true,
            shape = Studio.pill,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("library_search_input"),
            colors = studioTextFieldColors()
        )

        Spacer(modifier = Modifier.height(12.dp))

        // Horizontally Scrollable Filter Chips with Track Counts
        LazyRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(LibraryFilter.entries, key = { it.name }) { filter ->
                StudioFilterChip(
                    label = filter.label,
                    count = filterCounts[filter] ?: 0,
                    selected = selectedFilter == filter && selectedFormatFilter == null && selectedCollectionFilter == null,
                    onClick = {
                        selectedFilter = filter
                        selectedFormatFilter = null
                        selectedCollectionFilter = null
                    },
                    modifier = Modifier.testTag("filter_${filter.name.lowercase()}")
                )
            }
            if (availableCollections.isNotEmpty()) {
                items(availableCollections, key = { "col_$it" }) { colName ->
                    val colCount = records.count { it.collectionName.equals(colName, ignoreCase = true) }
                    StudioFilterChip(
                        label = colName,
                        count = colCount,
                        selected = selectedCollectionFilter == colName,
                        onClick = {
                            selectedCollectionFilter = if (selectedCollectionFilter == colName) null else colName
                        },
                        modifier = Modifier.testTag("filter_collection_$colName")
                    )
                }
            }
            if (availableFormats.size > 1) {
                items(availableFormats, key = { "fmt_$it" }) { fmt ->
                    val fmtCount = records.count { it.format.equals(fmt, ignoreCase = true) }
                    StudioFilterChip(
                        label = fmt,
                        count = fmtCount,
                        selected = selectedFormatFilter == fmt,
                        onClick = {
                            selectedFormatFilter = if (selectedFormatFilter == fmt) null else fmt
                        },
                        modifier = Modifier.testTag("filter_format_$fmt")
                    )
                }
            }
        }

        // Batch Selection Toolbar (two-row Liquid Glass dock so 7 actions never clip on phones)
        AnimatedVisibility(visible = isSelectionMode) {
            GroupedCard(
                accentTint = c.accent,
                elevated = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 12.dp)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "${selectedIds.size} selected",
                            style = StudioType.subhead,
                            fontWeight = FontWeight.SemiBold,
                            color = c.label
                        )
                        TextAction(
                            text = if (selectedIds.size == filteredRecords.size && filteredRecords.isNotEmpty()) {
                                "Deselect All"
                            } else {
                                "Select All"
                            },
                            onClick = {
                                selectedIds = if (selectedIds.size == filteredRecords.size) {
                                    emptySet()
                                } else {
                                    filteredRecords.map { it.id }.toSet()
                                }
                            }
                        )
                    }

                    Hairline()

                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(2.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        IconButton(
                            onClick = {
                                onBatchFavorite(selectedIds, true)
                                isSelectionMode = false
                                selectedIds = emptySet()
                            },
                            enabled = selectedIds.isNotEmpty(),
                            modifier = Modifier.size(48.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.FavoriteBorder,
                                contentDescription = "Favorite selected",
                                tint = if (selectedIds.isNotEmpty()) c.accent else c.labelTertiary
                            )
                        }
                        IconButton(
                            onClick = {
                                onBatchMerge(selectedIds)
                                isSelectionMode = false
                                selectedIds = emptySet()
                            },
                            enabled = selectedIds.size >= 2,
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("batch_merge_button")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.CallMerge,
                                contentDescription = "Merge selected tracks",
                                tint = if (selectedIds.size >= 2) c.accent else c.labelTertiary
                            )
                        }
                        IconButton(
                            onClick = { showBatchPlaylistDialog = true },
                            enabled = selectedIds.isNotEmpty(),
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("batch_add_playlist_button")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.PlaylistAdd,
                                contentDescription = "Add selected to playlist",
                                tint = if (selectedIds.isNotEmpty()) c.accent else c.labelTertiary
                            )
                        }
                        IconButton(
                            onClick = { showBatchTagDialog = true },
                            enabled = selectedIds.isNotEmpty(),
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("batch_tag_collection_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.CreateNewFolder,
                                contentDescription = "Move to collection or batch edit tags",
                                tint = if (selectedIds.isNotEmpty()) c.accent else c.labelTertiary
                            )
                        }
                        IconButton(
                            onClick = {
                                onBatchShareZip(selectedIds)
                                isSelectionMode = false
                                selectedIds = emptySet()
                            },
                            enabled = selectedIds.isNotEmpty(),
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("batch_zip_share_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Archive,
                                contentDescription = "Share selected as ZIP",
                                tint = if (selectedIds.isNotEmpty()) c.accent else c.labelTertiary
                            )
                        }
                        IconButton(
                            onClick = {
                                onBatchExportToMusic(selectedIds)
                                isSelectionMode = false
                                selectedIds = emptySet()
                            },
                            enabled = selectedIds.isNotEmpty(),
                            modifier = Modifier.size(48.dp)
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.DriveFileMove,
                                contentDescription = "Export selected to Music",
                                tint = if (selectedIds.isNotEmpty()) c.accent else c.labelTertiary
                            )
                        }
                        IconButton(
                            onClick = {
                                onBatchDelete(selectedIds)
                                isSelectionMode = false
                                selectedIds = emptySet()
                            },
                            enabled = selectedIds.isNotEmpty(),
                            modifier = Modifier.size(48.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.DeleteOutline,
                                contentDescription = "Delete selected",
                                tint = if (selectedIds.isNotEmpty()) c.danger else c.labelTertiary
                            )
                        }
                    }
                }
            }
        }

        // One-Tap Duplicate Cleanup Strip
        AnimatedVisibility(visible = duplicateIds.isNotEmpty() && !isSelectionMode) {
            GroupedCard(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 10.dp)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.CleaningServices,
                        contentDescription = null,
                        tint = c.accent,
                        modifier = Modifier.size(18.dp)
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "${duplicateIds.size} Duplicate Track${if (duplicateIds.size == 1) "" else "s"} Found",
                            style = StudioType.subhead,
                            fontWeight = FontWeight.SemiBold,
                            color = c.label
                        )
                        Text(
                            text = "Reclaim ${AudioRepository.formatFileSize(duplicateReclaimableBytes)} • Keeps highest quality",
                            style = StudioType.caption,
                            color = c.labelSecondary
                        )
                    }
                    Box(
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .clip(Studio.pill)
                            .background(c.accent)
                            .clickable(onClick = onCleanDuplicates)
                            .padding(horizontal = 16.dp, vertical = 12.dp)
                            .testTag("clean_duplicates_button"),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "Clean",
                            style = StudioType.caption,
                            fontWeight = FontWeight.SemiBold,
                            color = Color.White
                        )
                    }
                }
            }
        }

        AnimatedVisibility(visible = aiBusyTrackId != null || aiQueuedTrackIds.isNotEmpty()) {
            GroupedCard(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 12.dp)
                    .testTag("library_ai_banner")
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        strokeWidth = 2.dp,
                        color = c.accent
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = aiStatusMessage?.takeIf { it.isNotBlank() } ?: "Gemini AI processing...",
                            style = StudioType.subhead,
                            color = c.label,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (aiQueuedTrackIds.isNotEmpty()) {
                            Text(
                                text = "${aiQueuedTrackIds.size} track${if (aiQueuedTrackIds.size == 1) "" else "s"} queued in background",
                                style = StudioType.caption,
                                color = c.labelSecondary
                            )
                        }
                    }
                    TextAction(
                        text = "Cancel",
                        onClick = onCancelAi,
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("library_ai_cancel_button")
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        val hasActiveFilter = searchQuery.isNotBlank() ||
            selectedFilter != LibraryFilter.ALL ||
            selectedFormatFilter != null ||
            selectedCollectionFilter != null

        if (hasActiveFilter && selectedFilter != LibraryFilter.PLAYLISTS && records.isNotEmpty() && filteredRecords.isNotEmpty()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "${filteredRecords.size} of ${records.size} tracks",
                    style = StudioType.caption,
                    color = c.labelSecondary
                )
                TextAction(
                    text = "Reset Filters",
                    onClick = {
                        searchQuery = ""
                        selectedFilter = LibraryFilter.ALL
                        selectedFormatFilter = null
                        selectedCollectionFilter = null
                    },
                    modifier = Modifier.testTag("library_reset_filters_inline")
                )
            }
        }

        if (selectedFilter == LibraryFilter.PLAYLISTS && selectedFormatFilter == null && selectedCollectionFilter == null) {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                contentPadding = PaddingValues(bottom = bottomClearance + 20.dp)
            ) {
                item {
                    SecondaryButton(
                        text = "New Playlist",
                        icon = Icons.Default.Add,
                        onClick = { showNewPlaylistDialog = true },
                        modifier = Modifier.testTag("create_playlist_button")
                    )
                }
                if (playlists.isEmpty()) {
                    item {
                        GroupedCard {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(24.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.QueueMusic,
                                    contentDescription = null,
                                    tint = c.accent,
                                    modifier = Modifier.size(32.dp)
                                )
                                Text("No Playlists Yet", style = StudioType.headline, color = c.label)
                                Text(
                                    text = "Create custom playlists to group lectures, podcasts, or music extracts.",
                                    style = StudioType.subhead,
                                    color = c.labelSecondary,
                                    textAlign = TextAlign.Center
                                )
                            }
                        }
                    }
                } else {
                    items(playlists, key = { "pl_${it.playlist.id}" }) { plWithTracks ->
                        GroupedCard(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { activePlaylistId = plWithTracks.playlist.id }
                                .testTag("playlist_card_${plWithTracks.playlist.id}")
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(48.dp)
                                        .clip(RoundedCornerShape(14.dp))
                                        .background(c.accentSoft),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Filled.QueueMusic,
                                        contentDescription = null,
                                        tint = c.accent
                                    )
                                }
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = plWithTracks.playlist.name,
                                        style = StudioType.headline,
                                        color = c.label,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = "${plWithTracks.tracks.size} track${if (plWithTracks.tracks.size == 1) "" else "s"} • ${AudioRepository.formatDuration(plWithTracks.totalDurationMs)}",
                                        style = StudioType.caption,
                                        color = c.labelSecondary
                                    )
                                }
                                IconButton(
                                    onClick = { onPlayPlaylist(plWithTracks) },
                                    modifier = Modifier.size(48.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.PlayArrow,
                                        contentDescription = "Play playlist",
                                        tint = c.accent
                                    )
                                }
                            }
                        }
                    }
                }
            }
        } else if (filteredRecords.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(bottom = bottomClearance)
                    .verticalScroll(rememberScrollState()),
                contentAlignment = Alignment.Center
            ) {
                GroupedCard(
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 440.dp)
                        .padding(vertical = 12.dp),
                    elevated = true
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(20.dp)
                    ) {
                        if (records.isEmpty()) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(164.dp)
                                    .clip(RoundedCornerShape(16.dp))
                                    .border(0.75.dp, c.glassStroke, RoundedCornerShape(16.dp))
                            ) {
                                Image(
                                    painter = painterResource(id = R.drawable.img_empty_library_vinyl),
                                    contentDescription = "Empty audio library vinyl illustration",
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize()
                                )
                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .background(
                                            Brush.verticalGradient(
                                                colors = listOf(
                                                    Color.Transparent,
                                                    c.background.copy(alpha = if (c.isDark) 0.40f else 0.10f)
                                                )
                                            )
                                        )
                                )
                            }
                        } else {
                            Box(
                                modifier = Modifier
                                    .size(64.dp)
                                    .clip(CircleShape)
                                    .background(c.accentSoft)
                                    .border(0.75.dp, c.accent.copy(alpha = 0.30f), CircleShape),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Audiotrack,
                                    contentDescription = null,
                                    tint = c.accent,
                                    modifier = Modifier.size(28.dp)
                                )
                            }
                        }
                        Text(
                            text = if (records.isEmpty()) "No Audio Tracks Yet" else "No Matching Tracks",
                            style = StudioType.title,
                            color = c.label,
                            textAlign = TextAlign.Center
                        )
                        Text(
                            text = if (records.isEmpty()) {
                                "Convert a video or load a sample clip in the Convert tab to build your library."
                            } else {
                                "Try clearing your search query or resetting active filter chips."
                            },
                            style = StudioType.subhead,
                            color = c.labelSecondary,
                            textAlign = TextAlign.Center
                        )
                        if (records.isEmpty()) {
                            PrimaryButton(
                                text = "Go to Converter",
                                onClick = onNavigateToConvert
                            )
                        } else {
                            SecondaryButton(
                                text = "Reset All Filters",
                                onClick = {
                                    searchQuery = ""
                                    selectedFilter = LibraryFilter.ALL
                                    selectedFormatFilter = null
                                    selectedCollectionFilter = null
                                },
                                modifier = Modifier.testTag("library_reset_filters_button")
                            )
                        }
                    }
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                contentPadding = PaddingValues(bottom = bottomClearance + 20.dp)
            ) {
                items(filteredRecords, key = { it.id }) { record ->
                    val isThisCurrent = record.id == currentlyPlayingId
                    val isThisPlaying = isThisCurrent && isPlaying
                    val isSelected = record.id in selectedIds
                    var menuExpanded by remember { mutableStateOf(false) }

                    val isDetailFocused = record.id == selectedRecordId
                    GroupedCard(
                        accentTint = if (isThisCurrent) c.accent else null,
                        elevated = isThisCurrent,
                        modifier = Modifier
                            .fillMaxWidth()
                            .then(
                                if (isDetailFocused) {
                                    Modifier.border(1.5.dp, c.accent, Studio.cardShape)
                                } else Modifier
                            )
                            .semantics {
                                contentDescription = "${record.title}, ${record.format.uppercase()}, ${AudioRepository.formatDuration(record.durationMs)}"
                            }
                            .clickable {
                                if (isSelectionMode) {
                                    selectedIds = if (isSelected) selectedIds - record.id else selectedIds + record.id
                                } else {
                                    onSelectRecord(record)
                                }
                            }
                            .testTag("audio_card_${record.id}")
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                if (isSelectionMode) {
                                    Checkbox(
                                        checked = isSelected,
                                        onCheckedChange = { checked ->
                                            selectedIds = if (checked) selectedIds + record.id else selectedIds - record.id
                                        },
                                        colors = CheckboxDefaults.colors(
                                            checkedColor = c.accent,
                                            uncheckedColor = c.labelSecondary
                                        )
                                    )
                                } else {
                                    Box(
                                        modifier = Modifier
                                            .size(48.dp)
                                            .clip(RoundedCornerShape(14.dp))
                                            .clickable { onTogglePlay(record) }
                                            .testTag("library_play_${record.id}"),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        AlbumCoverArt(
                                            albumArtUri = record.albumArtUri,
                                            title = record.title,
                                            size = 48.dp,
                                            cornerRadius = 14.dp
                                        )
                                        Box(
                                            modifier = Modifier
                                                .fillMaxSize()
                                                .background(
                                                    if (isThisPlaying) c.accent.copy(alpha = 0.72f)
                                                    else Color.Black.copy(alpha = 0.36f)
                                                ),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Icon(
                                                imageVector = if (isThisPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                                                contentDescription = if (isThisPlaying) "Pause" else "Play",
                                                tint = Color.White,
                                                modifier = Modifier.size(22.dp)
                                            )
                                        }
                                    }
                                }

                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Text(
                                        text = record.title,
                                        style = StudioType.headline,
                                        color = c.label,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    FlowRow(
                                        verticalArrangement = Arrangement.spacedBy(4.dp),
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(6.dp))
                                                .background(c.accentSoft)
                                                .padding(horizontal = 6.dp, vertical = 2.dp)
                                        ) {
                                            Text(
                                                text = record.format.uppercase(),
                                                style = StudioType.mono,
                                                fontSize = 10.sp,
                                                fontWeight = FontWeight.Medium,
                                                color = c.accent
                                            )
                                        }
                                        Text(
                                            text = AudioRepository.formatDuration(record.durationMs),
                                            style = StudioType.mono,
                                            color = c.labelSecondary
                                        )
                                        Text(
                                            text = "• ${AudioRepository.formatFileSize(record.fileSizeBytes)}",
                                            style = StudioType.mono,
                                            color = c.labelSecondary
                                        )
                                        if (record.collectionName.isNotBlank()) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(2.dp)
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Default.Folder,
                                                    contentDescription = null,
                                                    tint = c.accent,
                                                    modifier = Modifier.size(11.dp)
                                                )
                                                Text(
                                                    text = record.collectionName,
                                                    style = StudioType.caption,
                                                    color = c.accent,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                        }
                                    }

                                    val isAiBusy = record.id == aiBusyTrackId
                                    val isAiQueued = !isAiBusy && (record.id in aiQueuedTrackIds)
                                    val hasSrt = record.transcriptText.isNotBlank()
                                    val hasLrc = record.lyricsText.isNotBlank()
                                    val hasAiSummary = record.aiSummary.isNotBlank() || record.smartTagList.isNotEmpty()
                                    if (isAiBusy || isAiQueued || hasSrt || hasLrc || hasAiSummary) {
                                        FlowRow(
                                            verticalArrangement = Arrangement.spacedBy(4.dp),
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            if (isAiBusy) {
                                                Row(
                                                    modifier = Modifier
                                                        .clip(RoundedCornerShape(6.dp))
                                                        .background(c.accentSoft)
                                                        .padding(horizontal = 6.dp, vertical = 2.dp)
                                                        .testTag("library_ai_busy_${record.id}"),
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                                ) {
                                                    CircularProgressIndicator(
                                                        modifier = Modifier.size(10.dp),
                                                        strokeWidth = 1.5.dp,
                                                        color = c.accent
                                                    )
                                                    Text(
                                                        text = "Gemini AI...",
                                                        style = StudioType.mono,
                                                        fontSize = 10.sp,
                                                        fontWeight = FontWeight.SemiBold,
                                                        color = c.accent
                                                    )
                                                }
                                            } else if (isAiQueued) {
                                                Box(
                                                    modifier = Modifier
                                                        .clip(RoundedCornerShape(6.dp))
                                                        .background(c.surface)
                                                        .border(0.75.dp, c.separator, RoundedCornerShape(6.dp))
                                                        .padding(horizontal = 6.dp, vertical = 2.dp)
                                                        .testTag("library_ai_queued_${record.id}")
                                                ) {
                                                    Text(
                                                        text = "AI Queued",
                                                        style = StudioType.mono,
                                                        fontSize = 10.sp,
                                                        color = c.labelSecondary
                                                    )
                                                }
                                            }
                                            if (hasSrt) {
                                                Box(
                                                    modifier = Modifier
                                                        .clip(RoundedCornerShape(6.dp))
                                                        .background(c.success.copy(alpha = 0.14f))
                                                        .padding(horizontal = 6.dp, vertical = 2.dp)
                                                ) {
                                                    Text(
                                                        text = "SRT",
                                                        style = StudioType.mono,
                                                        fontSize = 10.sp,
                                                        fontWeight = FontWeight.Medium,
                                                        color = c.success
                                                    )
                                                }
                                            }
                                            if (hasLrc) {
                                                Box(
                                                    modifier = Modifier
                                                        .clip(RoundedCornerShape(6.dp))
                                                        .background(c.success.copy(alpha = 0.14f))
                                                        .padding(horizontal = 6.dp, vertical = 2.dp)
                                                ) {
                                                    Text(
                                                        text = "LRC",
                                                        style = StudioType.mono,
                                                        fontSize = 10.sp,
                                                        fontWeight = FontWeight.Medium,
                                                        color = c.success
                                                    )
                                                }
                                            }
                                            if (hasAiSummary) {
                                                Row(
                                                    modifier = Modifier
                                                        .clip(RoundedCornerShape(6.dp))
                                                        .background(c.accentSoft)
                                                        .padding(horizontal = 6.dp, vertical = 2.dp),
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(3.dp)
                                                ) {
                                                    Icon(
                                                        imageVector = Icons.Default.AutoAwesome,
                                                        contentDescription = null,
                                                        tint = c.accent,
                                                        modifier = Modifier.size(10.dp)
                                                    )
                                                    Text(
                                                        text = "AI",
                                                        style = StudioType.mono,
                                                        fontSize = 10.sp,
                                                        fontWeight = FontWeight.Medium,
                                                        color = c.accent
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }

                                if (!isSelectionMode) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        IconButton(
                                            onClick = { onToggleFavorite(record, !record.favorite) },
                                            modifier = Modifier.size(48.dp)
                                        ) {
                                            Icon(
                                                imageVector = if (record.favorite) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                                                contentDescription = if (record.favorite) "Remove from Favorites" else "Add to Favorites",
                                                tint = if (record.favorite) c.danger else c.labelTertiary,
                                                modifier = Modifier.size(20.dp)
                                            )
                                        }

                                        Box {
                                            IconButton(
                                                onClick = { menuExpanded = true },
                                                modifier = Modifier.size(48.dp)
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Default.MoreVert,
                                                    contentDescription = "Track actions",
                                                    tint = c.labelSecondary,
                                                    modifier = Modifier.size(20.dp)
                                                )
                                            }
                                            DropdownMenu(
                                                expanded = menuExpanded,
                                                onDismissRequest = { menuExpanded = false },
                                                containerColor = c.surfaceElevated
                                            ) {
                                                DropdownMenuItem(
                                                    text = { Text("Play Next", style = StudioType.subhead, color = c.label) },
                                                    leadingIcon = { Icon(Icons.AutoMirrored.Filled.PlaylistPlay, null, tint = c.accent) },
                                                    onClick = {
                                                        menuExpanded = false
                                                        onPlayNext(record)
                                                    }
                                                )
                                                DropdownMenuItem(
                                                    text = { Text("Add to Queue", style = StudioType.subhead, color = c.label) },
                                                    leadingIcon = { Icon(Icons.Default.Queue, null, tint = c.accent) },
                                                    onClick = {
                                                        menuExpanded = false
                                                        onAddToQueue(record)
                                                    }
                                                )
                                                DropdownMenuItem(
                                                    text = { Text("Share Audio", style = StudioType.subhead, color = c.label) },
                                                    leadingIcon = { Icon(Icons.Default.Share, null, tint = c.accent) },
                                                    onClick = {
                                                        menuExpanded = false
                                                        onShare(record)
                                                    }
                                                )
                                                DropdownMenuItem(
                                                    text = { Text("Export to Music", style = StudioType.subhead, color = c.label) },
                                                    leadingIcon = { Icon(Icons.AutoMirrored.Filled.DriveFileMove, null, tint = c.accent) },
                                                    onClick = {
                                                        menuExpanded = false
                                                        onExportToMusic(record)
                                                    }
                                                )
                                                DropdownMenuItem(
                                                    text = { Text("Delete", style = StudioType.subhead, color = c.danger) },
                                                    leadingIcon = { Icon(Icons.Default.DeleteOutline, null, tint = c.danger) },
                                                    onClick = {
                                                        menuExpanded = false
                                                        onDelete(record)
                                                    }
                                                )
                                            }
                                        }
                                    }
                                }
                            }

                            if (isThisCurrent && playbackProgress > 0f) {
                                StudioProgress(fraction = playbackProgress)
                            }
                        }
                    }
                }
            }
        }
    }

    if (showBatchTagDialog && selectedIds.isNotEmpty()) {
        BatchCollectionTagDialog(
            selectedCount = selectedIds.size,
            existingCollections = availableCollections,
            onConfirm = { collectionName, artist, album, genre ->
                onBatchTagAndCollection(selectedIds, collectionName, artist, album, genre)
                showBatchTagDialog = false
                isSelectionMode = false
                selectedIds = emptySet()
            },
            onDismiss = { showBatchTagDialog = false }
        )
    }

    if (showBatchPlaylistDialog && selectedIds.isNotEmpty()) {
        AddToPlaylistDialog(
            playlists = playlists,
            selectedTrackCount = selectedIds.size,
            onPickPlaylist = { plId ->
                onAddTracksToPlaylist(plId, selectedIds.toList())
                showBatchPlaylistDialog = false
                isSelectionMode = false
                selectedIds = emptySet()
            },
            onCreateNewWithTracks = { newName ->
                onCreatePlaylist(newName, "", selectedIds.toList())
                showBatchPlaylistDialog = false
                isSelectionMode = false
                selectedIds = emptySet()
            },
            onDismiss = { showBatchPlaylistDialog = false }
        )
    }

    if (showNewPlaylistDialog) {
        PlaylistEditorDialog(
            onConfirm = { name, desc ->
                onCreatePlaylist(name, desc, emptyList())
                showNewPlaylistDialog = false
            },
            onDismiss = { showNewPlaylistDialog = false }
        )
    }

    val activePlaylist = activePlaylistId?.let { id -> playlists.firstOrNull { it.playlist.id == id } }
    if (activePlaylist != null) {
        PlaylistDetailSheet(
            playlistWithTracks = activePlaylist,
            allLibraryRecords = records,
            onPlayAll = { onPlayPlaylist(activePlaylist) },
            onPlayTrack = onTogglePlay,
            onMoveTrack = { from, to -> onMoveTrackInPlaylist(activePlaylist.playlist.id, from, to) },
            onRemoveTrack = { recId -> onRemoveTrackFromPlaylist(activePlaylist.playlist.id, recId) },
            onAddTracks = { ids -> onAddTracksToPlaylist(activePlaylist.playlist.id, ids) },
            onRenamePlaylist = onRenamePlaylist,
            onDeletePlaylist = {
                activePlaylistId = null
                onDeletePlaylist(activePlaylist.playlist.id)
            },
            onDismiss = { activePlaylistId = null }
        )
    }
}

@Composable
private fun BatchCollectionTagDialog(
    selectedCount: Int,
    existingCollections: List<String>,
    onConfirm: (collectionName: String, artist: String, album: String, genre: String) -> Unit,
    onDismiss: () -> Unit
) {
    val c = Studio.colors
    var collectionName by remember { mutableStateOf("") }
    var artist by remember { mutableStateOf("") }
    var album by remember { mutableStateOf("") }
    var genre by remember { mutableStateOf("") }
    val fieldColors = studioTextFieldColors()

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = c.surfaceElevated,
        shape = Studio.cardShape,
        title = {
            Text(
                text = "Collection & Tags ($selectedCount tracks)",
                style = StudioType.title,
                color = c.label
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .imePadding(),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "Leave any field blank to keep existing values.",
                    style = StudioType.footnote,
                    color = c.labelSecondary
                )
                OutlinedTextField(
                    value = collectionName,
                    onValueChange = { collectionName = it },
                    label = { Text("Collection / Folder Name") },
                    placeholder = { Text("e.g. Podcasts, Lectures, Demos") },
                    singleLine = true,
                    colors = fieldColors,
                    modifier = Modifier.fillMaxWidth()
                )
                if (existingCollections.isNotEmpty()) {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(existingCollections, key = { it }) { existing ->
                            StudioFilterChip(
                                label = existing,
                                selected = collectionName == existing,
                                onClick = { collectionName = existing }
                            )
                        }
                    }
                }
                OutlinedTextField(
                    value = artist,
                    onValueChange = { artist = it },
                    label = { Text("Artist (optional)") },
                    singleLine = true,
                    colors = fieldColors,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = album,
                        onValueChange = { album = it },
                        label = { Text("Album") },
                        singleLine = true,
                        colors = fieldColors,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = genre,
                        onValueChange = { genre = it },
                        label = { Text("Genre") },
                        singleLine = true,
                        colors = fieldColors,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = { onConfirm(collectionName, artist, album, genre) },
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("batch_tag_apply_button")
            ) {
                Text("Apply", style = StudioType.headline, color = c.accent)
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.heightIn(min = 48.dp)
            ) {
                Text("Cancel", style = StudioType.subhead, color = c.labelSecondary)
            }
        }
    )
}
