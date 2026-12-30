package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.QueueMusic
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.AudioEntity
import com.example.data.PlaylistWithTracks
import com.example.domain.SpotlightCategory
import com.example.domain.SpotlightEntry
import com.example.domain.SpotlightIndex
import com.example.ui.theme.LocalReduceTransparency
import com.example.ui.theme.Studio
import com.example.ui.theme.StudioType
import com.example.ui.theme.rememberStudioHaptics

/**
 * Global Spotlight-style Command Palette modal to jump straight to tracks, playlists, or studio tools.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StudioCommandPaletteSheet(
    records: List<AudioEntity>,
    playlists: List<PlaylistWithTracks>,
    simpleMode: Boolean,
    isGridView: Boolean,
    onDismiss: () -> Unit,
    onExecuteAction: (String) -> Unit,
    onSelectTrack: (AudioEntity) -> Unit,
    onSelectPlaylist: (PlaylistWithTracks) -> Unit
) {
    val c = Studio.colors
    val haptics = rememberStudioHaptics()
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var query by remember { mutableStateOf("") }
    val focusRequester = remember { FocusRequester() }

    val actions = remember(simpleMode, isGridView) {
        SpotlightIndex.defaultActions(simpleMode = simpleMode, isGridView = isGridView)
    }
    val results = remember(query, actions, records, playlists) {
        SpotlightIndex.filterEntries(
            query = query,
            actions = actions,
            records = records,
            playlists = playlists
        )
    }

    LaunchedEffect(Unit) {
        runCatching { focusRequester.requestFocus() }
    }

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
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp)
                .testTag("studio_command_palette"),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = "QUICK COMMAND",
                style = StudioType.sectionLabel,
                color = c.accent
            )

            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                placeholder = {
                    Text(
                        text = "Jump to track, playlist, or tool…",
                        style = StudioType.subhead,
                        color = c.labelSecondary
                    )
                },
                leadingIcon = {
                    Icon(
                        imageVector = Icons.Default.Search,
                        contentDescription = null,
                        tint = c.accent
                    )
                },
                trailingIcon = {
                    if (query.isNotEmpty()) {
                        IconButton(
                            onClick = { query = "" },
                            modifier = Modifier.size(48.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Clear,
                                contentDescription = "Clear command search",
                                tint = c.labelSecondary
                            )
                        }
                    }
                },
                singleLine = true,
                shape = Studio.pill,
                colors = studioTextFieldColors(),
                modifier = Modifier
                    .fillMaxWidth()
                    .focusRequester(focusRequester)
                    .testTag("command_palette_search_input")
            )

            if (results.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 28.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "No matching tracks, playlists, or studio tools.",
                        style = StudioType.subhead,
                        color = c.labelSecondary
                    )
                }
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 380.dp)
                        .testTag("command_palette_list"),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(results, key = { it.id }) { entry ->
                        SpotlightEntryRow(
                            entry = entry,
                            onClick = {
                                haptics.tick()
                                onDismiss()
                                when (entry) {
                                    is SpotlightEntry.Action -> onExecuteAction(entry.actionKey)
                                    is SpotlightEntry.Track -> onSelectTrack(entry.record)
                                    is SpotlightEntry.Playlist -> onSelectPlaylist(entry.playlistWithTracks)
                                }
                            }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SpotlightEntryRow(
    entry: SpotlightEntry,
    onClick: () -> Unit
) {
    val c = Studio.colors
    val icon = when (entry.category) {
        SpotlightCategory.ACTION -> Icons.Default.Bolt
        SpotlightCategory.TRACK -> Icons.Default.MusicNote
        SpotlightCategory.PLAYLIST -> Icons.AutoMirrored.Filled.QueueMusic
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(c.surfaceHighlight.copy(alpha = if (c.isDark) 0.55f else 0.72f))
            .border(0.65.dp, c.glassStroke, RoundedCornerShape(16.dp))
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 10.dp)
            .testTag("command_palette_item_${entry.id}"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Box(
            modifier = Modifier
                .size(36.dp)
                .clip(CircleShape)
                .background(if (entry.category == SpotlightCategory.ACTION) c.accentSoft else c.surfaceElevated),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = c.accent,
                modifier = Modifier.size(18.dp)
            )
        }
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
            Text(
                text = entry.title,
                style = StudioType.subhead,
                fontWeight = FontWeight.SemiBold,
                color = c.label,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = entry.subtitle,
                style = StudioType.caption,
                color = c.labelSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Box(
            modifier = Modifier
                .clip(Studio.pill)
                .background(c.surfaceElevated)
                .padding(horizontal = 8.dp, vertical = 3.dp)
        ) {
            Text(
                text = entry.category.label,
                style = StudioType.mono,
                color = c.labelSecondary
            )
        }
    }
}
