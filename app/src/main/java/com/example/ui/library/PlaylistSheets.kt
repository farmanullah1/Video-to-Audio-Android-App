package com.example.ui.library

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.PlaylistAdd
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.AudioEntity
import com.example.data.AudioRepository
import com.example.data.PlaylistEntity
import com.example.data.PlaylistWithTracks
import com.example.ui.components.AlbumCoverArt
import com.example.ui.components.GroupedCard
import com.example.ui.components.PrimaryButton
import com.example.ui.components.SecondaryButton
import com.example.ui.components.SheetDragHandle
import com.example.ui.components.studioTextFieldColors
import com.example.ui.theme.LocalReduceTransparency
import com.example.ui.theme.Studio
import com.example.ui.theme.StudioType

@Composable
fun PlaylistEditorDialog(
    initialName: String = "",
    initialDescription: String = "",
    dialogTitle: String = "New Playlist",
    confirmLabel: String = "Create",
    onConfirm: (name: String, description: String) -> Unit,
    onDismiss: () -> Unit
) {
    val c = Studio.colors
    var name by remember { mutableStateOf(initialName) }
    var description by remember { mutableStateOf(initialDescription) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = c.surfaceElevated,
        shape = Studio.cardShape,
        title = { Text(dialogTitle, style = StudioType.title, color = c.label) },
        text = {
            Column(
                modifier = Modifier
                    .verticalScroll(rememberScrollState())
                    .imePadding(),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Playlist Name") },
                    placeholder = { Text("e.g. Morning Commute, Podcast Clips") },
                    singleLine = true,
                    colors = studioTextFieldColors(),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("playlist_name_input")
                )
                OutlinedTextField(
                    value = description,
                    onValueChange = { description = it },
                    label = { Text("Description (optional)") },
                    singleLine = true,
                    colors = studioTextFieldColors(),
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    onConfirm(name.trim().ifEmpty { "Untitled Playlist" }, description.trim())
                },
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("confirm_playlist_dialog_button")
            ) {
                Text(confirmLabel, color = c.accent, fontWeight = FontWeight.SemiBold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, modifier = Modifier.heightIn(min = 48.dp)) {
                Text("Cancel", color = c.labelSecondary)
            }
        }
    )
}

@Composable
fun AddToPlaylistDialog(
    playlists: List<PlaylistWithTracks>,
    selectedTrackCount: Int,
    onPickPlaylist: (playlistId: Long) -> Unit,
    onCreateNewWithTracks: (name: String) -> Unit,
    onDismiss: () -> Unit
) {
    val c = Studio.colors
    var newName by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = c.surfaceElevated,
        shape = Studio.cardShape,
        title = {
            Text(
                text = "Add $selectedTrackCount Track${if (selectedTrackCount == 1) "" else "s"} to Playlist",
                style = StudioType.title,
                color = c.label
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .verticalScroll(rememberScrollState())
                    .imePadding(),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (playlists.isNotEmpty()) {
                    playlists.forEach { pl ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(c.surface)
                                .border(0.75.dp, c.separator, RoundedCornerShape(12.dp))
                                .clickable { onPickPlaylist(pl.playlist.id) }
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.weight(1f).padding(end = 8.dp)
                            ) {
                                Icon(Icons.AutoMirrored.Filled.PlaylistAdd, contentDescription = null, tint = c.accent, modifier = Modifier.size(18.dp))
                                Text(pl.playlist.name, style = StudioType.subhead, color = c.label, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                            Text("${pl.tracks.size} tracks", style = StudioType.caption, color = c.labelSecondary)
                        }
                    }
                }
                OutlinedTextField(
                    value = newName,
                    onValueChange = { newName = it },
                    label = { Text("Or Create New Playlist") },
                    placeholder = { Text("Playlist title") },
                    singleLine = true,
                    colors = studioTextFieldColors(),
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            if (newName.isNotBlank()) {
                TextButton(
                    onClick = { onCreateNewWithTracks(newName.trim()) },
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text("Create & Add", color = c.accent, fontWeight = FontWeight.SemiBold)
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, modifier = Modifier.heightIn(min = 48.dp)) {
                Text("Close", color = c.labelSecondary)
            }
        }
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PlaylistDetailSheet(
    playlistWithTracks: PlaylistWithTracks,
    allLibraryRecords: List<AudioEntity>,
    onPlayAll: () -> Unit,
    onPlayTrack: (AudioEntity) -> Unit,
    onMoveTrack: (fromIndex: Int, toIndex: Int) -> Unit,
    onRemoveTrack: (recordId: Long) -> Unit,
    onAddTracks: (List<Long>) -> Unit,
    onRenamePlaylist: (PlaylistEntity, String, String) -> Unit,
    onDeletePlaylist: () -> Unit,
    onDismiss: () -> Unit
) {
    val c = Studio.colors
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var showRenameDialog by remember { mutableStateOf(false) }
    var showAddTracksDialog by remember { mutableStateOf(false) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = if (LocalReduceTransparency.current) c.surfaceElevated else c.glassHighlight,
        shape = Studio.sheetShape,
        dragHandle = { SheetDragHandle() }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = Studio.screenPadding)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = playlistWithTracks.playlist.name,
                        style = StudioType.title,
                        color = c.label,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "${playlistWithTracks.tracks.size} tracks • ${AudioRepository.formatDuration(playlistWithTracks.totalDurationMs)}",
                        style = StudioType.footnote,
                        color = c.labelSecondary
                    )
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = { showRenameDialog = true }, modifier = Modifier.size(48.dp)) {
                        Icon(Icons.Default.Edit, contentDescription = "Rename playlist", tint = c.accent)
                    }
                    IconButton(onClick = onDeletePlaylist, modifier = Modifier.size(48.dp)) {
                        Icon(Icons.Default.DeleteOutline, contentDescription = "Delete playlist", tint = c.danger)
                    }
                    IconButton(onClick = onDismiss, modifier = Modifier.size(48.dp)) {
                        Icon(Icons.Default.Close, contentDescription = "Close playlist", tint = c.labelSecondary)
                    }
                }
            }

            if (playlistWithTracks.playlist.description.isNotBlank()) {
                Text(
                    text = playlistWithTracks.playlist.description,
                    style = StudioType.subhead,
                    color = c.labelSecondary
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                PrimaryButton(
                    text = "Play All",
                    icon = Icons.Default.PlayArrow,
                    enabled = playlistWithTracks.tracks.isNotEmpty(),
                    onClick = onPlayAll,
                    modifier = Modifier.weight(1f)
                )
                SecondaryButton(
                    text = "Add Tracks",
                    icon = Icons.Default.Add,
                    onClick = { showAddTracksDialog = true },
                    modifier = Modifier.weight(1f)
                )
            }

            if (playlistWithTracks.tracks.isEmpty()) {
                GroupedCard {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(24.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "No tracks in this playlist yet. Tap Add Tracks above.",
                            style = StudioType.subhead,
                            color = c.labelSecondary
                        )
                    }
                }
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 380.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    itemsIndexed(playlistWithTracks.tracks, key = { index, rec -> "${index}_${rec.id}" }) { index, track ->
                        GroupedCard {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { onPlayTrack(track) }
                                    .padding(10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                AlbumCoverArt(
                                    albumArtUri = track.albumArtUri,
                                    title = track.title,
                                    size = 42.dp,
                                    cornerRadius = 10.dp
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = track.title,
                                        style = StudioType.subhead,
                                        fontWeight = FontWeight.SemiBold,
                                        color = c.label,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = "${track.artist} • ${AudioRepository.formatDuration(track.durationMs)}",
                                        style = StudioType.caption,
                                        color = c.labelSecondary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                IconButton(
                                    onClick = { onMoveTrack(index, index - 1) },
                                    enabled = index > 0,
                                    modifier = Modifier.size(48.dp)
                                ) {
                                    Icon(
                                        Icons.Default.ArrowUpward,
                                        contentDescription = "Move track up",
                                        tint = if (index > 0) c.label else c.labelTertiary,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                                IconButton(
                                    onClick = { onMoveTrack(index, index + 1) },
                                    enabled = index < playlistWithTracks.tracks.lastIndex,
                                    modifier = Modifier.size(48.dp)
                                ) {
                                    Icon(
                                        Icons.Default.ArrowDownward,
                                        contentDescription = "Move track down",
                                        tint = if (index < playlistWithTracks.tracks.lastIndex) c.label else c.labelTertiary,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                                IconButton(
                                    onClick = { onRemoveTrack(track.id) },
                                    modifier = Modifier.size(48.dp)
                                ) {
                                    Icon(
                                        Icons.Default.Close,
                                        contentDescription = "Remove track from playlist",
                                        tint = c.danger,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showRenameDialog) {
        PlaylistEditorDialog(
            initialName = playlistWithTracks.playlist.name,
            initialDescription = playlistWithTracks.playlist.description,
            dialogTitle = "Edit Playlist",
            confirmLabel = "Save",
            onConfirm = { newName, newDesc ->
                onRenamePlaylist(playlistWithTracks.playlist, newName, newDesc)
                showRenameDialog = false
            },
            onDismiss = { showRenameDialog = false }
        )
    }

    if (showAddTracksDialog) {
        val existingIds = playlistWithTracks.tracks.map { it.id }.toSet()
        val candidates = allLibraryRecords.filter { it.id !in existingIds }
        AlertDialog(
            onDismissRequest = { showAddTracksDialog = false },
            containerColor = c.surfaceElevated,
            shape = Studio.cardShape,
            title = { Text("Add Tracks", style = StudioType.title, color = c.label) },
            text = {
                if (candidates.isEmpty()) {
                    Text("All library tracks are already in this playlist.", style = StudioType.subhead, color = c.labelSecondary)
                } else {
                    LazyColumn(
                        modifier = Modifier.heightIn(max = 320.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        itemsIndexed(candidates, key = { index, rec -> "${index}_${rec.id}" }) { _, rec ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(c.surface)
                                    .clickable {
                                        onAddTracks(listOf(rec.id))
                                        showAddTracksDialog = false
                                    }
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(rec.title, style = StudioType.subhead, color = c.label, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                                Spacer(modifier = Modifier.size(8.dp))
                                Icon(Icons.Default.Add, contentDescription = "Add track", tint = c.accent)
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showAddTracksDialog = false }, modifier = Modifier.heightIn(min = 48.dp)) {
                    Text("Done", color = c.accent)
                }
            }
        )
    }
}
