package com.example.ui.library

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.CallMerge
import androidx.compose.material.icons.automirrored.filled.CompareArrows
import androidx.compose.material.icons.automirrored.filled.DriveFileMove
import androidx.compose.material.icons.automirrored.filled.PlaylistAdd
import androidx.compose.material.icons.filled.Archive
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.CleaningServices
import androidx.compose.material.icons.filled.ContentCut
import androidx.compose.material.icons.filled.CreateNewFolder
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.MovieCreation
import androidx.compose.material.icons.filled.RssFeed
import androidx.compose.material.icons.filled.Transform
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.AudioRepository
import com.example.ui.components.GroupedCard
import com.example.ui.components.Hairline
import com.example.ui.components.StudioFilterChip
import com.example.ui.components.TextAction
import com.example.ui.theme.Studio
import com.example.ui.theme.StudioType

@Composable
internal fun LibraryFilterChipsRow(
    filterCounts: Map<LibraryFilter, Int>,
    selectedFilter: LibraryFilter,
    selectedFormatFilter: String?,
    selectedCollectionFilter: String?,
    availableCollections: List<String>,
    collectionCounts: Map<String, Int>,
    availableFormats: List<String>,
    formatCounts: Map<String, Int>,
    onSelectFilter: (LibraryFilter) -> Unit,
    onToggleCollection: (String) -> Unit,
    onToggleFormat: (String) -> Unit,
    availableVersionTags: List<String> = emptyList(),
    versionTagCounts: Map<String, Int> = emptyMap(),
    selectedVersionFilter: String? = null,
    onToggleVersionFilter: (String) -> Unit = {}
) {
    val showPlaylists = com.example.ui.theme.LocalStudioCustomization.current.showLibraryPlaylistStrip
    LazyRow(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        val visibleFilters = LibraryFilter.entries.filter { filter ->
            when (filter) {
                LibraryFilter.PLAYLISTS -> showPlaylists || selectedFilter == filter
                LibraryFilter.PEAK_HOT -> (filterCounts[filter] ?: 0) > 0 || selectedFilter == filter
                LibraryFilter.LOSSLESS -> (filterCounts[filter] ?: 0) > 0 || selectedFilter == filter
                else -> true
            }
        }
        items(visibleFilters, key = { it.name }) { filter ->
            StudioFilterChip(
                label = filter.label,
                count = filterCounts[filter] ?: 0,
                selected = selectedFilter == filter && selectedFormatFilter == null && selectedCollectionFilter == null,
                onClick = { onSelectFilter(filter) },
                modifier = Modifier.testTag("filter_${filter.name.lowercase()}")
            )
        }
        if (availableCollections.isNotEmpty()) {
            items(availableCollections, key = { "col_$it" }) { colName ->
                StudioFilterChip(
                    label = colName,
                    count = collectionCounts[colName] ?: 0,
                    selected = selectedCollectionFilter == colName,
                    onClick = { onToggleCollection(colName) },
                    modifier = Modifier.testTag("filter_collection_$colName")
                )
            }
        }
        if (availableFormats.size > 1) {
            items(availableFormats, key = { "fmt_$it" }) { fmt ->
                StudioFilterChip(
                    label = fmt,
                    count = formatCounts[fmt] ?: 0,
                    selected = selectedFormatFilter == fmt,
                    onClick = { onToggleFormat(fmt) },
                    modifier = Modifier.testTag("filter_format_$fmt")
                )
            }
        }
        if (availableVersionTags.isNotEmpty()) {
            items(availableVersionTags, key = { "ver_$it" }) { tag ->
                StudioFilterChip(
                    label = tag,
                    count = versionTagCounts[tag] ?: 0,
                    selected = selectedVersionFilter == tag,
                    onClick = { onToggleVersionFilter(tag) },
                    modifier = Modifier.testTag("filter_version_${tag.lowercase().replace(" ", "_")}")
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun LibrarySelectionToolbar(
    visible: Boolean,
    selectedIds: Set<Long>,
    filteredIds: Set<Long>,
    onToggleSelectAll: () -> Unit,
    onBatchFavorite: () -> Unit,
    onBatchMerge: () -> Unit,
    onOpenBatchPlaylist: () -> Unit,
    onOpenBatchTag: () -> Unit,
    onOpenBatchCleanup: () -> Unit = {},
    onBatchShareZip: () -> Unit,
    onBatchExportToMusic: () -> Unit,
    onBatchDelete: () -> Unit,
    onBatchSplit: () -> Unit = {},
    onBatchAudiograms: () -> Unit = {},
    onBatchTranscode: () -> Unit = {},
    onBatchCompare: () -> Unit = {},
    onBatchExportRss: () -> Unit = {}
) {
    val c = Studio.colors
    AnimatedVisibility(visible = visible) {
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
                        text = if (selectedIds.size == filteredIds.size && filteredIds.isNotEmpty()) {
                            "Deselect All"
                        } else {
                            "Select All"
                        },
                        onClick = onToggleSelectAll
                    )
                }

                Hairline()

                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    IconButton(
                        onClick = onBatchFavorite,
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
                        onClick = onBatchMerge,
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
                        onClick = onBatchSplit,
                        enabled = selectedIds.isNotEmpty(),
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("batch_split_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.ContentCut,
                            contentDescription = "Auto-split selected tracks by silence",
                            tint = if (selectedIds.isNotEmpty()) c.accent else c.labelTertiary
                        )
                    }
                    IconButton(
                        onClick = onBatchAudiograms,
                        enabled = selectedIds.isNotEmpty(),
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("batch_audiograms_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.MovieCreation,
                            contentDescription = "Render audiogram videos for selected tracks",
                            tint = if (selectedIds.isNotEmpty()) c.accent else c.labelTertiary
                        )
                    }
                    IconButton(
                        onClick = onBatchTranscode,
                        enabled = selectedIds.isNotEmpty(),
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("batch_transcode_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Transform,
                            contentDescription = "Batch convert and normalize selected tracks",
                            tint = if (selectedIds.isNotEmpty()) c.accent else c.labelTertiary
                        )
                    }
                    IconButton(
                        onClick = onBatchCompare,
                        enabled = selectedIds.size == 2,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("batch_compare_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.CompareArrows,
                            contentDescription = "Compare two selected tracks side by side",
                            tint = if (selectedIds.size == 2) c.accent else c.labelTertiary
                        )
                    }
                    IconButton(
                        onClick = onBatchExportRss,
                        enabled = selectedIds.isNotEmpty(),
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("batch_rss_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.RssFeed,
                            contentDescription = "Export selected tracks as podcast RSS feed",
                            tint = if (selectedIds.isNotEmpty()) c.accent else c.labelTertiary
                        )
                    }
                    IconButton(
                        onClick = onOpenBatchPlaylist,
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
                        onClick = onOpenBatchTag,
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
                        onClick = onOpenBatchCleanup,
                        enabled = selectedIds.isNotEmpty(),
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("batch_cleanup_wizard_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.AutoFixHigh,
                            contentDescription = "Batch rename and tag cleanup wizard",
                            tint = if (selectedIds.isNotEmpty()) c.accent else c.labelTertiary
                        )
                    }
                    IconButton(
                        onClick = onBatchShareZip,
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
                        onClick = onBatchExportToMusic,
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
                        onClick = onBatchDelete,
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
}

@Composable
internal fun LibraryDuplicateBanner(
    visible: Boolean,
    duplicateCount: Int,
    reclaimableBytes: Long,
    onCleanDuplicates: () -> Unit
) {
    val c = Studio.colors
    AnimatedVisibility(visible = visible) {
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
                        text = "$duplicateCount Duplicate Track${if (duplicateCount == 1) "" else "s"} Found",
                        style = StudioType.subhead,
                        fontWeight = FontWeight.SemiBold,
                        color = c.label
                    )
                    Text(
                        text = "Reclaim ${AudioRepository.formatFileSize(reclaimableBytes)} • Keeps highest quality",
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
                        color = Studio.onAccent
                    )
                }
            }
        }
    }
}

@Composable
internal fun LibraryNearDuplicateBanner(
    visible: Boolean,
    pairCount: Int,
    similarityPct: Int,
    onCompareTopPair: () -> Unit,
    onDismiss: () -> Unit
) {
    val c = Studio.colors
    AnimatedVisibility(visible = visible) {
        GroupedCard(
            accentTint = c.accent,
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 10.dp)
                .testTag("near_duplicates_banner")
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.CompareArrows,
                    contentDescription = null,
                    tint = c.accent,
                    modifier = Modifier.size(18.dp)
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "$pairCount Near-Duplicate Pair${if (pairCount == 1) "" else "s"}",
                        style = StudioType.subhead,
                        fontWeight = FontWeight.SemiBold,
                        color = c.label
                    )
                    Text(
                        text = "Top match $similarityPct% waveform similarity",
                        style = StudioType.caption,
                        color = c.labelSecondary
                    )
                }
                TextAction(
                    text = "Hide",
                    onClick = onDismiss,
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("near_duplicates_dismiss_button")
                )
                Box(
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .clip(Studio.pill)
                        .background(c.accent)
                        .clickable(onClick = onCompareTopPair)
                        .padding(horizontal = 14.dp, vertical = 12.dp)
                        .testTag("near_duplicates_compare_button"),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "Compare",
                        style = StudioType.caption,
                        fontWeight = FontWeight.SemiBold,
                        color = Studio.onAccent
                    )
                }
            }
        }
    }
}

@Composable
internal fun LibraryMissingFilesBanner(
    visible: Boolean,
    missingCount: Int,
    onRemoveMissing: () -> Unit,
    onDismiss: () -> Unit
) {
    val c = Studio.colors
    AnimatedVisibility(visible = visible) {
        GroupedCard(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 12.dp)
                .testTag("missing_files_banner")
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "$missingCount missing audio file${if (missingCount == 1) "" else "s"}",
                        style = StudioType.subhead,
                        fontWeight = FontWeight.SemiBold,
                        color = c.warning
                    )
                    Text(
                        text = "Entries point to files removed or empty on disk.",
                        style = StudioType.caption,
                        color = c.labelSecondary
                    )
                }
                TextAction(
                    text = "Hide",
                    onClick = onDismiss,
                    modifier = Modifier.heightIn(min = 48.dp)
                )
                Box(
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .clip(Studio.pill)
                        .background(c.danger)
                        .clickable(onClick = onRemoveMissing)
                        .padding(horizontal = 14.dp, vertical = 12.dp)
                        .testTag("missing_files_remove_btn"),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "Remove",
                        style = StudioType.caption,
                        fontWeight = FontWeight.SemiBold,
                        color = Color.White
                    )
                }
            }
        }
    }
}

@Composable
internal fun LibraryAiBanner(
    visible: Boolean,
    aiStatusMessage: String?,
    queuedCount: Int,
    onCancelAi: () -> Unit
) {
    val c = Studio.colors
    AnimatedVisibility(visible = visible) {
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
                    if (queuedCount > 0) {
                        Text(
                            text = "$queuedCount track${if (queuedCount == 1) "" else "s"} queued in background",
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
}

@Composable
internal fun LibraryActiveFilterStatusRow(
    filteredCount: Int,
    totalCount: Int,
    onResetFilters: () -> Unit
) {
    val c = Studio.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = "$filteredCount of $totalCount tracks",
            style = StudioType.caption,
            color = c.labelSecondary
        )
        TextAction(
            text = "Reset Filters",
            onClick = onResetFilters,
            modifier = Modifier.testTag("library_reset_filters_inline")
        )
    }
}
