package com.example.ui.library

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.EditNote
import androidx.compose.material.icons.filled.Lyrics
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Subtitles
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.AudioEntity
import com.example.data.PlaylistEntity
import com.example.data.PlaylistWithTracks
import com.example.search.SearchScope
import com.example.search.TranscriptMatchSource
import com.example.search.TranscriptSearchMatch
import com.example.text.ShowNotesBuilder
import com.example.ui.theme.Studio
import com.example.ui.theme.StudioType

@Composable
internal fun SearchScopePillsRow(
    scope: SearchScope,
    onSelectScope: (SearchScope) -> Unit,
    modifier: Modifier = Modifier
) {
    val c = Studio.colors
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        SearchScope.entries.forEach { item ->
            val selected = item == scope
            Box(
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .clip(Studio.pill)
                    .background(if (selected) c.accent else c.surfaceElevated)
                    .border(0.75.dp, if (selected) c.accent else c.separator, Studio.pill)
                    .clickable { onSelectScope(item) }
                    .padding(horizontal = 14.dp, vertical = 10.dp)
                    .testTag("search_scope_${item.name.lowercase()}"),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = item.label,
                    style = StudioType.caption,
                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                    color = if (selected) Studio.onAccent else c.label
                )
            }
        }
    }
}

@Composable
internal fun LibraryGlobalSearchResultsList(
    matches: List<TranscriptSearchMatch>,
    query: String,
    bottomClearance: Dp,
    onSelectMatch: (TranscriptSearchMatch) -> Unit,
    modifier: Modifier = Modifier
) {
    val c = Studio.colors
    if (matches.isEmpty()) {
        Box(
            modifier = modifier
                .fillMaxSize()
                .padding(bottom = bottomClearance + 24.dp),
            contentAlignment = Alignment.Center
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = "No matches in transcripts or library",
                    style = StudioType.headline,
                    color = c.label
                )
                Text(
                    text = "Try searching another phrase for \"$query\"",
                    style = StudioType.caption,
                    color = c.labelSecondary
                )
            }
        }
        return
    }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .testTag("global_search_results_list"),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        contentPadding = PaddingValues(top = 8.dp, bottom = bottomClearance + 20.dp)
    ) {
        items(
            items = matches,
            key = { "${it.recordId}_${it.source.name}_${it.timestampMs ?: -1L}_${it.snippet.hashCode()}" }
        ) { match ->
            val icon = when (match.source) {
                TranscriptMatchSource.TITLE -> Icons.Default.MusicNote
                TranscriptMatchSource.SUMMARY -> Icons.Default.Description
                TranscriptMatchSource.TRANSCRIPT -> Icons.Default.Subtitles
                TranscriptMatchSource.LYRICS -> Icons.Default.Lyrics
                TranscriptMatchSource.BOOKMARK -> Icons.Default.Bookmark
                TranscriptMatchSource.NOTES -> Icons.Default.EditNote
            }
            val annotated = buildAnnotatedString {
                append(match.snippet)
                if (match.highlightStart in 0 until match.highlightEnd && match.highlightEnd <= match.snippet.length) {
                    addStyle(
                        SpanStyle(
                            background = c.accent.copy(alpha = 0.24f),
                            color = c.accent,
                            fontWeight = FontWeight.SemiBold
                        ),
                        start = match.highlightStart,
                        end = match.highlightEnd
                    )
                }
            }
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 56.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(c.surfaceElevated)
                    .border(0.75.dp, c.glassStroke, RoundedCornerShape(16.dp))
                    .clickable { onSelectMatch(match) }
                    .padding(horizontal = 14.dp, vertical = 12.dp)
                    .testTag("global_search_match_card"),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        modifier = Modifier.weight(1f).padding(end = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = icon,
                            contentDescription = match.source.label,
                            tint = c.accent,
                            modifier = Modifier.size(14.dp)
                        )
                        Text(
                            text = match.recordTitle,
                            style = StudioType.subhead,
                            fontWeight = FontWeight.SemiBold,
                            color = c.label,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .clip(Studio.pill)
                                .background(c.background)
                                .padding(horizontal = 8.dp, vertical = 3.dp)
                        ) {
                            Text(
                                text = match.source.label,
                                style = StudioType.caption,
                                fontSize = 10.sp,
                                color = c.labelSecondary
                            )
                        }
                        if (match.timestampMs != null) {
                            Row(
                                modifier = Modifier
                                    .clip(Studio.pill)
                                    .background(c.accent.copy(alpha = 0.14f))
                                    .padding(horizontal = 8.dp, vertical = 3.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.PlayArrow,
                                    contentDescription = "Jump to timestamp",
                                    tint = c.accent,
                                    modifier = Modifier.size(12.dp)
                                )
                                Text(
                                    text = ShowNotesBuilder.formatTime(match.timestampMs),
                                    style = StudioType.mono,
                                    fontSize = 10.sp,
                                    color = c.accent
                                )
                            }
                        }
                    }
                }
                Text(
                    text = annotated,
                    style = StudioType.caption,
                    color = c.labelSecondary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
internal fun LibraryDialogsHost(
    showBatchTagDialog: Boolean,
    showBatchCleanupWizard: Boolean = false,
    showBatchPlaylistDialog: Boolean,
    showNewPlaylistDialog: Boolean,
    activePlaylistId: Long?,
    selectedIds: Set<Long>,
    availableCollections: List<String>,
    playlists: List<PlaylistWithTracks>,
    records: List<AudioEntity>,
    onBatchTagAndCollection: (Set<Long>, String, String, String, String) -> Unit,
    onBatchSetVersionTag: (Set<Long>, String) -> Unit = { _, _ -> },
    onApplyBatchCleanup: (List<com.example.domain.BatchCleanupPreviewItem>) -> Unit = {},
    onAddTracksToPlaylist: (Long, List<Long>) -> Unit,
    onCreatePlaylist: (String, String, List<Long>) -> Unit,
    onRenamePlaylist: (PlaylistEntity, String, String) -> Unit,
    onDeletePlaylist: (Long) -> Unit,
    onPlayPlaylist: (PlaylistWithTracks) -> Unit,
    onTogglePlay: (AudioEntity) -> Unit,
    onMoveTrackInPlaylist: (Long, Int, Int) -> Unit,
    onRemoveTrackFromPlaylist: (Long, Long) -> Unit,
    onFinishSelection: () -> Unit,
    onDismissBatchTag: () -> Unit,
    onDismissBatchCleanup: () -> Unit = {},
    onDismissBatchPlaylist: () -> Unit,
    onDismissNewPlaylist: () -> Unit,
    onDismissActivePlaylist: () -> Unit
) {
    if (showBatchTagDialog && selectedIds.isNotEmpty()) {
        BatchCollectionTagDialog(
            selectedCount = selectedIds.size,
            existingCollections = availableCollections,
            onConfirm = { collectionName, artist, album, genre ->
                onBatchTagAndCollection(selectedIds, collectionName, artist, album, genre)
                onDismissBatchTag()
                onFinishSelection()
            },
            onDismiss = onDismissBatchTag,
            onConfirmVersionTag = { tag -> onBatchSetVersionTag(selectedIds, tag) }
        )
    }

    if (showBatchCleanupWizard && selectedIds.isNotEmpty()) {
        val selectedRecords = records.filter { it.id in selectedIds }
        BatchCleanupWizardSheet(
            records = selectedRecords,
            onApplyUpdates = { updates ->
                onApplyBatchCleanup(updates)
                onDismissBatchCleanup()
                onFinishSelection()
            },
            onDismiss = onDismissBatchCleanup
        )
    }

    if (showBatchPlaylistDialog && selectedIds.isNotEmpty()) {
        AddToPlaylistDialog(
            playlists = playlists,
            selectedTrackCount = selectedIds.size,
            onPickPlaylist = { plId ->
                onAddTracksToPlaylist(plId, selectedIds.toList())
                onDismissBatchPlaylist()
                onFinishSelection()
            },
            onCreateNewWithTracks = { newName ->
                onCreatePlaylist(newName, "", selectedIds.toList())
                onDismissBatchPlaylist()
                onFinishSelection()
            },
            onDismiss = onDismissBatchPlaylist
        )
    }

    if (showNewPlaylistDialog) {
        PlaylistEditorDialog(
            onConfirm = { name, desc ->
                onCreatePlaylist(name, desc, emptyList())
                onDismissNewPlaylist()
            },
            onDismiss = onDismissNewPlaylist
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
                onDismissActivePlaylist()
                onDeletePlaylist(activePlaylist.playlist.id)
            },
            onDismiss = onDismissActivePlaylist
        )
    }
}
